package com.interview.service.impl;

import com.interview.config.AssistantProperties;
import com.interview.entity.UserMemory;
import com.interview.llm.EmbeddingClient;
import com.interview.llm.EmbeddingConfig;
import com.interview.mapper.UserImpressionMapper;
import com.interview.mapper.UserMemoryMapper;
import com.interview.service.UserEmbeddingConfigService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MemoryRetrieverTest {

    private final UserImpressionMapper impressionMapper = mock(UserImpressionMapper.class);
    private final UserMemoryMapper memoryMapper = mock(UserMemoryMapper.class);
    private final UserEmbeddingConfigService configService = mock(UserEmbeddingConfigService.class);
    private final EmbeddingClient embeddingClient = mock(EmbeddingClient.class);
    private final AssistantProperties props = new AssistantProperties();

    private MemoryRetriever retriever() {
        return new MemoryRetriever(impressionMapper, memoryMapper, props, configService, embeddingClient);
    }

    private UserMemory memory(long id, String category, String content,
                              String embedding, String model) {
        UserMemory memory = new UserMemory();
        memory.setId(id);
        memory.setCategory(category);
        memory.setContent(content);
        memory.setEmbedding(embedding);
        memory.setEmbeddingModel(model);
        return memory;
    }

    @Test
    void vectorSearchPicksBySimilarityAndQuota() {
        EmbeddingConfig config = new EmbeddingConfig("http://x", "k", "m");
        when(configService.find(1L)).thenReturn(config);
        when(embeddingClient.available(config)).thenReturn(true);
        UserMemory study = memory(1L, UserMemory.CATEGORY_STUDY, "AQS 用 state 表示重入次数",
                "[1.0,0.0]", "m");
        UserMemory chat = memory(2L, UserMemory.CATEGORY_CHAT, "昨晚熬夜",
                "[0.0,1.0]", "m");
        when(memoryMapper.selectList(any())).thenReturn(List.of(study, chat));
        when(embeddingClient.embedOne(config, "AQS 是什么")).thenReturn(new float[]{1, 0});

        List<UserMemory> result = retriever().memories(1L, "AQS 是什么");

        assertEquals(List.of(study), result);
        verify(embeddingClient, never()).embed(any(), anyList());
    }

    /**
     * 缺向量的记忆会在检索时临时补算。回写走 MyBatis-Plus LambdaWrapper，
     * 纯单测没有 TableInfo 缓存，这里只验证补算本身；回写由开发库冒烟覆盖。
     */
    @Test
    void missingVectorIsEmbeddedOnTheFly() {
        EmbeddingConfig config = new EmbeddingConfig("http://x", "k", "m");
        when(configService.find(1L)).thenReturn(config);
        when(embeddingClient.available(config)).thenReturn(true);
        UserMemory study = memory(1L, UserMemory.CATEGORY_STUDY, "AQS 用 state 表示重入次数",
                null, null);
        when(memoryMapper.selectList(any())).thenReturn(List.of(study));
        when(embeddingClient.embed(eq(config), anyList()))
                .thenReturn(List.of(new float[]{1, 0}));
        when(embeddingClient.embedOne(config, "AQS")).thenReturn(new float[]{1, 0});

        List<UserMemory> result = retriever().memories(1L, "AQS");

        assertEquals(1, result.size());
        verify(embeddingClient).embed(eq(config), anyList());
    }

    @Test
    void fallsBackToKeywordSearchWithoutEmbedding() {
        when(configService.find(1L)).thenReturn(null);
        UserMemory study = memory(1L, UserMemory.CATEGORY_STUDY, "AQS 用 state 表示重入次数",
                null, null);
        when(memoryMapper.searchByKeywords(eq(1L), anyList(), anyInt()))
                .thenReturn(List.of(study));
        when(memoryMapper.search(eq(1L), anyString(), anyInt())).thenReturn(List.of());

        List<UserMemory> result = retriever().memories(1L, "AQS");

        assertEquals(List.of(study), result);
        verify(embeddingClient, never()).embedOne(any(), anyString());
    }
}
