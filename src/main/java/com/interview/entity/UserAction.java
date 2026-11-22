package com.interview.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户行为。当前只用到收藏（action_type=1，target_type=1 题目），
 * 点赞已删除，target_type=2（收藏作答）字段保留暂无接口使用。
 */
@Data
@TableName("user_action")
public class UserAction {

    /** target_type：题目 */
    public static final int TARGET_QUESTION = 1;
    /** target_type：作答 */
    public static final int TARGET_ANSWER = 2;
    /** action_type：收藏 */
    public static final int ACTION_FAVORITE = 1;

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    /** 1题目 2作答 */
    private Integer targetType;

    private Long targetId;

    /** 1收藏 */
    private Integer actionType;

    private LocalDateTime createTime;
}
