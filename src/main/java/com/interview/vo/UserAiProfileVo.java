package com.interview.vo;

import lombok.Data;

/**
 * 人格配置响应（api.md 7.6 / 7.7）。
 * 从未配置过时四项均为空串，不是 null，前端不用判空。
 */
@Data
public class UserAiProfileVo {

    private String callMe;

    private String background;

    private String toneExtra;

    private String personaExtra;

    public static UserAiProfileVo empty() {
        UserAiProfileVo vo = new UserAiProfileVo();
        vo.setCallMe("");
        vo.setBackground("");
        vo.setToneExtra("");
        vo.setPersonaExtra("");
        return vo;
    }
}
