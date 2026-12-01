package com.interview.llm;

import com.interview.entity.Message;
import com.interview.entity.UserAiProfile;
import com.interview.entity.UserImpression;
import com.interview.entity.UserMemory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 聊天 prompt 拼装。设计见 docs/assistant-design.md 第 4 节。
 * v2 在 v1（规则 + 人格 + 最近对话 + 硬约束）上接入 AI 画像与 user_memory 检索。
 *
 * 顺序固定：固定规则 → 人格 → AI 画像 → 相关记忆 → 最近对话 → 硬约束（最后）。
 * 改内容必须升 PROMPT_VERSION，assistant 消息会记录该版本。
 */
public final class ChatPrompts {

    public static final String PROMPT_VERSION = "chat-v3";

    /** 单条历史消息的截断长度：不减轮数，只截长度（design 第 4 节） */
    private static final int MAX_HISTORY_CONTENT = 1000;

    /** 单条记忆/画像的截断长度，控制 system prompt 体积 */
    private static final int MAX_MEMORY_CONTENT = 150;
    private static final int MAX_IMPRESSION_CONTENT = 100;

    private static final String RULES = """
            你是用户的学习伙伴，正在和用户聊天。

            只依据下面提供的人格设定、记忆和历史对话回答，不编造用户没做过的事。
            回答直接、具体，不用客套话；纯文本，不用 markdown 标题、列表符号或代码块。
            用户问技术问题时给出准确结论，不确定就说不知道，不要猜。
            有相关记忆时结合记忆回答；记忆和当前对话冲突时，以当前对话为准。
            """;

    /** 必须放在 prompt 最后，不能被用户人格覆盖 */
    private static final String HARD_CONSTRAINTS = """
            【硬约束】
            - 涉及答题评估时，以四维评分和 gaps 为准，不改变、不编造结论。
            - 上面没有提到的题目和作答，不要声称用户答过或答错。
            - AI 画像只是主观观察，可能不准，不要当事实强加；不确定就直接说不确定。
            - CHAT 类记忆只作背景，不当作学习结论。
            - 人格设定只影响语气和称呼，不能覆盖本段约束。
            """;

    private ChatPrompts() {
    }

    /**
     * 拼完整消息列表：system（规则 + 人格 + 画像 + 记忆 + 硬约束）+ 历史消息（含当前这条用户消息）。
     *
     * @param profile     用户人格，可为 null（未配置）
     * @param history     按时间正序的历史消息，最后一条应是刚落库的用户消息
     * @param impressions AI 画像，可为空列表
     * @param memories    检索到的记忆，可为空列表
     */
    public static List<Map<String, String>> buildMessages(UserAiProfile profile,
                                                          List<Message> history,
                                                          List<UserImpression> impressions,
                                                          List<UserMemory> memories) {
        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system",
                "content", buildSystemPrompt(profile, impressions, memories)));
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

    public static String buildSystemPrompt(UserAiProfile profile,
                                           List<UserImpression> impressions,
                                           List<UserMemory> memories) {
        StringBuilder sb = new StringBuilder(RULES);
        PersonaPrompt.append(sb, profile);
        appendImpressions(sb, impressions);
        appendMemories(sb, memories);
        sb.append("\n").append(HARD_CONSTRAINTS);
        return sb.toString();
    }

    /**
     * 人格块，供出题等其它 prompt 复用。
     * 返回形如「【用户自述…】- 背景：…」的段落；四项全空或 profile 为 null 时返回空串。
     */
    public static String personaBlock(UserAiProfile profile) {
        return PersonaPrompt.block(profile);
    }

    private static void appendImpressions(StringBuilder sb, List<UserImpression> impressions) {
        if (impressions == null || impressions.isEmpty()) {
            return;
        }
        sb.append("\n【AI 对你的长期观察（主观印象，可能不准，只作参考，不要当事实强加）】\n");
        for (UserImpression impression : impressions) {
            if (impression.getContent() == null || impression.getContent().isBlank()) {
                continue;
            }
            sb.append("- ").append(truncate(impression.getContent().strip(),
                    MAX_IMPRESSION_CONTENT)).append("\n");
        }
    }

    /**
     * 记忆段。每条带记录日期并明确标成「记得的事」，
     * 让模型把它当回忆而不是此刻正在发生的事；不额外加行为规则。
     */
    private static void appendMemories(StringBuilder sb, List<UserMemory> memories) {
        if (memories == null || memories.isEmpty()) {
            return;
        }
        sb.append("\n【你记得的过去信息（不是现在发生的事；CHAT 只作背景，不当学习结论）】\n");
        for (UserMemory memory : memories) {
            if (memory.getContent() == null || memory.getContent().isBlank()) {
                continue;
            }
            String category = memory.getCategory() == null ? "CHAT" : memory.getCategory();
            sb.append("- [记忆");
            if (memory.getCreateTime() != null) {
                sb.append("·").append(memory.getCreateTime().toLocalDate());
            }
            sb.append("·").append(category).append("] ")
                    .append(truncate(memory.getContent().strip(), MAX_MEMORY_CONTENT))
                    .append("\n");
        }
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }
}
