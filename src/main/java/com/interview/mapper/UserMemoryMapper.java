package com.interview.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.interview.entity.UserMemory;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 用户长期记忆 Mapper。检索用 content 的 ngram 全文索引（MATCH ... AGAINST），
 * 必须带 user_id 过滤，按 category 分配配额。
 */
public interface UserMemoryMapper extends BaseMapper<UserMemory> {

    /**
     * 聊天用：按全文相关度取候选记忆，一次查出后在 Java 里按 category 配额裁剪。
     * 调用方保证 query 非空、user_id 必带。
     */
    List<UserMemory> search(@Param("userId") Long userId,
                            @Param("query") String query,
                            @Param("limit") int limit);

    /**
     * 英文关键词兜底：ngram 不索引英文，用 LIKE 匹配 content / keywords。
     * keywords 为空时调用方不要调用（SQL 里会退化成不带条件）。
     */
    List<UserMemory> searchByKeywords(@Param("userId") Long userId,
                                      @Param("keywords") List<String> keywords,
                                      @Param("limit") int limit);
}
