package com.daily_work_todo.dto;

import com.daily_work_todo.common.AppTime;
import com.daily_work_todo.common.SqlLike;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 任务分页与查询参数：任务看板与已归档列表共用
 */
@Data
public class PersonalTaskQuery {

    /** 页码上限：避免超大 OFFSET 拖慢查询，同时防止 (page-1)*size 乘法溢出 */
    private static final long MAX_PAGE = 100_000L;

    /** 关键字，匹配任务标题或内容 */
    private String keyword;

    /** 优先级id */
    private String priorityId;

    /** 标签id，多选时逗号分隔，命中任一标签即匹配 */
    private String tagId;

    /** 状态id，为空时不限制状态 */
    private String ptStatusId;

    /** 仅查询未分类任务：状态为空或不在未删除的状态列表中 */
    private Boolean uncategorized;

    /** 归档时间起（含当天） */
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate archivedStart;

    /** 归档时间止（含当天） */
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate archivedEnd;

    /** 查询执行时间，供未来 7 天筛选使用 */
    private LocalDateTime now;

    /** 未来 7 天筛选的右边界（不含） */
    private LocalDateTime next7Days;

    /** 归档时间右边界（不含），由 archivedEnd 加一天得到 */
    private LocalDate archivedEndExclusive;

    /** 业务时区当天 00:00，供「今日到期」筛选使用 */
    private LocalDateTime todayStart;

    /** 业务时区次日 00:00，供「今日到期」筛选使用 */
    private LocalDateTime todayEnd;

    /** 截止日期筛选：today 今日到期、overdue 已逾期、next7days 未来 7 天；为空不限制 */
    private String deadlineFilter;

    /** 页码，从 1 开始 */
    private Integer page;

    /** 每页条数 */
    private Integer size;

    /** 拆分后的标签id，供 SQL 遍历使用 */
    private List<String> tagIds;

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

    /**
     * 整理查询条件：生成 SQL 派生时间参数，关键字去首尾空格，逗号分隔的标签拆分为列表
     */
    public void normalize() {
        now = AppTime.now();
        next7Days = now.plusDays(7);
        LocalDate today = now.toLocalDate();
        todayStart = today.atStartOfDay();
        todayEnd = today.plusDays(1).atStartOfDay();
        archivedEndExclusive = archivedEnd == null ? null : archivedEnd.plusDays(1);
        if (keyword != null) {
            keyword = keyword.trim();
            // 转义 % 与 _，避免「100%」这类关键字被当成通配符扩大匹配范围
            keyword = keyword.isEmpty() ? null : SqlLike.escape(keyword);
        }
        if (deadlineFilter != null) {
            deadlineFilter = deadlineFilter.trim();
            if (!"today".equals(deadlineFilter) && !"overdue".equals(deadlineFilter)
                    && !"next7days".equals(deadlineFilter)) {
                deadlineFilter = null;
            }
        }
        List<String> ids = new ArrayList<>();
        if (tagId != null) {
            for (String id : tagId.split(",")) {
                String trimmed = id.trim();
                if (!trimmed.isEmpty() && !ids.contains(trimmed)) {
                    ids.add(trimmed);
                }
            }
        }
        tagIds = ids;
    }
}
