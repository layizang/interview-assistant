package com.interview.service.impl;

import com.interview.auth.UserContext;
import com.interview.mapper.StatsMapper;
import com.interview.service.StatsService;
import com.interview.vo.AvgScoresVo;
import com.interview.vo.StatsSummaryRow;
import com.interview.vo.StatsVo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class StatsServiceImpl implements StatsService {

    private static final int DEFAULT_DAYS = 30;
    private static final int MAX_DAYS = 365;

    private final StatsMapper statsMapper;

    @Override
    public StatsVo getMyStats(Integer days) {
        Long userId = UserContext.require();
        int range = days == null || days < 1 ? DEFAULT_DAYS : Math.min(days, MAX_DAYS);

        // 区间 = [今天往前 range-1 天的 0 点, 明天 0 点)，即含今天共 range 天
        LocalDate today = LocalDate.now();
        LocalDateTime start = today.minusDays(range - 1L).atStartOfDay();
        LocalDateTime end = today.plusDays(1).atStartOfDay();

        StatsSummaryRow summary = statsMapper.selectSummary(userId, start, end);
        int evaluated = summary.getEvaluatedCount() == null
                ? 0 : summary.getEvaluatedCount().intValue();

        AvgScoresVo avg = statsMapper.selectAvgScores(userId, start, end);
        if (avg == null) {
            avg = new AvgScoresVo(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        }

        StatsVo vo = new StatsVo();
        vo.setAnswerCount(summary.getAnswerCount() == null
                ? 0 : summary.getAnswerCount().intValue());
        vo.setEvaluatedCount(evaluated);
        vo.setAvgScores(avg);
        vo.setWeakestDimension(evaluated == 0 ? null : weakestDimension(avg));
        vo.setStreakDays(streakDays(userId));
        vo.setDailyCounts(statsMapper.selectDailyCounts(userId, start, end));
        return vo;
    }

    /** 均分最低的维度；相等时按 tech → logic → depth → expression 顺序取靠前的 */
    private String weakestDimension(AvgScoresVo avg) {
        BigDecimal tech = nz(avg.getTech());
        BigDecimal logic = nz(avg.getLogic());
        BigDecimal depth = nz(avg.getDepth());
        BigDecimal expression = nz(avg.getExpression());

        BigDecimal min = tech;
        String key = "tech";
        if (logic.compareTo(min) < 0) {
            min = logic;
            key = "logic";
        }
        if (depth.compareTo(min) < 0) {
            min = depth;
            key = "depth";
        }
        if (expression.compareTo(min) < 0) {
            key = "expression";
        }
        return key;
    }

    /**
     * 连续作答天数，截至今天：今天没作答即为 0，昨天断了也归零。
     * 查全部历史日期，不受 days 区间限制。
     */
    private int streakDays(Long userId) {
        List<LocalDate> dates = statsMapper.selectSubmitDates(userId);
        Set<LocalDate> days = new HashSet<>(dates);
        int streak = 0;
        LocalDate day = LocalDate.now();
        while (days.contains(day)) {
            streak++;
            day = day.minusDays(1);
        }
        return streak;
    }

    private BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }
}
