package com.interview.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * AI 对用户的画像判断。多行、每条一句（≤50 字）。
 *
 * v3：画像要多次印证才生效。
 * - trait 是稳定标签，精确匹配与 embedding 匹配都围绕它；
 * - hit_count 是归档批次计数，达到 confirm-count 才 confirmed=1；
 * - confirmed=0 的候选对用户完全隐藏，不进列表、不进聊天上下文、不可收藏；
 * - embedding 存 JSON 数组，模型/维度一并记录，换模型时可识别并重算。
 */
@Data
@TableName("user_impression")
public class UserImpression {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    /** 画像特征标签，同一特征复用同一个 trait，≤32 字 */
    private String trait;

    /** 一句对用户的判断，AI 推断 */
    private String content;

    /** 被归档批次印证次数，达到门槛才晋升 */
    private Integer hitCount;

    /** 0 候选（隐藏）/ 1 已印证（可见、可收藏、进上下文） */
    private Integer confirmed;

    /** 最近一次被印证的时间，匹配候选按它倒序取 */
    private LocalDateTime lastSeenTime;

    /** 向量（JSON 数组字符串），未配置 embedding 时为空 */
    private String embedding;

    /** 生成 embedding 的模型名，换模型后旧向量不再可比 */
    private String embeddingModel;

    /** 向量维度 */
    private Integer embeddingDim;

    /** 用户收藏：0 否 / 1 是。收藏的每次聊天必带 */
    private Integer favorite;

    /** 收藏时间，取消收藏时置 NULL；携带上限按它倒序取 */
    private LocalDateTime favoriteTime;

    private LocalDateTime createTime;
}
