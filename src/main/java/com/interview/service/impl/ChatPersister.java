package com.interview.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.interview.common.BizException;
import com.interview.common.ErrorCode;
import com.interview.entity.Conversation;
import com.interview.entity.Message;
import com.interview.mapper.ConversationMapper;
import com.interview.mapper.MessageMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 聊天落库。只放短事务，LLM 调用一律在事务外。
 *
 * 用户消息在生成前落库；助手消息在生成成功后，和会话标题/最后消息时间同一事务写入。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ChatPersister {

    /** 会话标题取首条用户消息的前 20 字 */
    private static final int TITLE_MAX = 20;

    private final MessageMapper messageMapper;
    private final ConversationMapper conversationMapper;

    /**
     * 生成前落库，返回带自增 id 的实体（meta 事件要用 userMessageId）。
     * 首条用户消息同时把会话标题改为其前 20 字（api.md 7.2）；
     * 条件 last_message_time IS NULL 保证只改一次，后续消息不会覆盖。
     */
    @Transactional(rollbackFor = Exception.class)
    public Message saveUserMessage(Long conversationId, Long userId, String content) {
        Message message = new Message();
        message.setConversationId(conversationId);
        message.setUserId(userId);
        message.setRole(Message.ROLE_USER);
        message.setContent(content);
        message.setCreateTime(LocalDateTime.now());
        messageMapper.insert(message);

        conversationMapper.update(null, new LambdaUpdateWrapper<Conversation>()
                .set(Conversation::getTitle, titleOf(content))
                .eq(Conversation::getId, conversationId)
                .isNull(Conversation::getLastMessageTime));
        return message;
    }

    /**
     * 生成成功后落库：插助手消息 + 更新会话标题与最后消息时间。
     * 生成期间会话可能被删，重新查一次；不存在则抛 404，由调用方发 error 事件。
     */
    @Transactional(rollbackFor = Exception.class)
    public Message saveAssistantMessage(Long conversationId, Long userId, String content,
                                        Long llmCallId, String promptVersion) {
        Conversation conversation = conversationMapper.selectById(conversationId);
        if (conversation == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "会话不存在");
        }

        LocalDateTime now = LocalDateTime.now();
        Message message = new Message();
        message.setConversationId(conversationId);
        message.setUserId(userId);
        message.setRole(Message.ROLE_ASSISTANT);
        message.setContent(content);
        message.setLlmCallId(llmCallId);
        message.setPromptVersion(promptVersion);
        message.setCreateTime(now);
        messageMapper.insert(message);

        // 标题在 saveUserMessage 里已处理，这里只更新最后消息时间
        conversationMapper.update(null, new LambdaUpdateWrapper<Conversation>()
                .set(Conversation::getLastMessageTime, now)
                .eq(Conversation::getId, conversationId));
        return message;
    }

    private String titleOf(String content) {
        String s = content.strip();
        return s.length() <= TITLE_MAX ? s : s.substring(0, TITLE_MAX);
    }
}
