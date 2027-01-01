package com.daily_work_todo.dto;

import java.util.List;

/**
 * 备份总览：备份目录、保留策略与文件列表。
 */
public class BackupOverview {

    /** 备份目录的绝对路径，供页面展示，便于用户在文件管理器中定位 */
    private String dir;

    /** 每日自动备份保留份数 */
    private int retainCount;

    /** 导入/恢复前自动备份保留份数 */
    private int retainPreImport;

    /** 每月留存备份保留份数 */
    private int retainMonthly;

    /** 备份文件列表，按最后写入时间倒序 */
    private List<BackupFileInfo> files;

    public String getDir() { return dir; }
    public void setDir(String v) { this.dir = v; }
    public int getRetainCount() { return retainCount; }
    public void setRetainCount(int v) { this.retainCount = v; }
    public int getRetainPreImport() { return retainPreImport; }
    public void setRetainPreImport(int v) { this.retainPreImport = v; }
    public int getRetainMonthly() { return retainMonthly; }
    public void setRetainMonthly(int v) { this.retainMonthly = v; }
    public List<BackupFileInfo> getFiles() { return files; }
    public void setFiles(List<BackupFileInfo> v) { this.files = v; }
}
