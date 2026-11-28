package com.interview.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.interview.entity.UserImpression;

/**
 * 用户画像 Mapper。uk_user_content 冲突时忽略（重复判断不重复存）。
 */
public interface UserImpressionMapper extends BaseMapper<UserImpression> {
}
