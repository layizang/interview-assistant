package com.interview.service.impl;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.interview.common.BizException;
import com.interview.common.ErrorCode;
import com.interview.config.AssistantProperties;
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

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * 归档结果落库。一个短事务里做四件事，任何一步失败整体回滚：
 * 写记忆条目 → 写画像（匹配结果来自事务外）→ 批次置成功 → 条件推进水位。
 *
 * 画像的 embedding 网络调用在 ImpressionMatcher 里完成，这里只做短事务内的累加/晋升/插入。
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
    private final AssistantProperties assistantProperties;

    @Transactional(rollbackFor = Exception.class)
    public void saveSuccess(Long archiveId, Long userId, Long conversationId,
                            Long expectedWatermark, Long toMessageId,
                            Long llmCallId, ArchiveResult result,
                            List<ImpressionMatcher.Decision> impressions,
                            float[][] memoryVectors, String memoryEmbeddingModel) {
        List<ArchiveResult.Item> items = result.getItems() == null
                ? List.of() : result.getItems();
        List<ImpressionMatcher.Decision> decisions = impressions == null
                ? List.of() : impressions;

        // 1. 记忆条目：一条一行，keywords 存 JSON 数组原文；向量对齐 items 下标
        for (int i = 0; i < items.size(); i++) {
            ArchiveResult.Item item = items.get(i);
            UserMemory memory = new UserMemory();
            memory.setArchiveId(archiveId);
            memory.setConversationId(conversationId);
            memory.setUserId(userId);
            memory.setCategory(item.getCategory());
            memory.setContent(item.getContent());
            memory.setKeywords(JSONUtil.toJsonStr(
                    item.getKeywords() == null ? List.of() : item.getKeywords()));
            if (memoryVectors != null && i < memoryVectors.length && memoryVectors[i] != null) {
                memory.setEmbedding(JSONUtil.toJsonStr(memoryVectors[i]));
                memory.setEmbeddingModel(memoryEmbeddingModel);
                memory.setEmbeddingDim(memoryVectors[i].length);
            }
            userMemoryMapper.insert(memory);
        }

        // 2. 画像：命中累加，未达门槛仍是隐藏候选；命中且旧行缺向量时惰性补算
        int confirmCount = Math.max(1, assistantProperties.getImpression().getConfirmCount());
        for (ImpressionMatcher.Decision decision : decisions) {
            saveImpression(userId, decision, confirmCount, LocalDateTime.now());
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

    private void saveImpression(Long userId, ImpressionMatcher.Decision decision,
                                int confirmCount, LocalDateTime now) {
        if (decision.getMatchedId() != null) {
            UserImpression row = userImpressionMapper.selectById(decision.getMatchedId());
            if (row != null) {
                accumulate(row, decision, confirmCount, now);
                return;
            }
            // 命中后用户把这条删了：按新建处理
        }
        insertCandidate(userId, decision, confirmCount, now);
    }

    private void insertCandidate(Long userId, ImpressionMatcher.Decision decision,
                                 int confirmCount, LocalDateTime now) {
        UserImpression row = new UserImpression();
        row.setUserId(userId);
        row.setTrait(decision.getTrait());
        row.setContent(decision.getContent());
        row.setHitCount(1);
        row.setConfirmed(confirmCount <= 1 ? 1 : 0);
        row.setLastSeenTime(now);
        applyEmbedding(row, decision);
        try {
            userImpressionMapper.insert(row);
        } catch (DuplicateKeyException e) {
            // uk(user_id, trait) 撞键：并发归档或本轮并发，转为累加
            UserImpression existing = userImpressionMapper.selectOne(
                    new LambdaQueryWrapper<UserImpression>()
                            .eq(UserImpression::getUserId, userId)
                            .eq(UserImpression::getTrait, decision.getTrait()));
            if (existing != null) {
                accumulate(existing, decision, confirmCount, now);
            } else {
                log.warn("画像撞键但查不到原行 userId={} trait={}", userId, decision.getTrait());
            }
        }
    }

    private void accumulate(UserImpression row, ImpressionMatcher.Decision decision,
                            int confirmCount, LocalDateTime now) {
        // 用 SQL 自增而不是先读后写，避免同一用户两个会话并发归档时丢计数。
        // MySQL 的 SET 从左到右求值，所以 confirmed 必须先于 hit_count 结算。
        LambdaUpdateWrapper<UserImpression> update = new LambdaUpdateWrapper<UserImpression>()
                .eq(UserImpression::getId, row.getId())
                .setSql("confirmed = CASE WHEN confirmed = 1 OR hit_count + 1 >= "
                        + confirmCount + " THEN 1 ELSE 0 END")
                .setSql("hit_count = hit_count + 1")
                .set(UserImpression::getLastSeenTime, now);

        // 旧行没有向量（legacy 或曾关闭 embedding）或换了模型时，本次算出的向量顺手补上
        boolean needEmbedding = row.getEmbedding() == null || row.getEmbedding().isBlank()
                || !Objects.equals(row.getEmbeddingModel(), decision.getEmbeddingModel());
        if (needEmbedding && decision.getEmbedding() != null) {
            update.set(UserImpression::getEmbedding, JSONUtil.toJsonStr(decision.getEmbedding()))
                    .set(UserImpression::getEmbeddingModel, decision.getEmbeddingModel())
                    .set(UserImpression::getEmbeddingDim, decision.getEmbeddingDim());
        }
        userImpressionMapper.update(null, update);
    }

    private void applyEmbedding(UserImpression row, ImpressionMatcher.Decision decision) {
        if (decision.getEmbedding() == null) {
            return;
        }
        row.setEmbedding(JSONUtil.toJsonStr(decision.getEmbedding()));
        row.setEmbeddingModel(decision.getEmbeddingModel());
        row.setEmbeddingDim(decision.getEmbeddingDim());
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
