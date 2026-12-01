package com.interview.llm;

import com.interview.entity.UserImpression;
import com.interview.entity.UserMemory;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatPromptsTest {

    @Test
    void memoryLineCarriesRecordDateAndIsMarkedAsMemory() {
        UserMemory memory = new UserMemory();
        memory.setCategory(UserMemory.CATEGORY_CHAT);
        memory.setContent("昨晚熬夜，今天很困");
        memory.setCreateTime(LocalDateTime.of(2026, 11, 30, 23, 10));

        String prompt = ChatPrompts.buildSystemPrompt(null, List.of(), List.of(memory));

        assertTrue(prompt.contains("【你记得的过去信息（不是现在发生的事"));
        assertTrue(prompt.contains("[记忆·2026-11-30·CHAT] 昨晚熬夜，今天很困"));
    }

    @Test
    void memoryWithoutCreateTimeOmitsDate() {
        UserMemory memory = new UserMemory();
        memory.setCategory(UserMemory.CATEGORY_STUDY);
        memory.setContent("AQS 用 state 表示重入次数");

        String prompt = ChatPrompts.buildSystemPrompt(null, List.of(), List.of(memory));

        assertTrue(prompt.contains("[记忆·STUDY] AQS 用 state 表示重入次数"));
        assertFalse(prompt.contains("记忆·null"));
    }

    @Test
    void impressionsAreLabeledAsLongTermObservation() {
        UserImpression impression = new UserImpression();
        impression.setContent("他习惯先给结论再补原因");

        String prompt = ChatPrompts.buildSystemPrompt(null, List.of(impression), List.of());

        assertTrue(prompt.contains("【AI 对你的长期观察"));
        assertTrue(prompt.contains("- 他习惯先给结论再补原因"));
    }
}
