package com.interview.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 画像条目（api.md 7.11）。 */
@Data
public class ImpressionVo {

    private Long id;

    private String content;

    /** 是否被用户收藏；收藏的每次聊天必带 */
    private Boolean favorited;

    private LocalDateTime createTime;
}
