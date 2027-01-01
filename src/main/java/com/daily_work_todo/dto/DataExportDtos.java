package com.daily_work_todo.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * 数据导出/导入的 JSON 结构。
 * <p>
 * 导出与导入共用同一套结构（导入在此基础上多一个 mode 字段），
 * 由 {@code DataBackupService} 构建、{@code DataExportImportController} 收发。
 * 任务与周期规则里存字典**名称**而非 ID，便于跨设备迁移时按名称查找/创建字典。
 */
public final class DataExportDtos {

    private DataExportDtos() {
    }

    /** 导出/导入顶层结构 */
    public static class ExportData {
        private String version;
        private LocalDateTime exportTime;
        private List<TagExport> tags;
        private List<PriorityExport> priorities;
        private List<StatusExport> statuses;
        private List<TaskExport> tasks;
        private List<PeriodicTaskExport> periodicTasks;

        public String getVersion() { return version; }
        public void setVersion(String v) { this.version = v; }
        public LocalDateTime getExportTime() { return exportTime; }
        public void setExportTime(LocalDateTime v) { this.exportTime = v; }
        public List<TagExport> getTags() { return tags; }
        public void setTags(List<TagExport> v) { this.tags = v; }
        public List<PriorityExport> getPriorities() { return priorities; }
        public void setPriorities(List<PriorityExport> v) { this.priorities = v; }
        public List<StatusExport> getStatuses() { return statuses; }
        public void setStatuses(List<StatusExport> v) { this.statuses = v; }
        public List<TaskExport> getTasks() { return tasks; }
        public void setTasks(List<TaskExport> v) { this.tasks = v; }
        public List<PeriodicTaskExport> getPeriodicTasks() { return periodicTasks; }
        public void setPeriodicTasks(List<PeriodicTaskExport> v) { this.periodicTasks = v; }
    }

    /** 导入顶层结构，复用 ExportData 字段，额外支持 mode（append/overwrite） */
    public static class ImportData extends ExportData {
        private String mode;
        public String getMode() { return mode; }
        public void setMode(String v) { this.mode = v; }
    }

    public static class TagExport {
        private String tagName;
        public TagExport() {}
        public TagExport(String tagName) { this.tagName = tagName; }
        public String getTagName() { return tagName; }
        public void setTagName(String v) { this.tagName = v; }
    }

    public static class PriorityExport {
        private String priorityName;
        private Integer priorityOrder;
        public PriorityExport() {}
        public PriorityExport(String priorityName, Integer priorityOrder) {
            this.priorityName = priorityName;
            this.priorityOrder = priorityOrder;
        }
        public String getPriorityName() { return priorityName; }
        public void setPriorityName(String v) { this.priorityName = v; }
        public Integer getPriorityOrder() { return priorityOrder; }
        public void setPriorityOrder(Integer v) { this.priorityOrder = v; }
    }

    public static class StatusExport {
        private String ptStatusName;
        private Integer ptStatusOrder;
        private Integer isHistory;
        public StatusExport() {}
        public StatusExport(String n, Integer o, Integer h) {
            this.ptStatusName = n; this.ptStatusOrder = o; this.isHistory = h;
        }
        public String getPtStatusName() { return ptStatusName; }
        public void setPtStatusName(String v) { this.ptStatusName = v; }
        public Integer getPtStatusOrder() { return ptStatusOrder; }
        public void setPtStatusOrder(Integer v) { this.ptStatusOrder = v; }
        public Integer getIsHistory() { return isHistory; }
        public void setIsHistory(Integer v) { this.isHistory = v; }
    }

    public static class TaskExport {
        private String title;
        private String content;
        private List<String> tagNames;
        private String priorityName;
        private String statusName;
        private Date deadlineTime;
        private Date createdTme;
        private Date updatedTime;
        private Date archivedTime;
        private Integer sortOrder;

        public String getTitle() { return title; }
        public void setTitle(String v) { this.title = v; }
        public String getContent() { return content; }
        public void setContent(String v) { this.content = v; }
        public List<String> getTagNames() { return tagNames; }
        public void setTagNames(List<String> v) { this.tagNames = v; }
        public String getPriorityName() { return priorityName; }
        public void setPriorityName(String v) { this.priorityName = v; }
        public String getStatusName() { return statusName; }
        public void setStatusName(String v) { this.statusName = v; }
        public Date getDeadlineTime() { return deadlineTime; }
        public void setDeadlineTime(Date v) { this.deadlineTime = v; }
        public Date getCreatedTme() { return createdTme; }
        public void setCreatedTme(Date v) { this.createdTme = v; }
        public Date getUpdatedTime() { return updatedTime; }
        public void setUpdatedTime(Date v) { this.updatedTime = v; }
        public Date getArchivedTime() { return archivedTime; }
        public void setArchivedTime(Date v) { this.archivedTime = v; }
        public Integer getSortOrder() { return sortOrder; }
        public void setSortOrder(Integer v) { this.sortOrder = v; }
    }

