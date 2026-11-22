package com.interview.service;

import com.interview.vo.StatsVo;

public interface StatsService {

    /**
     * 我的统计。
     *
     * @param days 统计最近多少天，null 或小于 1 时取 30，上限 365
     */
    StatsVo getMyStats(Integer days);
}
