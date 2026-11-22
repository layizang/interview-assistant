package com.interview.common;

/**
 * answer.status 的取值。数据库存数字，接口返回字符串，
 * 数字 → 字符串的转换在 Mapper 的 SQL 里用 CASE 做（和 QuestionMapper 一致）。
 */
public final class AnswerStatus {

    /** 草稿，可改、可删 */
    public static final int DRAFT = 0;

    /** 已提交，内容锁定，等待评估 */
    public static final int SUBMITTED = 1;

    /** 已出评 */
    public static final int EVALUATED = 2;

    /** 评估失败，可重新评估 */
    public static final int FAILED = 3;

    private AnswerStatus() {
    }
    public static String toName(int status) {
        return switch (status) {
            case DRAFT -> "DRAFT";
            case SUBMITTED -> "SUBMITTED";
            case EVALUATED -> "EVALUATED";
            case FAILED -> "FAILED";
            default -> throw new IllegalArgumentException("未知的作答状态: " + status);
        };
    }
}
