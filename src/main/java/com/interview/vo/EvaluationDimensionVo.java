package com.interview.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 四维评估中的一维 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class EvaluationDimensionVo {

    /** tech / logic / depth / expression */
    private String key;

    /** 技术点覆盖 / 逻辑顺序 / 深度 / 表达 */
    private String name;

    /** 1~5 */
    private Integer level;

    private String comment;
}
