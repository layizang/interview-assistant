package com.interview.vo;

import lombok.Data;

import java.util.List;

/**
 * 我的统计。对应 docs/api.md 6.1。
 * weakestDimension 是错题归因出口：直接回答"我该补哪块"，没有已出评作答时为 null。
 */
@Data
public class StatsVo {

    /** 统计区间内提交的作答数。用 int 不用 long：全局 Long→String 会把计数也变成字符串 */
    private int answerCount;

    /** 其中已出评的数量 */
    private int evaluatedCount;

    private AvgScoresVo avgScores;

    /** 均分最低的维度 key：tech/logic/depth/expression */
    private String weakestDimension;

    /** 连续作答天数（截至今天；今天没作答则为 0） */
    private int streakDays;

    /** 按日期升序，只含有作答的日期 */
    private List<DailyCountVo> dailyCounts;
}
