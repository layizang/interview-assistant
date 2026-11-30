package com.interview.service.impl;

import cn.hutool.json.JSONUtil;
import com.interview.entity.Answer;
import com.interview.entity.Question;
import com.interview.entity.UserKnowledge;
import com.interview.llm.EvaluationResult;
import com.interview.mapper.UserKnowledgeMapper;
import com.interview.service.KnowledgeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 知识片段写入。summary 按规则拼，不调模型；写库走 uk(user_id, question_id) 覆盖。
 * 这里整体吞异常：片段可由 answer + answer_evaluation 随时重建，不值得让评估失败。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KnowledgeServiceImpl implements KnowledgeService {

    private static final int SUMMARY_MAX = 1000;

    private final UserKnowledgeMapper userKnowledgeMapper;

    @Override
    public void upsert(Answer answer, Question question, List<String> tags, EvaluationResult result) {
        try {
            if (answer == null || question == null || result == null || result.getDimensions() == null) {
                return;
            }
            UserKnowledge knowledge = new UserKnowledge();
            knowledge.setUserId(answer.getUserId());
            knowledge.setQuestionId(question.getId());
            knowledge.setSourceAnswerId(answer.getId());
            knowledge.setTitle(truncate(question.getTitle(), 200));
            knowledge.setTags(JSONUtil.toJsonStr(tags == null ? List.of() : tags));
            knowledge.setSummary(buildSummary(question, tags, result));
            knowledge.setTechLevel(level(result, "tech"));
            knowledge.setLogicLevel(level(result, "logic"));
            knowledge.setDepthLevel(level(result, "depth"));
            knowledge.setExpressionLevel(level(result, "expression"));
            knowledge.setGaps(JSONUtil.toJsonStr(
                    result.getGaps() == null ? List.of() : result.getGaps()));
            knowledge.setNextAction(truncate(result.getNextAction(), 500));
            userKnowledgeMapper.upsert(knowledge);
        } catch (Exception e) {
            log.warn("知识片段写入失败 answerId={} questionId={}",
                    answer == null ? null : answer.getId(),
                    question == null ? null : question.getId(), e);
        }
    }

    /** 规则拼摘要：题目、标签、四维、短板、下一步，供出题时检索 */
    private String buildSummary(Question question, List<String> tags, EvaluationResult result) {
        StringBuilder sb = new StringBuilder();
        sb.append("题目：").append(question.getTitle()).append("\n");
        if (tags != null && !tags.isEmpty()) {
            sb.append("标签：").append(String.join("、", tags)).append("\n");
        }
        sb.append("得分：tech ").append(level(result, "tech"))
                .append(" / logic ").append(level(result, "logic"))
                .append(" / depth ").append(level(result, "depth"))
                .append(" / expression ").append(level(result, "expression")).append("\n");
        List<String> gaps = result.getGaps() == null ? List.of() : result.getGaps();
        if (!gaps.isEmpty()) {
            sb.append("短板：").append(String.join("；", gaps)).append("\n");
        }
        String nextAction = result.getNextAction();
        if (nextAction != null && !nextAction.isBlank()) {
            sb.append("下一步：").append(nextAction.trim());
        }
        return truncate(sb.toString(), SUMMARY_MAX);
    }

    private int level(EvaluationResult result, String key) {
        EvaluationResult.Dimension dimension = result.getDimensions().get(key);
        return dimension == null ? 0 : dimension.getLevel();
    }

    private String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}
