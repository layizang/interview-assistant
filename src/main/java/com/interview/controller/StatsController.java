package com.interview.controller;

import com.interview.common.Result;
import com.interview.service.StatsService;
import com.interview.vo.StatsVo;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/stats")
@RequiredArgsConstructor
public class StatsController {

    private final StatsService statsService;

    /** GET /stats/me?days=30，默认 30 天 */
    @GetMapping("/me")
    public Result<StatsVo> me(@RequestParam(required = false) Integer days) {
        return Result.ok(statsService.getMyStats(days));
    }
}
