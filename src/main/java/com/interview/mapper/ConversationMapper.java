package com.interview.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.interview.entity.Conversation;
import com.interview.vo.ConversationItemVo;
import org.apache.ibatis.annotations.Param;

/**
 * 助手会话 Mapper。列表带最近一次归档状态，在 XML 里用子查询一次带出。
 */
public interface ConversationMapper extends BaseMapper<Conversation> {

    /**
     * 我的会话分页。按 last_message_time 倒序，没有消息的排最后；分页插件自动拼 LIMIT。
     *
     * @param page   分页参数，传 new Page<>(pageNo, pageSize)
     * @param userId 当前登录用户，只会返回自己的会话
     */
    IPage<ConversationItemVo> selectConversationPage(IPage<ConversationItemVo> page,
                                                     @Param("userId") Long userId);
}
