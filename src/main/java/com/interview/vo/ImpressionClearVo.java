package com.interview.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

/** 清空画像返回体（api.md 7.13）。 */
@Data
@AllArgsConstructor
public class ImpressionClearVo {

    private int deleted;
}
