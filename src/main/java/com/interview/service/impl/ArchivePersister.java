package com.interview.service.impl;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.interview.common.BizException;
import com.interview.common.ErrorCode;
import com.interview.entity.Conversation;
import com.interview.entity.ConversationArchive;
import com.interview.entity.UserImpression;
import com.interview.entity.UserMemory;
import com.interview.llm.ArchiveResult;
import com.interview.mapper.ConversationArchiveMapper;
import com.interview.mapper.ConversationMapper;
import com.interview.mapper.UserImpressionMapper;
import com.interview.mapper.UserMemoryMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 归档结果落库。一个短事务里做四件事，任何一步失败整体回滚：
 * 写记忆条目 → 写画像 → 批次置成功 → 条件推进水位。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ArchivePersister {

    private static final int MAX_ERROR_MSG = 500;

    private final ConversationArchiveMapper archiveMapper;
    private final ConversationMapper conversationMapper;
    private final UserMemoryMapper userMemoryMapper;
    private final UserImpressionMapper userImpressionMapper;

    @Transactional(rollbackFor = Exception.class)
    public void saveSuccess(Long archiveId, Long userId, Long conversationId,
                            Long expectedWatermark, Long toMessageId,
                            Long llmCallId, ArchiveResult result) {
        List<ArchiveResult.Item> items = result.getItems() == null
                ? List.of() : result.getItems();
        List<String> impressions = result.getImpressions() == null
                ? List.of() : result.getImpressions();

        // 1. 记忆条目：一条一行，keywords 存 JSON 数组原文
        for (ArchiveResult.Item item : items) {
            UserMemory memory = new UserMemory();
            memory.setArchiveId(archiveId);
            memory.setConversationId(conversationId);
            memory.setUserId(userId);
            memory.setCategory(item.getCategory());
            memory.setContent(item.getContent());
            memory.setKeywords(JSONUtil.toJsonStr(
                    item.getKeywords() == null ? List.of() : item.getKeywords()));
            userMemoryMapper.insert(memory);
        }

        // 2. 画像：uk(user_id, content) 冲突是预期行为（旧判断被重新写出），忽略
        for (String content : impressions) {
            UserImpression impression = new UserImpression();
            impression.setUserId(userId);
            impression.setContent(content);
            try {
                userImpressionMapper.insert(impression);
            } catch (DuplicateKeyException e) {
                log.debug("画像已存在，忽略 userId={} content={}", userId, content);
            }
        }

        // 3. 批次置成功；0 行说明看门狗已标失败或批次不存在，整批回滚
        int archived = archiveMapper.update(null, new LambdaUpdateWrapper<ConversationArchive>()
                .eq(ConversationArchive::getId, archiveId)
                .eq(ConversationArchive::getStatus, ConversationArchive.STATUS_PROCESSING)
                .set(ConversationArchive::getStatus, ConversationArchive.STATUS_SUCCESS)
                .set(ConversationArchive::getItemCount, items.size())
                .set(ConversationArchive::getLlmCallId, llmCallId));
        if (archived == 0) {
            throw new BizException(ErrorCode.CONFLICT, "归档批次已不在处理中，回滚本次落库");
        }

        // 4. 条件推水位：0 行说明水位已被并发推进，回滚避免记忆重复
        LambdaUpdateWrapper<Conversation> watermark = new LambdaUpdateWrapper<Conversation>()
                .eq(Conversation::getId, conversationId)
                .set(Conversation::getLastArchivedMessageId, toMessageId);
        if (expectedWatermark == null) {
            watermark.isNull(Conversation::getLastArchivedMessageId);
        } else {
            watermark.eq(Conversation::getLastArchivedMessageId, expectedWatermark);
        }
        int advanced = conversationMapper.update(null, watermark);
        if (advanced == 0) {
            throw new BizException(ErrorCode.CONFLICT, "归档水位已被推进，回滚本次落库");
        }
    }

    /** 失败收尾：只在仍是 PROCESSING 时改 FAILED，避免覆盖看门狗结果 */
    @Transactional(rollbackFor = Exception.class)
    public void markFailed(Long archiveId, String errorMsg) {
        archiveMapper.update(null, new LambdaUpdateWrapper<ConversationArchive>()
                .eq(ConversationArchive::getId, archiveId)
                .eq(ConversationArchive::getStatus, ConversationArchive.STATUS_PROCESSING)
                .set(ConversationArchive::getStatus, ConversationArchive.STATUS_FAILED)
                .set(ConversationArchive::getErrorMsg, truncate(errorMsg, MAX_ERROR_MSG)));
    }

    private String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}
