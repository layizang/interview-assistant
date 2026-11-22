package com.interview.llm;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TextFieldExtractorTest {

    private List<String> feed(String... chunks) {
        List<String> out = new ArrayList<>();
        TextFieldExtractor extractor = new TextFieldExtractor(out::add);
        for (String c : chunks) {
            extractor.accept(c);
        }
        return out;
    }

    /** 产出可能按 chunk 分成多段，调用方本来就是拼接消费，这里模拟拼接 */
    private String joined(String... chunks) {
        return String.join("", feed(chunks));
    }

    @Test
    void extractsTextAcrossChunks() {
        assertEquals("你好世界",
                joined("{\"type\":\"EVALUATE_ANSWER\",\"te", "xt\":\"你好世界\",\"dimensions\":{}}"));
    }

    @Test
    void ignoresOtherStringFields() {
        // type 的值里也出现了 text 这个词，不能被误认
        assertEquals("正文",
                joined("{\"type\":\"NOT_text_KEY\",\"text\":\"正文\",\"next\":\"text\"}"));
    }

    @Test
    void handlesEscapesSplitAcrossChunks() {
        assertEquals("第一行\n第二行\t\"引号\"",
                joined("{\"text\":\"第一行", "\\n第二行", "\\t\\\"引号", "\\\"\"}"));
    }

    @Test
    void handlesUnicodeEscapeSplitAcrossChunks() {
        assertEquals("你好",
                joined("{\"text\":\"", "\\u4f", "60\\u59", "7d\"}"));
    }

    @Test
    void stopsAtClosingQuote() {
        assertEquals("abc",
                joined("{\"text\":\"abc\",\"dimensions\":{\"tech\":{\"comment\":\"不该出现\"}}}"));
    }

    @Test
    void toleratesSpacesAroundColon() {
        assertEquals("x", joined("{\"text\" : \"x\"}"));
    }

    @Test
    void emptyTextProducesNothing() {
        assertEquals("", joined("{\"text\":\"\",\"gaps\":[]}"));
    }
}
