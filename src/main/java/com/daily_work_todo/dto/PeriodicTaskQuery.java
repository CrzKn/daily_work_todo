package com.daily_work_todo.dto;

import com.daily_work_todo.common.SqlLike;
import lombok.Data;

/**
 * 周期任务规则分页与查询参数
 */
@Data
public class PeriodicTaskQuery {

    /** 页码上限：避免超大 OFFSET 拖慢查询，同时防止 (page-1)*size 乘法溢出 */
    private static final long MAX_PAGE = 100_000L;

    /** 关键字，匹配规则标题或内容 */
    private String keyword;

    /** 启用状态：1 启用、0 停用，为空时不限制 */
    private Integer enableStatus;

    /** 页码，从 1 开始 */
    private Integer page;

    /** 每页条数 */
    private Integer size;

    public long normalizedPage() {
        if (page == null || page < 1) {
            return 1;
        }
        return Math.min(page, MAX_PAGE);
    }

    public long normalizedSize() {
        int value = size == null ? 10 : size;
        return Math.min(Math.max(value, 1), 100);
    }

    public long offset() {
        return (normalizedPage() - 1) * normalizedSize();
    }

    public void normalize() {
        if (keyword != null) {
            keyword = keyword.trim();
            // 转义 % 与 _，避免「100%」这类关键字被当成通配符扩大匹配范围
            keyword = keyword.isEmpty() ? null : SqlLike.escape(keyword);
        }
    }
}
