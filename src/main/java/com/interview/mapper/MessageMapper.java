package com.interview.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.interview.entity.Message;
import com.interview.vo.MessageItemVo;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 助手消息 Mapper。按 conversation_id + id 倒序分页。
 */
public interface MessageMapper extends BaseMapper<Message> {

    /**
     * 会话内消息分页，按 id 倒序（page=1 是最新一页）。
     * 越权校验在 Service 里做，这里只按 conversationId 查。
     *
     * @param page           分页参数，传 new Page<>(pageNo, pageSize)
     * @param conversationId 会话 id
     */
    IPage<MessageItemVo> selectMessagePage(IPage<MessageItemVo> page,
                                           @Param("conversationId") Long conversationId);

    /**
     * 拼聊天上下文用：最近 limit 条消息，按 id 倒序返回。
     * 调用方自行反转成正序；limit 由调用方传（最近 10 轮 = 20 条）。
     */
    List<Message> selectRecentMessages(@Param("conversationId") Long conversationId,
                                       @Param("limit") int limit);

    /**
     * 归档用：水位之后的消息，按 id 正序返回。
     *
     * @param afterId 上次归档水位（conversation.last_archived_message_id）；
     *                为 null 表示从未归档，从头取
     */
    List<Message> selectMessagesAfter(@Param("conversationId") Long conversationId,
                                      @Param("afterId") Long afterId);
}
