package com.interview.dto;

import lombok.Data;

/**
 * 我的作答列表查询参数。四个字段全部可空，
 * 默认值和边界（page 最小 1、size 上限 50）在 Service 里归一化。
 */
@Data
public class AnswerQueryRequest {

    private Integer page = 1;

    private Integer size = 10;

    /** 可选，传了只看这道题的作答 */
    private Long questionId;
}
