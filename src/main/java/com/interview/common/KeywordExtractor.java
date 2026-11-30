package com.interview.common;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 从用户提问里抽取英文/技术关键词。
 *
 * 背景：MySQL ngram 解析器只索引中日韩字符的 n-gram，英文单词（Java、AQS、JVM）
 * 不进全文索引，MATCH 查不到。检索时用这里抽出的英文词做 LIKE 兜底。
 */
public final class KeywordExtractor {

    /** 技术词常见字符：字母开头，可带数字、下划线、+、#（C++、C#） */
    private static final Pattern ASCII_WORD = Pattern.compile("[A-Za-z][A-Za-z0-9_+#]{1,}");

    /** 问句里的高频英文，搜出来只会是噪音 */
    private static final Set<String> STOP_WORDS = Set.of(
            "how", "what", "why", "when", "where", "which", "who", "the", "and", "or",
            "is", "are", "was", "were", "be", "been", "to", "of", "in", "on", "for",
            "with", "i", "you", "me", "my", "your", "can", "could", "should", "would",
            "do", "does", "did", "it", "this", "that", "please", "tell");

    /** 最多取 5 个词，避免把 SQL 的 OR 条件拉太长 */
    private static final int MAX_KEYWORDS = 5;

    private KeywordExtractor() {
    }

    public static List<String> extract(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        LinkedHashSet<String> keywords = new LinkedHashSet<>();
        Matcher matcher = ASCII_WORD.matcher(text);
        while (matcher.find() && keywords.size() < MAX_KEYWORDS) {
            String word = matcher.group();
            if (!STOP_WORDS.contains(word.toLowerCase())) {
                keywords.add(word);
            }
        }
        return new ArrayList<>(keywords);
    }
}
