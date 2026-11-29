package com.interview.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

/** 画像列表返回体，data 形如 { "list": [...] }（api.md 7.11）。 */
@Data
@AllArgsConstructor
public class ImpressionListVo {

    private List<ImpressionVo> list;
}
