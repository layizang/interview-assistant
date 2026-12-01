package com.interview.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.interview.auth.UserContext;
import com.interview.common.BizException;
import com.interview.common.ErrorCode;
import com.interview.entity.UserImpression;
import com.interview.mapper.UserImpressionMapper;
import com.interview.service.ImpressionService;
import com.interview.vo.ImpressionVo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * AI 画像（user_impression）。物理删除，收藏是纯标记。
 * 画像由归档任务写入，这里只提供用户侧的读、删、收藏。
 */
@Slf4j
@Service
public class ImpressionServiceImpl extends ServiceImpl<UserImpressionMapper, UserImpression>
        implements ImpressionService {

    private static final int FAVORITE_YES = 1;
    private static final int FAVORITE_NO = 0;
    private static final int CONFIRMED_YES = 1;

    @Override
    public List<ImpressionVo> listAll() {
        Long userId = UserContext.require();
        // 只返回已印证的；候选对用户完全隐藏
        List<UserImpression> rows = baseMapper.selectList(new LambdaQueryWrapper<UserImpression>()
                .eq(UserImpression::getUserId, userId)
                .eq(UserImpression::getConfirmed, CONFIRMED_YES)
                .orderByDesc(UserImpression::getId));
        return rows.stream().map(this::toVo).toList();
    }

    @Override
    public void delete(Long id) {
        UserImpression row = requireOwned(id);
        baseMapper.deleteById(id);
        log.info("用户{}删除了画像{}", row.getUserId(), id);
    }

    @Override
    public int clear() {
        Long userId = UserContext.require();
        int deleted = baseMapper.delete(new LambdaQueryWrapper<UserImpression>()
                .eq(UserImpression::getUserId, userId));
        log.info("用户{}清空了{}条画像", userId, deleted);
        return deleted;
    }

    @Override
    public boolean favorite(Long id) {
        UserImpression row = requireOwned(id);
        // 条件更新 favorite=0：已收藏时 0 行，幂等且不刷新收藏时间
        baseMapper.update(null, new LambdaUpdateWrapper<UserImpression>()
                .set(UserImpression::getFavorite, FAVORITE_YES)
                .set(UserImpression::getFavoriteTime, LocalDateTime.now())
                .eq(UserImpression::getId, id)
                .eq(UserImpression::getUserId, row.getUserId())
                .eq(UserImpression::getFavorite, FAVORITE_NO));
        log.info("用户{}收藏了画像{}", row.getUserId(), id);
        return true;
    }

    @Override
    public boolean unfavorite(Long id) {
        UserImpression row = requireOwned(id);
        baseMapper.update(null, new LambdaUpdateWrapper<UserImpression>()
                .set(UserImpression::getFavorite, FAVORITE_NO)
                .set(UserImpression::getFavoriteTime, null)
                .eq(UserImpression::getId, id)
                .eq(UserImpression::getUserId, row.getUserId())
                .eq(UserImpression::getFavorite, FAVORITE_YES));
        log.info("用户{}取消收藏画像{}", row.getUserId(), id);
        return false;
    }

    /** 存在性和归属校验：null 或候选 → 404，userId 不匹配 → 403 */
    private UserImpression requireOwned(Long id) {
        UserImpression row = baseMapper.selectById(id);
        if (row == null || row.getConfirmed() == null || row.getConfirmed() != CONFIRMED_YES) {
            throw new BizException(ErrorCode.NOT_FOUND, "画像不存在");
        }
        if (!row.getUserId().equals(UserContext.require())) {
            throw new BizException(ErrorCode.FORBIDDEN, "错误的用户");
        }
        return row;
    }

    private ImpressionVo toVo(UserImpression row) {
        ImpressionVo vo = new ImpressionVo();
        vo.setId(row.getId());
        vo.setContent(row.getContent());
        vo.setFavorited(row.getFavorite() != null && row.getFavorite() == FAVORITE_YES);
        vo.setCreateTime(row.getCreateTime());
        return vo;
    }
}
