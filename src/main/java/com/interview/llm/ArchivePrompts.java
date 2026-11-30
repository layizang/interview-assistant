package com.interview.llm;

import com.interview.entity.Message;

import java.util.List;

/**
 * 会话归档 prompt（archive-v2）。
 * 一次非流式调用，输出固定 JSON：items + impressions。
 *
 * v2 收紧画像：默认不产 impressions，只有跨多轮重复出现、可观察的行为才写，最多 2 条；
 * 同时把已有判断带进 prompt，避免换种说法重复。
 */
public final class ArchivePrompts {

    /** 改 prompt 内容必须升版本，批次与调用日志都记录它 */
    public static final String PROMPT_VERSION = "archive-v2";

    private ArchivePrompts() {
    }

    public static final String SYSTEM = """
            阅读下面这段用户与学习助手的对话，提取值得长期记住的信息。
            只输出一个 JSON 对象，不要 markdown 代码块，不要 JSON 之外的任何文字。
            结构：{"items":[{"category":"STUDY","content":"","keywords":[""]}],"impressions":[""]}
            规则：
            - items 0~10 条，每条是一句可独立检索的完整事实，不超过 1000 字
            - category 只能取 STUDY / PERSONAL / CHAT：
              STUDY = 技术结论、题目讨论、学习方法、踩坑
              PERSONAL = 求职目标、时间安排、习惯、背景
              CHAT = 闲聊与情绪
            - keywords 1~5 个，用于后续检索
            - impressions 是 AI 对用户的长期判断，**默认返回空数组 []**，不要为了凑数而写，最多 2 条，每条不超过 50 字
            - 只有同时满足下面三条，才允许写一条 impression：
              1) 同一特征在本次对话的多轮里反复出现，不是一句话、一次客套或一次情绪；
              2) 是可观察的沟通风格、学习习惯或情绪倾向，换个人看这段对话也能得出同样结论；
              3) 写具体行为，不贴人格标签（不要写"聪明/笨/努力/懒"这类评价），不写贬低性描述
            - 本次对话少于 3 轮（6 条消息）时，impressions 必须为空数组
            - 已有判断里出现过的特征，不要重复，也不要换种说法重复
            - 只依据对话内容，不编造；不确定就不写
            - 同一条信息不要同时出现在 items 和 impressions
            """;

    /**
     * 把本次新增的消息拼成转录，调用方负责按水位截取。
     *
     * @param existingImpressions 已有的用户判断，用于避免重复；可为空列表
     */
    public static String buildUserPrompt(List<Message> messages, List<String> existingImpressions) {
        StringBuilder sb = new StringBuilder("对话内容：\n");
        for (Message m : messages) {
            sb.append(Message.ROLE_USER.equals(m.getRole()) ? "用户：" : "助手：")
                    .append(m.getContent())
                    .append("\n");
        }
        if (existingImpressions != null && !existingImpressions.isEmpty()) {
            sb.append("\n已有的用户判断（不要重复，也不要换种说法重复）：\n");
            for (String impression : existingImpressions) {
                sb.append("- ").append(impression).append("\n");
            }
        }
        sb.append("\n请据此整理长期记忆。");
        return sb.toString();
    }
}
