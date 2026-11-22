package com.interview.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 每日作答数，date 格式 yyyy-MM-dd，只返回有作答的日期 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class DailyCountVo {

    private String date;

    /** 用 int 不用 Long：全局 Long→String 会把计数变成字符串 */
    private int count;
}
