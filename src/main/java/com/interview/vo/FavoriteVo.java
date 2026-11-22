package com.interview.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 收藏/取消收藏响应：当前用户对该题的状态 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class FavoriteVo {

    private Boolean favorited;
}
