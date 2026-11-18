package com.interview.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 题目列表/详情里内嵌的标签项 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class TagSimpleVo {

    private Long id;

    private String name;
}
