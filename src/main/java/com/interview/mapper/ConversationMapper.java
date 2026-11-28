package com.interview.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.interview.entity.Conversation;

/**
 * 助手会话 Mapper。列表需要带最近一次归档状态时，建议在 XML 里用子查询一次带出。
 */
public interface ConversationMapper extends BaseMapper<Conversation> {
}
