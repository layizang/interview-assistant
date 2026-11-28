package com.interview.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.interview.entity.UserKnowledge;

/**
 * 用户知识片段 Mapper。检索用 title + summary 的 ngram 全文索引，
 * 写入走 uk_user_question 覆盖。
 */
public interface UserKnowledgeMapper extends BaseMapper<UserKnowledge> {
}
