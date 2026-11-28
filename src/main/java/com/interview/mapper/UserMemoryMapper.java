package com.interview.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.interview.entity.UserMemory;

/**
 * 用户长期记忆 Mapper。检索用 content 的 ngram 全文索引（MATCH ... AGAINST），
 * 必须带 user_id 过滤，按 category 分配配额。
 */
public interface UserMemoryMapper extends BaseMapper<UserMemory> {
}
