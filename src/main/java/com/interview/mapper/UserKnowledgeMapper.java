package com.interview.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.interview.entity.UserKnowledge;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 用户知识片段 Mapper。检索用 title + summary 的 ngram 全文索引，
 * 写入走 uk_user_question 覆盖。
 */
public interface UserKnowledgeMapper extends BaseMapper<UserKnowledge> {

    /**
     * 按 (user_id, question_id) 覆盖写。冲突时更新题目快照、四维、短板与下一步。
     */
    int upsert(UserKnowledge knowledge);

    /**
     * 出题用：按全文相关度取用户历史片段。调用方保证 query 非空、user_id 必带。
     *
     * @param limit 最多返回条数
     */
    List<UserKnowledge> search(@Param("userId") Long userId,
                               @Param("query") String query,
                               @Param("limit") int limit);

    /**
     * 英文关键词兜底：ngram 不索引英文，用 LIKE 匹配 title / summary / tags。
     */
    List<UserKnowledge> searchByKeywords(@Param("userId") Long userId,
                                         @Param("keywords") List<String> keywords,
                                         @Param("limit") int limit);
}
