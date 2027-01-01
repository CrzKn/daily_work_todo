package com.daily_work_todo.dto;

import java.util.Date;
import java.util.List;

/**
 * 备份目录中的一个备份文件，供「数据导入导出」页的自动备份列表展示。
 */
public class BackupFileInfo {

    /** 文件名，恢复时作为唯一标识 */
    private String fileName;

    /** 备份类型：daily（每日自动）/ pre-import（覆盖导入前）/ pre-restore（恢复前）/ other */
    private String kind;

    /** 文件最后写入时间 */
    private Date lastModified;

    /** 文件大小（字节） */
    private long sizeBytes;

    /** 文件内任务条数，解析失败时为 null */
    private Integer taskCount;

    /** 文件内周期规则条数，解析失败时为 null */
    private Integer periodicTaskCount;

    public String getFileName() { return fileName; }
    public void setFileName(String v) { this.fileName = v; }
    public String getKind() { return kind; }
    public void setKind(String v) { this.kind = v; }
    public Date getLastModified() { return lastModified; }
    public void setLastModified(Date v) { this.lastModified = v; }
    public long getSizeBytes() { return sizeBytes; }
    public void setSizeBytes(long v) { this.sizeBytes = v; }
    public Integer getTaskCount() { return taskCount; }
    public void setTaskCount(Integer v) { this.taskCount = v; }
    public Integer getPeriodicTaskCount() { return periodicTaskCount; }
    public void setPeriodicTaskCount(Integer v) { this.periodicTaskCount = v; }
}
