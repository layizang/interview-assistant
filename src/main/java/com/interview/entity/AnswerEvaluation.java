package com.interview.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 一份作答的 AI 评估结果。四维拆成四列（而不是塞一个 JSON），
 * 是为了统计模块能直接 GROUP BY 算弱项、做索引。
 * uk(answer_id) 保证一份作答只保留最新一次评估。
 */
@Data
@TableName("answer_evaluation")
@NoArgsConstructor
@AllArgsConstructor
public class AnswerEvaluation {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long answerId;

    /** 产出这份结果的 LLM 调用 id，用于回溯成本 */
    private Long llmCallId;

    /** 技术点覆盖 1~5 */
    private Integer techLevel;

    /** 逻辑顺序 1~5 */
    private Integer logicLevel;

    /** 深度 1~5 */
    private Integer depthLevel;

    /** 表达 1~5 */
    private Integer expressionLevel;

    /**
     * 具体缺失点，JSON 数组原文，如 ["未提及偏向锁已废弃","未说明锁升级不可逆"]。
     * 转 VO 时用 JSONUtil.toList(gaps, String.class) 解析。
     */
    private String gaps;

    /** 下一步改进动作 */
    private String nextAction;

    /** LLM 完整原始返回（JSON），改 prompt 后可拿旧结果做对比 */
    private String rawResult;

    /** 产出这份结果的 prompt 版本 */
    private String promptVersion;

    private LocalDateTime createTime;
}
