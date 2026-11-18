package com.interview.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 题目详情 = 列表字段 + 题干。
 * 刻意不包含任何答案类字段：盲评的前提是作答前看不到参考答案。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class QuestionDetailVo extends QuestionItemVo {

    private String content;

    private String source;
}

