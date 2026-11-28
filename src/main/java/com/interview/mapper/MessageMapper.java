package com.interview.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.interview.entity.Message;

/**
 * 助手消息 Mapper。按 conversation_id + id 倒序分页。
 */
public interface MessageMapper extends BaseMapper<Message> {
}
