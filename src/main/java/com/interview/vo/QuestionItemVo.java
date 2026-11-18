package com.interview.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/** 题目列表项 */
@Data
public class QuestionItemVo {

    private Long id;

    private String title;

    private String category;

    private Integer difficulty;

    private List<TagSimpleVo> tags;

    private Integer answerCount;

    private Boolean favorited;

    /** DRAFT / SUBMITTED / EVALUATED / FAILED，没有作答则为 null */
    private String myAnswerStatus;

    private LocalDateTime createTime;
}
