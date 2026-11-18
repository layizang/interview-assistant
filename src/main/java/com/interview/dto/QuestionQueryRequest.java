package com.interview.dto;

import lombok.Data;

/**
 * 题目列表查询参数。GET 请求直接按 query 参数绑定，不需要 @RequestBody。
 *
 * 字段全部可空，默认值和边界（page 最小 1、size 上限 50）在 Service 里归一化，
 * DTO 只负责承载，不塞业务规则。
 */
@Data
public class QuestionQueryRequest {

    private Integer page = 1;

    private Integer size = 10;

    /** Java / MySQL / Redis / 算法 / 项目 */
    private String category;

    /** 1易 2中 3难 */
    private Integer difficulty;

    private Long tagId;

    /** 标题或题干模糊匹配 */
    private String keyword;

    /** 传 1/true 时只返回我收藏的；Spring 的布尔转换器同时认 1/0、true/false */
    private Boolean favorited;
}
