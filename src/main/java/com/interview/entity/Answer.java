package com.interview.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 用户作答。同一题允许多次作答，每次都插入新行。
 * 状态机 DRAFT → SUBMITTED → EVALUATED，以及 SUBMITTED → FAILED，取值见 common.AnswerStatus。
 * 「已提交不可改」是业务层限制，数据库不做约束。
 */
@Data
@TableName("answer")
@NoArgsConstructor
@AllArgsConstructor
public class Answer {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long questionId;

    private Long userId;

    /** 用户作答原文 */
    private String content;

    /** AI 针对本次作答生成的参考回答，评估成功后与 status=EVALUATED 一起回填 */
    private String aiAnswer;

    /** 0草稿 1已提交 2已出评 3评估失败，取值见 AnswerStatus */
    private Integer status;

    /** 字符数，提交时算好落库，列表和统计直接读，避免每次 length() */
    private Integer wordCount;

    /** 首次提交时间；草稿为 null。重复提交不覆盖 */
    private LocalDateTime submitTime;

    private LocalDateTime evaluateTime;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
