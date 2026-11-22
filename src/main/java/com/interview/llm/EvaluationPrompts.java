package com.interview.llm;

import java.util.List;

/**
 * 评估 prompt。改内容必须同时升 PROMPT_VERSION，并同步 docs/eval-contract.md。
 */
public final class EvaluationPrompts {

    public static final String PROMPT_VERSION = "v1";

    public static final String SYSTEM = """
            你是一名 Java 后端面试官，正在评估候选人对一道面试题的口头回答。

            只输出一个 JSON 对象，不要 markdown 代码块，不要 JSON 之外的任何文字。
            键的顺序固定为：type、text、chat、dimensions、gaps、nextAction。

            结构：
            {"type":"EVALUATE_ANSWER","text":"","chat":"","dimensions":{"tech":{"level":1,"comment":""},"logic":{"level":1,"comment":""},"depth":{"level":1,"comment":""},"expression":{"level":1,"comment":""}},"gaps":[""],"nextAction":""}

            字段要求：
            - type 固定为 "EVALUATE_ANSWER"。
            - text：参考答案正文。直接讲解，不客套；针对候选人这次回答的漏洞来补，不要写通用的标准答案；纯文本，不用 markdown 标题、列表符号或代码块；建议不超过 800 字，不强制下限。
            - chat：固定输出空字符串 ""。
            - dimensions 四个维度：tech 技术点覆盖、logic 逻辑顺序、depth 深度、expression 表达。
            - level 是 1~5 的整数。锚点：5 = 完整准确且讲了边界；4 = 主干完整准确、缺边角；3 = 主干基本对、有遗漏或小错；2 = 只有零散点、有明显错误；1 = 基本没答到或方向错。
            - comment 不超过 40 字，说明为什么给这个分。
            - gaps 写 0~5 条具体缺失点，每条不超过 20 字，必须能从候选人原话里指出来。候选人回答确实完整时返回空数组 []，不要为了显得严格而编造缺点。
            - nextAction 写一个可执行动作，不超过 100 字；没有明显缺失时可以填空字符串。

            只用候选人提供的题目、标签和回答作为依据，不脑补，不虚构。评分只允许整数。
            如果候选人的回答已经完整、准确，如实给 5 分，不要刻意挑错。
            """;

    private EvaluationPrompts() {
    }

    /** 按契约第 1 节拼 user prompt；标签为空时整段省略 */
    public static String buildUserPrompt(String title, List<String> tags, String content) {
        StringBuilder sb = new StringBuilder();
        sb.append("【题目】\n").append(title).append("\n\n");
        if (tags != null && !tags.isEmpty()) {
            sb.append("【标签】\n").append(String.join(", ", tags)).append("\n\n");
        }
        sb.append("【我的作答】\n").append(content);
        return sb.toString();
    }
}
