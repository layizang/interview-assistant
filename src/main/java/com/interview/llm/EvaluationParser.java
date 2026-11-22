package com.interview.llm;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.interview.common.BizException;
import com.interview.common.ErrorCode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 把 LLM 返回的原始 JSON 解析成 EvaluationResult，并做契约校验。
 * 校验失败抛 BizException(AI_SERVICE_ERROR)，调用方记为 FAILED，原始文本仍写进 raw_result。
 */
public final class EvaluationParser {

    public static final List<String> DIMENSION_KEYS = List.of("tech", "logic", "depth", "expression");

    private EvaluationParser() {
    }

    public static EvaluationResult parse(String raw) {
        JSONObject json;
        try {
            json = JSONUtil.parseObj(raw);
        } catch (Exception e) {
            throw new BizException(ErrorCode.AI_SERVICE_ERROR, "评估结果不是合法 JSON：" + e.getMessage());
        }

        String type = json.getStr("type");
        if (!"EVALUATE_ANSWER".equals(type)) {
            throw new BizException(ErrorCode.AI_SERVICE_ERROR, "评估结果 type 不正确：" + type);
        }

        String text = json.getStr("text");
        if (text == null || text.isBlank()) {
            throw new BizException(ErrorCode.AI_SERVICE_ERROR, "评估结果缺少 text");
        }

        JSONObject dimsJson = json.getJSONObject("dimensions");
        if (dimsJson == null) {
            throw new BizException(ErrorCode.AI_SERVICE_ERROR, "评估结果缺少 dimensions");
        }
        Map<String, EvaluationResult.Dimension> dimensions = new LinkedHashMap<>();
        for (String key : DIMENSION_KEYS) {
            JSONObject item = dimsJson.getJSONObject(key);
            if (item == null) {
                throw new BizException(ErrorCode.AI_SERVICE_ERROR, "评估结果缺少维度 " + key);
            }
            int level = item.getInt("level", -1);
            if (level < 1 || level > 5) {
                throw new BizException(ErrorCode.AI_SERVICE_ERROR, "维度 " + key + " 分数越界：" + level);
            }
            dimensions.put(key, new EvaluationResult.Dimension(level, item.getStr("comment", "")));
        }

        List<String> gaps = new ArrayList<>();
        JSONArray gapsJson = json.getJSONArray("gaps");
        if (gapsJson != null) {
            for (Object o : gapsJson) {
                if (o != null) {
                    gaps.add(o.toString());
                }
            }
        }

        EvaluationResult result = new EvaluationResult();
        result.setType(type);
        result.setText(text);
        result.setChat(json.getStr("chat", ""));
        result.setDimensions(dimensions);
        result.setGaps(gaps);
        result.setNextAction(json.getStr("nextAction", ""));
        return result;
    }
}
