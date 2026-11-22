package com.interview.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 四维均分。某维度没有数据时 SQL 里 COALESCE 成 0，不会返回 null。
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class AvgScoresVo {

    /** 技术点覆盖 */
    private BigDecimal tech;

    /** 逻辑顺序 */
    private BigDecimal logic;

    /** 深度 */
    private BigDecimal depth;

    /** 表达 */
    private BigDecimal expression;
}
