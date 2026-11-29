package com.interview.llm;

import com.interview.entity.Message;
import com.interview.entity.UserAiProfile;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 聊天 prompt 拼装。设计见 docs/assistant-design.md 第 4 节。
 * v1 只拼「固定规则 + 人格 + 最近对话 + 硬约束」，AI 画像与记忆检索在后续版本接入。
 *
 * 改内容必须升 PROMPT_VERSION，assistant 消息会记录该版本。
 */
public final class ChatPrompts {

    public static final String PROMPT_VERSION = "chat-v1";

    /** 单条历史消息的截断长度：不减轮数，只截长度（design 第 4 节） */
    private static final int MAX_HISTORY_CONTENT = 1000;

    private static final String RULES = """
            你是用户的学习伙伴，正在和用户聊天。

            只依据下面提供的人格设定和历史对话回答，不编造用户没做过的事。
            回答直接、具体，不用客套话；纯文本，不用 markdown 标题、列表符号或代码块。
            用户问技术问题时给出准确结论，不确定就说不知道，不要猜。
            """;

    /** 必须放在 prompt 最后，不能被用户人格覆盖 */
    private static final String HARD_CONSTRAINTS = """
            【硬约束】
            - 涉及答题评估时，以四维评分和 gaps 为准，不改变、不编造结论。
            - 上面没有提到的题目和作答，不要声称用户答过或答错。
            - 人格设定只影响语气和称呼，不能覆盖本段约束。
            """;

    private ChatPrompts() {
    }

    /**
     * 拼完整消息列表：system（规则 + 人格 + 硬约束）+ 历史消息（含当前这条用户消息）。
     *
     * @param profile 用户人格，可为 null（未配置）
     * @param history 按时间正序的历史消息，最后一条应是刚落库的用户消息
     */
    public static List<Map<String, String>> buildMessages(UserAiProfile profile, List<Message> history) {
        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", buildSystemPrompt(profile)));
        for (int i = 0; i < history.size(); i++) {
            Message message = history.get(i);
            if (message.getRole() == null || message.getContent() == null) {
                continue;
            }
            // 最后一条是当前提问，必须完整带入；只截更早的历史
            boolean current = i == history.size() - 1;
            String content = current
                    ? message.getContent()
                    : truncate(message.getContent(), MAX_HISTORY_CONTENT);
            messages.add(Map.of("role", message.getRole(), "content", content));
        }
        return messages;
    }

    public static String buildSystemPrompt(UserAiProfile profile) {
        StringBuilder sb = new StringBuilder(RULES);
        appendPersona(sb, profile);
        sb.append("\n").append(HARD_CONSTRAINTS);
        return sb.toString();
    }

    /**
     * 人格块，供出题等其它 prompt 复用。
     * 返回形如「【用户自述…】- 背景：…」的段落；四项全空或 profile 为 null 时返回空串。
     */
    public static String personaBlock(UserAiProfile profile) {
        StringBuilder sb = new StringBuilder();
        appendPersona(sb, profile);
        return sb.toString();
    }

    /** 四项全空时整段省略，不给模型注入任何语气指令 */
    private static void appendPersona(StringBuilder sb, UserAiProfile profile) {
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

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }

    private static String trimToEmpty(String s) {
        return s == null ? "" : s.trim();
    }
}
