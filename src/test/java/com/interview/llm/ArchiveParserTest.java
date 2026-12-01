package com.interview.llm;

import com.interview.common.BizException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArchiveParserTest {

    @Test
    void parsesImpressionObjects() {
        String raw = """
                {"items":[{"category":"STUDY","content":"AQS 用 state 表示重入次数","keywords":["AQS"]}],
                 "impressions":[{"trait":"先结论后原因","content":"回答时习惯先给结论再补原因"}]}
                """;
        ArchiveResult result = ArchiveParser.parse(raw);
        assertEquals(1, result.getItems().size());
        assertEquals(1, result.getImpressions().size());
        assertEquals("先结论后原因", result.getImpressions().get(0).getTrait());
    }

    @Test
    void dropsLegacyStringImpressions() {
        ArchiveResult result = ArchiveParser.parse(
                "{\"items\":[],\"impressions\":[\"没有 trait 的旧格式\"]}");
        assertTrue(result.getImpressions().isEmpty());
    }

    @Test
    void dropsImpressionWithoutTraitOrContent() {
        ArchiveResult result = ArchiveParser.parse("""
                {"items":[],"impressions":[
                  {"trait":"","content":"缺 trait"},
                  {"trait":"缺内容","content":"  "},
                  {"trait":"有效","content":"保留这条"}
                ]}
                """);
        assertEquals(1, result.getImpressions().size());
        assertEquals("有效", result.getImpressions().get(0).getTrait());
    }

    @Test
    void limitsTraitAndContentLength() {
        String longTrait = "很".repeat(30);
        String longContent = "长".repeat(80);
        ArchiveResult result = ArchiveParser.parse(
                "{\"items\":[],\"impressions\":[{\"trait\":\"" + longTrait
                        + "\",\"content\":\"" + longContent + "\"}]}");
        assertEquals(20, result.getImpressions().get(0).getTrait().length());
        assertEquals(50, result.getImpressions().get(0).getContent().length());
    }

    @Test
    void rejectsIllegalCategory() {
        assertThrows(BizException.class, () -> ArchiveParser.parse(
                "{\"items\":[{\"category\":\"OTHER\",\"content\":\"x\",\"keywords\":[]}],\"impressions\":[]}"));
    }

    @Test
    void acceptsEmptyImpressions() {
        assertEquals(List.of(), ArchiveParser.parse("{\"items\":[]}").getImpressions());
    }
}