    public static class PeriodicTaskExport {
        private String title;
        private String content;
        private String tagName;
        private String priorityName;
        private String cycleType;
        private Integer weeklyDay;
        private Integer monthlyDay;
        private String cronExpression;
        private LocalDate startDate;
        private Integer enableStatus;

        public String getTitle() { return title; }
        public void setTitle(String v) { this.title = v; }
        public String getContent() { return content; }
        public void setContent(String v) { this.content = v; }
        public String getTagName() { return tagName; }
        public void setTagName(String v) { this.tagName = v; }
        public String getPriorityName() { return priorityName; }
        public void setPriorityName(String v) { this.priorityName = v; }
        public String getCycleType() { return cycleType; }
        public void setCycleType(String v) { this.cycleType = v; }
        public Integer getWeeklyDay() { return weeklyDay; }
        public void setWeeklyDay(Integer v) { this.weeklyDay = v; }
        public Integer getMonthlyDay() { return monthlyDay; }
        public void setMonthlyDay(Integer v) { this.monthlyDay = v; }
        public String getCronExpression() { return cronExpression; }
        public void setCronExpression(String v) { this.cronExpression = v; }
        public LocalDate getStartDate() { return startDate; }
        public void setStartDate(LocalDate v) { this.startDate = v; }
        public Integer getEnableStatus() { return enableStatus; }
        public void setEnableStatus(Integer v) { this.enableStatus = v; }
    }

    public static class ImportResult {
        private int tagsCreated;
        private int tagsReused;
        private int prioritiesCreated;
        private int prioritiesReused;
        private int statusesCreated;
        private int statusesReused;
        private int tasksSuccess;
        private int tasksFail;
        private int tasksSkipped;
        private int periodicTasksSuccess;
        private int periodicTasksFail;
        private int periodicTasksSkipped;
        private List<String> errors = new ArrayList<>();
        private List<String> warnings = new ArrayList<>();

        public int getTagsCreated() { return tagsCreated; }
        public void setTagsCreated(int v) { this.tagsCreated = v; }
        public int getTagsReused() { return tagsReused; }
        public void setTagsReused(int v) { this.tagsReused = v; }
        public int getPrioritiesCreated() { return prioritiesCreated; }
        public void setPrioritiesCreated(int v) { this.prioritiesCreated = v; }
        public int getPrioritiesReused() { return prioritiesReused; }
        public void setPrioritiesReused(int v) { this.prioritiesReused = v; }
        public int getStatusesCreated() { return statusesCreated; }
        public void setStatusesCreated(int v) { this.statusesCreated = v; }
        public int getStatusesReused() { return statusesReused; }
        public void setStatusesReused(int v) { this.statusesReused = v; }
        public int getTasksSuccess() { return tasksSuccess; }
        public void setTasksSuccess(int v) { this.tasksSuccess = v; }
        public int getTasksFail() { return tasksFail; }
        public void setTasksFail(int v) { this.tasksFail = v; }
        public int getTasksSkipped() { return tasksSkipped; }
        public void setTasksSkipped(int v) { this.tasksSkipped = v; }
        public int getPeriodicTasksSuccess() { return periodicTasksSuccess; }
        public void setPeriodicTasksSuccess(int v) { this.periodicTasksSuccess = v; }
        public int getPeriodicTasksFail() { return periodicTasksFail; }
        public void setPeriodicTasksFail(int v) { this.periodicTasksFail = v; }
        public int getPeriodicTasksSkipped() { return periodicTasksSkipped; }
        public void setPeriodicTasksSkipped(int v) { this.periodicTasksSkipped = v; }
        public List<String> getErrors() { return errors; }
        public void setErrors(List<String> v) { this.errors = v; }
        public void addError(String msg) { this.errors.add(msg); }
        public List<String> getWarnings() { return warnings; }
        public void setWarnings(List<String> v) { this.warnings = v; }
        public void addWarning(String msg) { this.warnings.add(msg); }
    }
}
