package com.interview.service;

import com.interview.common.PageResult;
import com.interview.dto.QuestionQueryRequest;
import com.interview.dto.QuestionSaveRequest;
import com.interview.vo.QuestionDetailVo;
import com.interview.vo.QuestionItemVo;

public interface QuestionService {

    /** 题目分页列表 */
    PageResult<QuestionItemVo> page(QuestionQueryRequest req);

    /** 题目详情，含标签、收藏状态、我最近一次作答状态 */
    QuestionDetailVo getDetail(Long id);

    Long add(QuestionSaveRequest req);

    void update(Long id, QuestionSaveRequest req);

    void delete(Long id);
}
