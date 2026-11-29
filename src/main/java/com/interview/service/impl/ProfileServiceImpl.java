package com.interview.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.interview.auth.UserContext;
import com.interview.common.BizException;
import com.interview.common.ErrorCode;
import com.interview.dto.UserAiProfileSaveRequest;
import com.interview.entity.UserAiProfile;
import com.interview.mapper.UserAiProfileMapper;
import com.interview.service.ProfileService;
import com.interview.vo.UserAiProfileVo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class ProfileServiceImpl extends ServiceImpl<UserAiProfileMapper, UserAiProfile>
        implements ProfileService {

    /** 单字段与合计的长度上限，见 api.md 7.7 */
    private static final int MAX_CALL_ME = 32;
    private static final int MAX_BACKGROUND = 300;
    private static final int MAX_TONE_EXTRA = 200;
    private static final int MAX_PERSONA_EXTRA = 300;
    private static final int MAX_TOTAL = 500;

    @Override
    public UserAiProfileVo getAiFile() {
        UserAiProfile user = baseMapper.selectById(UserContext.require());
        if (user == null) {
            return UserAiProfileVo.empty();
        }
        UserAiProfileVo vo = new UserAiProfileVo();
        BeanUtils.copyProperties(user, vo);
        return vo;
    }

    @Override
    public UserAiProfileVo setFile(UserAiProfileSaveRequest req) {
        String callMe = trimToEmpty(req.getCallMe());
        String background = trimToEmpty(req.getBackground());
        String toneExtra = trimToEmpty(req.getToneExtra());
        String personaExtra = trimToEmpty(req.getPersonaExtra());
        checkLength(callMe, background, toneExtra, personaExtra);

        Long userId = UserContext.require();
        UserAiProfile user = baseMapper.selectById(userId);
        if (user == null) {
            // 第一次保存才建行：注册时与读取时都不创建
            user = new UserAiProfile();
            user.setUserId(userId);
            fill(user, callMe, background, toneExtra, personaExtra);
            baseMapper.insert(user);
        } else {
            fill(user, callMe, background, toneExtra, personaExtra);
            baseMapper.updateById(user);
        }
        // 人格内容含个人背景，不写进日志
        log.info("用户{}保存了人格配置", userId);
        return toVo(user);
    }

    private void checkLength(String callMe, String background, String toneExtra, String personaExtra) {
        if (callMe.length() > MAX_CALL_ME) {
            throw new BizException(ErrorCode.PARAM_ERROR, "称呼不能超过 " + MAX_CALL_ME + " 字");
        }
        if (background.length() > MAX_BACKGROUND) {
            throw new BizException(ErrorCode.PARAM_ERROR, "背景不能超过 " + MAX_BACKGROUND + " 字");
        }
        if (toneExtra.length() > MAX_TONE_EXTRA) {
            throw new BizException(ErrorCode.PARAM_ERROR, "语气补充不能超过 " + MAX_TONE_EXTRA + " 字");
        }
        if (personaExtra.length() > MAX_PERSONA_EXTRA) {
            throw new BizException(ErrorCode.PARAM_ERROR, "人设补充不能超过 " + MAX_PERSONA_EXTRA + " 字");
        }
        int total = callMe.length() + background.length() + toneExtra.length() + personaExtra.length();
        if (total > MAX_TOTAL) {
            throw new BizException(ErrorCode.PARAM_ERROR, "人格配置合计不能超过 " + MAX_TOTAL + " 字");
        }
    }

    private void fill(UserAiProfile user, String callMe, String background,
                      String toneExtra, String personaExtra) {
        user.setCallMe(callMe);
        user.setBackground(background);
        user.setToneExtra(toneExtra);
        user.setPersonaExtra(personaExtra);
    }

    private UserAiProfileVo toVo(UserAiProfile user) {
        UserAiProfileVo vo = new UserAiProfileVo();
        vo.setCallMe(nullToEmpty(user.getCallMe()));
        vo.setBackground(nullToEmpty(user.getBackground()));
        vo.setToneExtra(nullToEmpty(user.getToneExtra()));
        vo.setPersonaExtra(nullToEmpty(user.getPersonaExtra()));
        return vo;
    }

    private static String trimToEmpty(String s) {
        return s == null ? "" : s.trim();
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
