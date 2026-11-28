package com.interview.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.interview.entity.ConversationArchive;

/**
 * 会话归档批次 Mapper。看门狗扫描 status=0 且 create_time 超时的批次。
 */
public interface ConversationArchiveMapper extends BaseMapper<ConversationArchive> {
}
