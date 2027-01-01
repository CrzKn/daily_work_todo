package com.daily_work_todo.service;

import com.daily_work_todo.common.AppTime;
import com.daily_work_todo.dto.BackupFileInfo;
import com.daily_work_todo.dto.BackupOverview;
import com.daily_work_todo.dto.DataExportDtos.ExportData;
import com.daily_work_todo.dto.DataExportDtos.ImportData;
import com.daily_work_todo.dto.DataExportDtos.PeriodicTaskExport;
import com.daily_work_todo.dto.DataExportDtos.PriorityExport;
import com.daily_work_todo.dto.DataExportDtos.StatusExport;
import com.daily_work_todo.dto.DataExportDtos.TagExport;
import com.daily_work_todo.dto.DataExportDtos.TaskExport;
import com.daily_work_todo.entity.PeriodicTask;
import com.daily_work_todo.entity.PersonalTask;
import com.daily_work_todo.entity.Prioritys;
import com.daily_work_todo.entity.PtStatus;
import com.daily_work_todo.entity.Tags;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.awt.Desktop;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 数据备份服务：负责全量导出数据的构建、每日自动备份、备份文件的保留清理与列表读取。
 * <p>
 * 备份文件统一落在数据目录下的 backup 子目录（桌面版为
 * %APPDATA%/DailyWorkTodo/data/backup），三种文件共用同一份 JSON 结构，
 * 因此任何一个备份文件都能直接交给导入流程消费：
 * <ul>
 *   <li>auto-yyyy-MM-dd.json —— 每日自动备份，同一天重复执行直接覆盖，保留最近 N 份</li>
 *   <li>pre-import-yyyyMMdd-HHmmss.json —— 覆盖导入前的自动备份</li>
 *   <li>pre-restore-yyyyMMdd-HHmmss.json —— 从备份恢复前的自动备份</li>
 * </ul>
 * 写入采用「先写 .tmp 再原子改名」，避免异常退出留下半截 JSON 被误当成可用备份。
 */
@Slf4j
@Service
public class DataBackupService {

    private static final String EXPORT_VERSION = "1.0";

    /** 每日自动备份文件名前缀 */
    public static final String DAILY_PREFIX = "auto-";

    /** 每月留存备份文件名前缀 */
    public static final String MONTHLY_PREFIX = "monthly-";

    /** 覆盖导入前自动备份文件名前缀 */
    public static final String PRE_IMPORT_PREFIX = "pre-import-";

    /** 备份恢复前自动备份文件名前缀 */
    public static final String PRE_RESTORE_PREFIX = "pre-restore-";

    private static final DateTimeFormatter DAILY_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter MONTH_TAG = DateTimeFormatter.ofPattern("yyyy-MM");
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    /** 数据目录，与 H2 数据文件同源，备份写到其下的 backup 子目录 */
    @Value("${DWT_DATA_DIR:./data}")
    private String dataDir;

    /** 每日自动备份保留份数，小于等于 0 表示不清理 */
    @Value("${backup.retain-count:7}")
    private int retainCount;

    /** 导入/恢复前自动备份保留份数，小于等于 0 表示不清理 */
    @Value("${backup.retain-pre-import:10}")
    private int retainPreImport;

    /** 每月留存备份保留份数（每月一份，默认一年），小于等于 0 表示不做月度留存 */
    @Value("${backup.retain-monthly:12}")
    private int retainMonthly;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TagsService tagsService;

    @Autowired
    private PrioritysService prioritysService;

    @Autowired
    private PtStatusService ptStatusService;

    @Autowired
    private PersonalTaskService personalTaskService;

    @Autowired
    private PeriodicTaskService periodicTaskService;

    // ==================== 数据构建 ====================

