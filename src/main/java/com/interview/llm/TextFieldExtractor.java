package com.interview.llm;

import java.util.function.Consumer;

/**
 * 从流式 JSON 里增量提取 "text" 字段的字符串值。
 *
 * 模型输出形如 {"type":"...","text":"正文","dimensions":...}，流式时会被任意位置切分，
 * 甚至转义序列、Unicode 转义（反斜杠 u 加四位十六进制）也可能跨 chunk。这个类维护跨 chunk 状态：
 * 只在 text 的字符串内容上回调，其它 JSON 片段全部丢弃。
 *
 * 用法：每收到一段原始 delta 调一次 accept()。
 */
public class TextFieldExtractor {

    private static final String KEY = "\"text\"";

    private enum State { SEEK_KEY, SEEK_COLON, SEEK_QUOTE, IN_STRING, ESCAPE, UNICODE, DONE }

    private final Consumer<String> onText;

    /** 找 key 用的滚动窗口，保留少量字符避免无限增长 */
    private final StringBuilder window = new StringBuilder();
    private final StringBuilder unicode = new StringBuilder();
    private State state = State.SEEK_KEY;

    public TextFieldExtractor(Consumer<String> onText) {
        this.onText = onText;
    }

    public void accept(String chunk) {
        if (chunk == null || chunk.isEmpty() || state == State.DONE) {
            return;
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < chunk.length(); i++) {
            step(chunk.charAt(i), out);
        }
        if (!out.isEmpty()) {
            onText.accept(out.toString());
        }
    }

    private void step(char c, StringBuilder out) {
        switch (state) {
            case SEEK_KEY -> seekKey(c, out);
            case SEEK_COLON -> {
                if (c == ':') {
                    state = State.SEEK_QUOTE;
                } else if (!Character.isWhitespace(c)) {
                    // "text" 出现在别的字符串里，重新找
                    state = State.SEEK_KEY;
                    seekKey(c, out);
                }
            }
            case SEEK_QUOTE -> {
                if (c == '"') {
                    state = State.IN_STRING;
                } else if (!Character.isWhitespace(c)) {
                    // text 不是字符串（如 null），没有可展示内容
                    state = State.DONE;
                }
            }
            case IN_STRING -> inString(c, out);
            case ESCAPE -> escape(c, out);
            case UNICODE -> unicode(c, out);
            case DONE -> {
            }
        }
    }

    private void seekKey(char c, StringBuilder out) {
        window.append(c);
        int idx = window.indexOf(KEY);
        if (idx >= 0) {
            // key 之后可能还有同一 chunk 的剩余字符，继续按后续状态处理
            String rest = window.substring(idx + KEY.length());
            window.setLength(0);
            state = State.SEEK_COLON;
            for (int i = 0; i < rest.length(); i++) {
                step(rest.charAt(i), out);
            }
        } else if (window.length() > KEY.length() * 2) {
            window.delete(0, window.length() - KEY.length());
        }
    }

    private void inString(char c, StringBuilder out) {
        if (c == '\\') {
            state = State.ESCAPE;
        } else if (c == '"') {
            state = State.DONE;
        } else {
            out.append(c);
        }
    }

    private void escape(char c, StringBuilder out) {
        switch (c) {
            case 'n' -> { out.append('\n'); state = State.IN_STRING; }
            case 't' -> { out.append('\t'); state = State.IN_STRING; }
            case 'r' -> { out.append('\r'); state = State.IN_STRING; }
            case 'b' -> { out.append('\b'); state = State.IN_STRING; }
            case 'f' -> { out.append('\f'); state = State.IN_STRING; }
            case '"' -> { out.append('"'); state = State.IN_STRING; }
            case '\\' -> { out.append('\\'); state = State.IN_STRING; }
            case '/' -> { out.append('/'); state = State.IN_STRING; }
            case 'u' -> { unicode.setLength(0); state = State.UNICODE; }
            default -> { out.append(c); state = State.IN_STRING; }
        }
    }

    private void unicode(char c, StringBuilder out) {
        unicode.append(c);
        if (unicode.length() == 4) {
            try {
                out.append((char) Integer.parseInt(unicode.toString(), 16));
            } catch (NumberFormatException e) {
                out.append('?');
            }
            unicode.setLength(0);
            state = State.IN_STRING;
        }
    }
}
