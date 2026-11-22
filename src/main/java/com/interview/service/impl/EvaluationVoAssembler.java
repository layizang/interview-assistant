package com.interview.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.interview.entity.Answer;
import com.interview.entity.AnswerEvaluation;
import com.interview.vo.AnswerEvaluationVo;
import com.interview.vo.EvaluationDimensionVo;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 把 answer + answer_evaluation 组装成接口 VO。
 * 4.5 详情、4.6 轮询、4.7 done 事件共用，保证三处字段形状一致。
 */
@Component
public class EvaluationVoAssembler {

    public AnswerEvaluationVo toVo(Answer answer, AnswerEvaluation ev) {
        AnswerEvaluationVo vo = new AnswerEvaluationVo();
        vo.setAiAnswer(answer.getAiAnswer());
        vo.setDimensions(List.of(
                new EvaluationDimensionVo("tech", "技术点覆盖", ev.getTechLevel(), comment(ev, "tech")),
                new EvaluationDimensionVo("logic", "逻辑顺序", ev.getLogicLevel(), comment(ev, "logic")),
                new EvaluationDimensionVo("depth", "深度", ev.getDepthLevel(), comment(ev, "depth")),
                new EvaluationDimensionVo("expression", "表达", ev.getExpressionLevel(), comment(ev, "expression"))));
        vo.setGaps(StrUtil.isBlank(ev.getGaps()) ? List.of() : JSONUtil.toList(ev.getGaps(), String.class));
        vo.setNextAction(ev.getNextAction());
        vo.setPromptVersion(ev.getPromptVersion());
        vo.setCreateTime(ev.getCreateTime());
        return vo;
    }

    /** 维度评语不单独建列，存在 raw_result 的 dimensions.<key>.comment 里 */
    private String comment(AnswerEvaluation ev, String key) {
        if (StrUtil.isBlank(ev.getRawResult())) {
            return "";
        }
        try {
            Object v = JSONUtil.getByPath(JSONUtil.parseObj(ev.getRawResult()),
                    "dimensions." + key + ".comment");
            return v == null ? "" : v.toString();
        } catch (Exception e) {
            return "";
        }
    }
}
