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
 * 题库。题目本身不存参考答案，AI 参考答案按作答生成，落在 answer 表。
 */
@Data
@TableName("question")
@NoArgsConstructor
@AllArgsConstructor
public class Question {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String title;

    private String content;

    /** Java / MySQL / Redis / 算法 / 项目 */
    private String category;

    /** 1易 2中 3难 */
    private Integer difficulty;

    private String source;

    /** 作答次数，冗余计数 */
    private Integer answerCount;

    /** 1上架 0下架 */
    private Integer status;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
