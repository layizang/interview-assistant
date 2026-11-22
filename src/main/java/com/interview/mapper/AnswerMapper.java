package com.interview.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.interview.entity.Answer;
import com.interview.vo.AnswerItemVo;
import org.apache.ibatis.annotations.Param;

public interface AnswerMapper extends BaseMapper<Answer> {
    IPage<AnswerItemVo> selectMyPage(IPage<AnswerItemVo> page,
                                     @Param("userId") Long userId,
                                     @Param("questionId") Long questionId);
}
