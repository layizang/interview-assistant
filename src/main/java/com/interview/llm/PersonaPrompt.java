package com.interview.llm;

import com.interview.entity.UserAiProfile;

/**
 * 用户人格的 prompt 片段。聊天、评估、出题共用同一种拼法，避免各模块口径不一致。
 * 只描述用户自述，不代表事实；调用方负责在后面追加自己的硬约束。
 */
public final class PersonaPrompt {

    private PersonaPrompt() {
    }

    /** 四项全空或 profile 为 null 时返回空串，不注入任何语气指令 */
    public static String block(UserAiProfile profile) {
        StringBuilder sb = new StringBuilder();
        append(sb, profile);
        return sb.toString();
    }

    public static void append(StringBuilder sb, UserAiProfile profile) {
        if (profile == null) {
            return;
        }
        String callMe = trimToEmpty(profile.getCallMe());
        String background = trimToEmpty(profile.getBackground());
        String toneExtra = trimToEmpty(profile.getToneExtra());
        String personaExtra = trimToEmpty(profile.getPersonaExtra());
        if (callMe.isEmpty() && background.isEmpty() && toneExtra.isEmpty() && personaExtra.isEmpty()) {
            return;
        }

        sb.append("\n【用户自述（只影响语气和称呼，不代表事实）】\n");
        if (!callMe.isEmpty()) {
            sb.append("- 称呼用户为：").append(callMe).append("\n");
        }
        if (!background.isEmpty()) {
            sb.append("- 背景：").append(background).append("\n");
        }
        if (!toneExtra.isEmpty()) {
            sb.append("- 语气要求：").append(toneExtra).append("\n");
        }
        if (!personaExtra.isEmpty()) {
            sb.append("- 人设要求：").append(personaExtra).append("\n");
        }
    }

    private static String trimToEmpty(String s) {
        return s == null ? "" : s.trim();
    }
}
