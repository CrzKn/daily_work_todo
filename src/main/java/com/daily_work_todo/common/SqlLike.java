package com.daily_work_todo.common;

/**
 * LIKE 关键字转义：用户输入中的通配符必须按字面量匹配。
 * <p>
 * 转义符固定为 {@code !} 而非反斜杠：H2 与 MySQL 对字符串字面量里反斜杠的处理不一致
 * （MySQL 中 {@code '\'} 会吞掉结尾引号），使用 {@code !} 可在双库下写出同一份 SQL，
 * 对应 Mapper 中需成对出现 {@code ESCAPE '!'}。
 */
public final class SqlLike {

    /** 转义符，必须与 Mapper 中 {@code ESCAPE '!'} 保持一致 */
    public static final char ESCAPE = '!';

    private SqlLike() {
    }

    /**
     * 转义 {@code %}、{@code _} 与转义符本身，使关键字按字面量做模糊匹配
     */
    public static String escape(String keyword) {
        if (keyword == null || keyword.isEmpty()) {
            return keyword;
        }
        StringBuilder sb = new StringBuilder(keyword.length() + 8);
        for (int i = 0; i < keyword.length(); i++) {
            char c = keyword.charAt(i);
            if (c == ESCAPE || c == '%' || c == '_') {
                sb.append(ESCAPE);
            }
            sb.append(c);
        }
        return sb.toString();
    }
}