    /**
     * 构建全量导出数据：导出接口、每日备份、导入前备份共用同一份口径。
     * <p>
     * 三类字典各只查一次：既用于拼装导出字典数组（仅未软删除），也用于任务/周期规则的
     * 引用名称映射（全量，含已软删除行，与原 getById 的行为保持一致），
     * 避免逐任务 getById 造成的 N+1 查询。
     */
    public ExportData buildExportData() {
        ExportData data = new ExportData();
        data.setVersion(EXPORT_VERSION);
        data.setExportTime(AppTime.now());

        List<Tags> allTags = tagsService.list();
        List<Prioritys> allPriorities = prioritysService.list();
        List<PtStatus> allStatuses = ptStatusService.list();

        Map<String, String> tagNames = new HashMap<>();
        for (Tags t : allTags) tagNames.put(t.getTagId(), t.getTagName());
        Map<String, String> priorityNames = new HashMap<>();
        for (Prioritys p : allPriorities) priorityNames.put(p.getPriorityId(), p.getPriorityName());
        Map<String, String> statusNames = new HashMap<>();
        for (PtStatus s : allStatuses) statusNames.put(s.getPtStatusId(), s.getPtStatusName());

        data.setTags(allTags.stream()
                .filter(t -> Integer.valueOf(0).equals(t.getDeleteStatus()))
                .map(t -> new TagExport(t.getTagName()))
                .collect(Collectors.toList()));

        data.setPriorities(allPriorities.stream()
                .filter(p -> Integer.valueOf(0).equals(p.getDeleteStatus()))
                .map(p -> new PriorityExport(p.getPriorityName(), p.getPriorityOrder()))
                .collect(Collectors.toList()));

        data.setStatuses(allStatuses.stream()
                .filter(s -> Integer.valueOf(0).equals(s.getDeleteStatus()))
                .map(s -> new StatusExport(s.getPtStatusName(), s.getPtStatusOrder(), s.getIsHistory()))
                .collect(Collectors.toList()));

        data.setTasks(personalTaskService.list()
                .stream()
                .map(t -> toTaskExport(t, tagNames, priorityNames, statusNames))
                .collect(Collectors.toList()));

        data.setPeriodicTasks(periodicTaskService.lambdaQuery()
                .eq(PeriodicTask::getDeleteStatus, 0)
                .list()
                .stream()
                .map(p -> toPeriodicTaskExport(p, tagNames, priorityNames))
                .collect(Collectors.toList()));

        return data;
    }

    private TaskExport toTaskExport(PersonalTask task,
            Map<String, String> tagIdToName,
            Map<String, String> priorityIdToName,
            Map<String, String> statusIdToName) {
        TaskExport te = new TaskExport();
        te.setTitle(task.getTitle());
        te.setContent(task.getContent());

        if (task.getTagId() != null && !task.getTagId().isEmpty()) {
            List<String> tagNames = new ArrayList<>();
            for (String tagId : task.getTagId().split(",")) {
                String trimmed = tagId.trim();
                if (trimmed.isEmpty()) continue;
                String tagName = tagIdToName.get(trimmed);
                if (tagName != null) tagNames.add(tagName);
            }
            te.setTagNames(tagNames);
        }

        if (task.getPriorityId() != null) {
            String priorityName = priorityIdToName.get(task.getPriorityId());
            if (priorityName != null) te.setPriorityName(priorityName);
        }
        if (task.getPtStatusId() != null) {
            String statusName = statusIdToName.get(task.getPtStatusId());
            if (statusName != null) te.setStatusName(statusName);
        }
        te.setDeadlineTime(task.getDeadlineTime());
        te.setCreatedTme(task.getCreatedTme());
        te.setUpdatedTime(task.getUpdatedTime());
        te.setArchivedTime(task.getArchivedTime());
        te.setSortOrder(task.getSortOrder());
        return te;
    }

    private PeriodicTaskExport toPeriodicTaskExport(PeriodicTask pt,
            Map<String, String> tagIdToName,
            Map<String, String> priorityIdToName) {
        PeriodicTaskExport pe = new PeriodicTaskExport();
        pe.setTitle(pt.getTitle());
        pe.setContent(pt.getContent());
        if (pt.getTagId() != null) {
            String tagName = tagIdToName.get(pt.getTagId());
            if (tagName != null) pe.setTagName(tagName);
        }
        if (pt.getPriorityId() != null) {
            String priorityName = priorityIdToName.get(pt.getPriorityId());
            if (priorityName != null) pe.setPriorityName(priorityName);
        }
        pe.setCycleType(pt.getCycleType());
        pe.setWeeklyDay(pt.getWeeklyDay());
        pe.setMonthlyDay(pt.getMonthlyDay());
        pe.setCronExpression(pt.getCronExpression());
        pe.setStartDate(pt.getStartDate());
        pe.setEnableStatus(pt.getEnableStatus());
        return pe;
    }

    // ==================== 备份写入 ====================

    /**
     * 立即执行一次每日备份，文件名按业务时区的当天日期，同一天重复执行直接覆盖。
     *
     * @return 备份文件的绝对路径
     */
    public synchronized String backupDailyNow() {
        String name = DAILY_PREFIX + AppTime.today().format(DAILY_DATE) + ".json";
        String path = writeBackupFile(name).toAbsolutePath().toString();
        writeMonthlyIfMissing();
        return path;
    }

