package com.interview.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.interview.entity.UserAction;

/**
 * 用户行为 Mapper。唯一约束 uk_user_target_action 是收藏幂等的兜底。
 */
public interface UserActionMapper extends BaseMapper<UserAction> {
}
