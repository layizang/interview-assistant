package com.interview.service.impl;

import com.interview.config.AssistantProperties;
import com.interview.entity.UserImpression;
import com.interview.llm.ArchiveResult;
import com.interview.llm.EmbeddingClient;
import com.interview.mapper.UserImpressionMapper;
import com.interview.service.UserEmbeddingConfigService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 纯函数 + 匹配主流程（Mapper 与 embedding 客户端用 mock）。
 */
class ImpressionMatcherTest {

    @Test
    void normalizeStripsWhitespaceAndPunctuation() {
        assertEquals("先结论后原因", ImpressionMatcher.normalize(" 先结论、后原因！ "));
        assertEquals("javajuc", ImpressionMatcher.normalize("Java/JUC"));
        assertEquals("", ImpressionMatcher.normalize(null));
    }

    @Test
    void cosineOfSameVectorIsOne() {
        float[] a = {0.2f, 0.5f, 0.1f};
        assertEquals(1.0, ImpressionMatcher.cosine(a, a), 1e-6);
    }

    @Test
    void cosineOfOrthogonalVectorsIsZero() {
        assertEquals(0.0, ImpressionMatcher.cosine(new float[]{1, 0}, new float[]{0, 1}), 1e-6);
    }

    @Test
    void cosineRejectsDimensionMismatch() {
        assertEquals(0.0, ImpressionMatcher.cosine(new float[]{1, 0}, new float[]{1, 0, 0}), 1e-6);
    }

    @Test
    void bigramIsOneForIdenticalText() {
        assertEquals(1.0, ImpressionMatcher.bigramJaccard(
                "先结论后原因：他习惯先说结果", "先结论后原因：他习惯先说结果"), 1e-6);
    }

    @Test
    void bigramIsLowForUnrelatedText() {
        assertTrue(ImpressionMatcher.bigramJaccard(
                "先结论后原因：他习惯先说结果", "复习时容易拖延到晚上") < 0.2);
    }

    @Test
    void embedTextSkipsLegacyTrait() {
        assertEquals("他习惯先给结论",
                ImpressionMatcher.embedText("legacy-12", "他习惯先给结论"));
        assertEquals("先结论后原因：他习惯先给结论",
                ImpressionMatcher.embedText("先结论后原因", "他习惯先给结论"));
    }

    @Test
    void matchesExistingRowByTrait() {
        UserImpression row = new UserImpression();
        row.setId(9L);
        row.setTrait("先结论后原因！");
        row.setContent("他回答时先说结论");
        row.setConfirmed(0);
        row.setHitCount(1);
        row.setEmbeddingModel(null);

        UserImpressionMapper mapper = mock(UserImpressionMapper.class);
        when(mapper.selectList(any())).thenReturn(List.of(row));
        EmbeddingClient client = mock(EmbeddingClient.class);
        UserEmbeddingConfigService embeddingConfigService = mock(UserEmbeddingConfigService.class);

        ImpressionMatcher matcher = new ImpressionMatcher(mapper, client, embeddingConfigService,
                new AssistantProperties());
        ArchiveResult.Impression incoming = new ArchiveResult.Impression();
        incoming.setTrait("先结论、后原因");
        incoming.setContent("他习惯先给结论");

        List<ImpressionMatcher.Decision> decisions = matcher.match(1L, List.of(incoming));
        assertEquals(1, decisions.size());
        assertEquals(9L, decisions.get(0).getMatchedId());
        assertEquals("trait", decisions.get(0).getMatchedBy());
    }

    @Test
    void createsNewCandidateWhenNothingMatches() {
        UserImpressionMapper mapper = mock(UserImpressionMapper.class);
        when(mapper.selectList(any())).thenReturn(List.of());
        EmbeddingClient client = mock(EmbeddingClient.class);
        UserEmbeddingConfigService embeddingConfigService = mock(UserEmbeddingConfigService.class);

        ImpressionMatcher matcher = new ImpressionMatcher(mapper, client, embeddingConfigService,
                new AssistantProperties());
        ArchiveResult.Impression incoming = new ArchiveResult.Impression();
        incoming.setTrait("复习易拖延");
        incoming.setContent("他常把复习拖到晚上");

        List<ImpressionMatcher.Decision> decisions = matcher.match(1L, List.of(incoming));
        assertEquals(1, decisions.size());
        assertNull(decisions.get(0).getMatchedId());
        assertEquals("new", decisions.get(0).getMatchedBy());
    }
}
