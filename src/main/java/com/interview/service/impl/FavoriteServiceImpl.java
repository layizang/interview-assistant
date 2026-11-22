package com.interview.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.interview.auth.UserContext;
import com.interview.common.BizException;
import com.interview.common.ErrorCode;
import com.interview.entity.Question;
import com.interview.entity.UserAction;
import com.interview.mapper.QuestionMapper;
import com.interview.mapper.UserActionMapper;
import com.interview.service.FavoriteService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class FavoriteServiceImpl implements FavoriteService {

    private final QuestionMapper questionMapper;
    private final UserActionMapper userActionMapper;

    @Override
    public boolean favorite(Long questionId) {
        Long userId = UserContext.require();
        requireQuestion(questionId);

        UserAction action = new UserAction();
        action.setUserId(userId);
        action.setTargetType(UserAction.TARGET_QUESTION);
        action.setTargetId(questionId);
        action.setActionType(UserAction.ACTION_FAVORITE);
        try {
            userActionMapper.insert(action);
            log.info("收藏题目 userId={} questionId={}", userId, questionId);
        } catch (DuplicateKeyException e) {
            // uk_user_target_action 兜底：重复收藏直接当成功，保持幂等
            log.info("重复收藏，忽略 userId={} questionId={}", userId, questionId);
        }
        return true;
    }

    @Override
    public boolean unfavorite(Long questionId) {
        Long userId = UserContext.require();
        requireQuestion(questionId);

        int rows = userActionMapper.delete(new LambdaQueryWrapper<UserAction>()
                .eq(UserAction::getUserId, userId)
                .eq(UserAction::getTargetType, UserAction.TARGET_QUESTION)
                .eq(UserAction::getTargetId, questionId)
                .eq(UserAction::getActionType, UserAction.ACTION_FAVORITE));
        log.info("取消收藏 userId={} questionId={} rows={}", userId, questionId, rows);
        return false;
    }

    /** 下架/删除的题与详情接口保持一致，一律 404 */
    private void requireQuestion(Long questionId) {
        Question question = questionMapper.selectById(questionId);
        if (question == null || !Integer.valueOf(1).equals(question.getStatus())) {
            throw new BizException(ErrorCode.NOT_FOUND, "题目不存在");
        }
    }
}
