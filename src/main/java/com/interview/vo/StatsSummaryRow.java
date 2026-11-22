package com.interview.vo;

import lombok.Data;

/** 统计汇总查询的中转行，不对外返回 */
@Data
public class StatsSummaryRow {

    /** 统计区间内提交的作答数 */
    private Long answerCount;

    /** 其中已出评的数量 */
    private Long evaluatedCount;
}
