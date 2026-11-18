package com.interview.vo;

import lombok.Data;

/** 批量查题目标签的行对象：question_id -> (tag_id, name) */
@Data
public class QuestionTagRow {

    private Long questionId;

    private Long tagId;

    private String name;
}
