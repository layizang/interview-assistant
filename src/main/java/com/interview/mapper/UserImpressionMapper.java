package com.interview.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.interview.entity.UserImpression;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 用户画像 Mapper。uk_user_content 冲突时忽略（重复判断不重复存）。
 */
public interface UserImpressionMapper extends BaseMapper<UserImpression> {

    /** 收藏的画像，按收藏时间倒序；每次聊天必带 */
    List<UserImpression> selectFavorites(@Param("userId") Long userId,
                                         @Param("limit") int limit);

    /** 未收藏的画像，每次请求重新随机抽取 */
    List<UserImpression> selectRandomUnfavorited(@Param("userId") Long userId,
                                                 @Param("limit") int limit);
}
