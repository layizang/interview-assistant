package com.interview.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.interview.entity.Question;
import com.interview.vo.QuestionDetailVo;
import com.interview.vo.QuestionItemVo;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 题库 Mapper。
 * 列表查询在 QuestionMapper.xml 里手写 SQL：分页 + 多维筛选 + favorited / myAnswerStatus 子查询一次带出。
 */
public interface QuestionMapper extends BaseMapper<Question> {

    /**
     * 题目分页查询。分页插件会自动重写 count 并拼 LIMIT，不要自己写 limit。
     *
     * @param page       分页参数，传入 new Page<>(page, size)
     * @param userId     当前登录用户，用于 favorited / myAnswerStatus
     * @param favorited  true 时只查我收藏的
     * @param tagId      按标签过滤
     */
    IPage<QuestionItemVo> selectQuestionPage(IPage<QuestionItemVo> page,
                                             @Param("userId") Long userId,
                                             @Param("category") String category,
                                             @Param("difficulty") Integer difficulty,
                                             @Param("tagId") Long tagId,
                                             @Param("keyword") String keyword,
                                             @Param("favorited") Boolean favorited);

    /**
     * 单题详情。查不到（不存在 / 已删除 / 已下架）返回 null，由 Service 抛 404。
     * tags 字段由 Service 单独填充。
     */
    QuestionDetailVo selectQuestionDetail(@Param("id") Long id, @Param("userId") Long userId);
@Select("select answer_count from question where id=#{questionId}")
    Long selectAnswerCount(Long questionId);
}
