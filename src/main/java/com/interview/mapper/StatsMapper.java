package com.interview.mapper;

import com.interview.vo.AvgScoresVo;
import com.interview.vo.DailyCountVo;
import com.interview.vo.StatsSummaryRow;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 统计查询。SQL 在 resources/mapper/StatsMapper.xml。
 * 手写 SQL 必须自己带 deleted = 0（@TableLogic 只对 MP 自动生成的 SQL 生效）。
 */
public interface StatsMapper {

    /** 区间内提交数与已出评数，一条 SQL 带出两个计数 */
    StatsSummaryRow selectSummary(@Param("userId") Long userId,
                                  @Param("start") LocalDateTime start,
                                  @Param("end") LocalDateTime end);

    /** 区间内已出评作答的四维均分，无数据时各维度为 0 */
    AvgScoresVo selectAvgScores(@Param("userId") Long userId,
                                @Param("start") LocalDateTime start,
                                @Param("end") LocalDateTime end);

    /** 区间内每日作答数，按日期升序 */
    List<DailyCountVo> selectDailyCounts(@Param("userId") Long userId,
                                         @Param("start") LocalDateTime start,
                                         @Param("end") LocalDateTime end);

    /** 该用户所有有作答的日期（去重倒序），连续天数在 Java 里算 */
    List<LocalDate> selectSubmitDates(@Param("userId") Long userId);
}
