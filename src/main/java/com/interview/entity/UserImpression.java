package com.interview.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * AI 对用户的画像判断。多行、每条一句（≤50 字）。
 * 用户可删不可改；删除是物理删除，AI 下次归档可能重新写回。
 */
@Data
@TableName("user_impression")
public class UserImpression {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    /** 一句对用户的判断，AI 推断 */
    private String content;

    private LocalDateTime createTime;
}
