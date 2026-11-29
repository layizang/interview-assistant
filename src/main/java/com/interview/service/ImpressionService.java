package com.interview.service;

import com.interview.vo.ImpressionVo;

import java.util.List;

public interface ImpressionService {

    /** 7.11 当前用户全部画像，按 id 倒序（不叫 list，避免和 ServiceImpl 的方法冲突） */
    List<ImpressionVo> listAll();

    /** 7.12 删除单条；不存在 404，非本人 403 */
    void delete(Long id);

    /** 7.13 清空当前用户全部画像，返回删除条数 */
    int clear();

    /** 7.14 收藏，幂等；已收藏时不刷新收藏时间 */
    boolean favorite(Long id);

    /** 7.15 取消收藏，幂等 */
    boolean unfavorite(Long id);
}