    /**
     * 当天还没有每日备份时补一份（启动兜底，覆盖关机/休眠跨天的场景）。
     *
     * @return 本次是否真的写了文件
     */
    public synchronized boolean backupTodayIfMissing() {
        String name = DAILY_PREFIX + AppTime.today().format(DAILY_DATE) + ".json";
        if (Files.exists(backupDir().resolve(name))) {
            return false;
        }
        writeBackupFile(name);
        writeMonthlyIfMissing();
        return true;
    }

    /**
     * 写一份带指定前缀的即时备份（覆盖导入前、备份恢复前使用）。
     *
     * @param prefix 文件名前缀，取 {@link #PRE_IMPORT_PREFIX} 或 {@link #PRE_RESTORE_PREFIX}
     * @return 备份文件的绝对路径
     */
    public synchronized String writeBackupWithPrefix(String prefix) {
        String name = prefix + AppTime.now().format(STAMP) + ".json";
        return writeBackupFile(name).toAbsolutePath().toString();
    }

    /** 读一个备份文件为导入结构（不含 mode，由调用方指定）；文件不存在或文件名非法抛 IllegalArgumentException */
    public ImportData readBackup(String fileName) {
        Path file = resolveBackupFile(fileName);
        ImportData data;
        try {
            data = objectMapper.readValue(file.toFile(), ImportData.class);
        } catch (Exception e) {
            throw new IllegalArgumentException("备份文件解析失败：" + fileName + "（" + e.getMessage() + "）", e);
        }
        if (data == null) {
            throw new IllegalArgumentException("备份文件内容为空：" + fileName);
        }
        return data;
    }

    /** 备份总览：目录、保留策略与文件列表（按最后写入时间倒序） */
    public BackupOverview overview() {
        BackupOverview overview = new BackupOverview();
        overview.setDir(backupDir().toAbsolutePath().toString());
        overview.setRetainCount(retainCount);
        overview.setRetainPreImport(retainPreImport);
        overview.setRetainMonthly(retainMonthly);

        List<BackupFileInfo> files = new ArrayList<>();
        for (Path path : listJsonFiles()) {
            files.add(toBackupFileInfo(path));
        }
        files.sort(Comparator.comparing(BackupFileInfo::getLastModified,
                Comparator.nullsLast(Comparator.reverseOrder())));
        overview.setFiles(files);
        return overview;
    }

