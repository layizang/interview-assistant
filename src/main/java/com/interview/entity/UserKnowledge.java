package com.interview.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户知识片段（RAG v1 数据底座）。每题一条，重复作答覆盖。
 * 检索走 title + summary 的 ngram 全文索引（schema 中 ft_title_summary）。
 */
@Data
@TableName("user_knowledge")
public class UserKnowledge {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long questionId;

    /** 产出这条片段的作答 id */
    private Long sourceAnswerId;

    /** 题目快照，避免每次联表 */
    private String title;

    /** 标签名数组 JSON */
    private String tags;

    /** 规则拼装的摘要 */
    private String summary;

    private Integer techLevel;

    private Integer logicLevel;

    private Integer depthLevel;

    private Integer expressionLevel;

    /** 短板 JSON 数组，来自最近一次评估 */
    private String gaps;

    private String nextAction;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
