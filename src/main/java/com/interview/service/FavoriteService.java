package com.interview.service;

public interface FavoriteService {

    /** 收藏题目（幂等），返回收藏后的状态，恒为 true */
    boolean favorite(Long questionId);

    /** 取消收藏（幂等），返回取消后的状态，恒为 false */
    boolean unfavorite(Long questionId);
}
