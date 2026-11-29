package com.daily_work_todo.dto;

import lombok.Data;

import java.util.List;

/**
 * 服务端分页查询结果
 */
@Data
public class PageResult<T> {

    /** 符合条件的总条数 */
    private long total;

    /** 当前页数据 */
    private List<T> records;

    /** 当前页码，从 1 开始 */
    private long page;

    /** 每页条数 */
    private long size;

    public static <T> PageResult<T> of(long total, List<T> records, long page, long size) {
        PageResult<T> result = new PageResult<>();
        result.setTotal(total);
        result.setRecords(records);
        result.setPage(page);
        result.setSize(size);
        return result;
    }
}