    /**
     * 在系统文件管理器中打开备份目录。
     * 优先用 {@link Desktop}，桌面环境不可用（headless / 无 AWT 桌面）时退回系统命令：
     * Windows 走 explorer.exe，macOS 走 open，其余走 xdg-open——应用只监听 127.0.0.1，
     * 打开的就是运行后端这台机器上的目录。
     */
    public void openBackupDir() {
        Path dir = backupDir().toAbsolutePath();
        if (!GraphicsEnvironment.isHeadless()) {
            try {
                if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                    Desktop.getDesktop().open(dir.toFile());
                    return;
                }
            } catch (Exception e) {
                log.warn("Desktop.open 打开备份目录失败，改用系统命令：{}", e.getMessage());
            }
        }
        String os = System.getProperty("os.name", "").toLowerCase();
        ProcessBuilder builder;
        if (os.contains("win")) {
            builder = new ProcessBuilder("explorer.exe", dir.toString());
        } else if (os.contains("mac")) {
            builder = new ProcessBuilder("open", dir.toString());
        } else {
            builder = new ProcessBuilder("xdg-open", dir.toString());
        }
        try {
            builder.start();
        } catch (IOException e) {
            throw new IllegalStateException("打开备份目录失败：" + e.getMessage(), e);
        }
    }

    // ==================== 内部实现 ====================

    /** 备份目录，不存在时自动创建 */
    public Path backupDir() {
        Path dir = Paths.get(dataDir, "backup");
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new IllegalStateException("备份目录创建失败：" + e.getMessage(), e);
        }
        return dir;
    }

    /** 先写临时文件再原子改名，最后按保留策略清理历史备份 */
    private Path writeBackupFile(String name) {
        Path dir = backupDir();
        Path target = dir.resolve(name);
        Path tmp = dir.resolve(name + ".tmp");
        try {
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(tmp.toFile(), buildExportData());
            try {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            log.info("数据备份已写入 {}", target.toAbsolutePath());
        } catch (Exception e) {
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignore) {
                // 临时文件清理失败不影响主流程
            }
            throw new IllegalStateException("数据备份写入失败：" + e.getMessage(), e);
        }
        prune();
        return target;
    }

    /** 按保留策略清理：每日备份与「导入/恢复前」备份分别计数 */
    private void prune() {
        pruneByPrefix(DAILY_PREFIX, retainCount);
        pruneByPrefix(MONTHLY_PREFIX, retainMonthly);
        pruneByPrefix(PRE_IMPORT_PREFIX, retainPreImport);
        pruneByPrefix(PRE_RESTORE_PREFIX, retainPreImport);
    }

    /**
     * 每月留存一份：本月还没有 monthly-yyyy-MM.json 时补写。
     * 每日备份只留 7 份（一周），月度留存把「误删找回窗口」扩到默认一年，代价是每月一次全量写盘。
     */
    private void writeMonthlyIfMissing() {
        if (retainMonthly <= 0) return;
        String name = MONTHLY_PREFIX + AppTime.today().format(MONTH_TAG) + ".json";
        if (Files.exists(backupDir().resolve(name))) return;
        try {
            writeBackupFile(name);
        } catch (RuntimeException e) {
            log.warn("月度留存备份写入失败（不影响每日备份）：{}", e.getMessage());
        }
    }

    /**
     * 只保留文件名（按日期/时间戳字典序即时间序）最新的 retain 份。
     * 在文件名上排序而不是读文件时间，避免拷贝/同步工具改动修改时间后误删最新备份。
     */
    private void pruneByPrefix(String prefix, int retain) {
        if (retain <= 0) return;
        List<Path> matched = listJsonFiles().stream()
                .filter(p -> p.getFileName().toString().startsWith(prefix))
                .sorted(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed())
                .collect(Collectors.toList());
        for (int i = retain; i < matched.size(); i++) {
            Path expired = matched.get(i);
            try {
                Files.deleteIfExists(expired);
                log.info("已清理过期备份 {}", expired.getFileName());
            } catch (IOException e) {
                log.warn("过期备份清理失败：{}", expired.getFileName(), e);
            }
        }
    }

    private List<Path> listJsonFiles() {
        Path dir = backupDir();
        try (Stream<Path> stream = Files.list(dir)) {
            return stream.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().endsWith(".json"))
                    .collect(Collectors.toList());
        } catch (IOException e) {
            log.warn("备份目录读取失败：{}", dir.toAbsolutePath(), e);
            return Collections.emptyList();
        }
    }

    private BackupFileInfo toBackupFileInfo(Path path) {
        String name = path.getFileName().toString();
        BackupFileInfo info = new BackupFileInfo();
        info.setFileName(name);
        info.setKind(kindOf(name));
        try {
            info.setLastModified(new Date(Files.getLastModifiedTime(path).toMillis()));
            info.setSizeBytes(Files.size(path));
        } catch (IOException e) {
            info.setSizeBytes(0L);
        }
        // 解析任务/规则条数失败不影响列表展示，只把数字置空
        try {
            ExportData data = objectMapper.readValue(path.toFile(), ExportData.class);
            info.setTaskCount(data.getTasks() == null ? 0 : data.getTasks().size());
            info.setPeriodicTaskCount(data.getPeriodicTasks() == null ? 0 : data.getPeriodicTasks().size());
        } catch (Exception e) {
            info.setTaskCount(null);
            info.setPeriodicTaskCount(null);
        }
        return info;
    }

    private static String kindOf(String fileName) {
        if (fileName.startsWith(DAILY_PREFIX)) return "daily";
        if (fileName.startsWith(MONTHLY_PREFIX)) return "monthly";
        if (fileName.startsWith(PRE_IMPORT_PREFIX)) return "pre-import";
        if (fileName.startsWith(PRE_RESTORE_PREFIX)) return "pre-restore";
        return "other";
    }

    /** 校验恢复目标：只允许备份目录下的 .json 文件，禁止路径穿越 */
    private Path resolveBackupFile(String fileName) {
        if (fileName == null || fileName.trim().isEmpty()) {
            throw new IllegalArgumentException("未指定要恢复的备份文件");
        }
        String name = fileName.trim();
        if (name.contains("/") || name.contains("\\") || name.contains("..") || !name.endsWith(".json")) {
            throw new IllegalArgumentException("非法的备份文件名：" + name);
        }
        Path dir = backupDir().toAbsolutePath().normalize();
        Path file = dir.resolve(name).normalize();
        if (!dir.equals(file.getParent())) {
            throw new IllegalArgumentException("非法的备份文件名：" + name);
        }
        if (!Files.isRegularFile(file)) {
            throw new IllegalArgumentException("备份文件不存在：" + name);
        }
        return file;
    }
}
