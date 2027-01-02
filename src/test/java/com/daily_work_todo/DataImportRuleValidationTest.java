package com.daily_work_todo;

import com.daily_work_todo.controller.DataExportImportController;
import com.daily_work_todo.dto.DataExportDtos.ImportData;
import com.daily_work_todo.dto.DataExportDtos.ImportResult;
import com.daily_work_todo.dto.DataExportDtos.PeriodicTaskExport;
import com.daily_work_todo.entity.PeriodicTask;
import com.daily_work_todo.entity.PersonalTask;
import com.daily_work_todo.entity.PtStatus;
import com.daily_work_todo.service.PeriodicTaskService;
import com.daily_work_todo.service.PersonalTaskService;
import com.daily_work_todo.service.PtStatusService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 数据导入的周期规则校验失败场景：
 * 非法周期类型 / 越界每周执行日 / 非法 cron 不能被静默写入库（入库后 nextFireDate 恒为 null、永不生成且无提示）。
 * <p>
 * append 模式逐条跳过并写入 errors；overwrite 模式整单回滚、旧数据原样保留。
 * 用独立的内存库与独立的备份目录，避免污染开发用的文件库。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:dwt_import_rule_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "DWT_DATA_DIR=target/test-data",
        "backup.enabled=false"
})
class DataImportRuleValidationTest {

    @Autowired
    private DataExportImportController controller;

    @Autowired
    private PeriodicTaskService periodicTaskService;

    @Autowired
    private PersonalTaskService personalTaskService;

    @Autowired
    private PtStatusService ptStatusService;

    @Test
    void appendModeSkipsInvalidPeriodicRulesAndReportsReasons() {
        ImportData data = new ImportData();
        data.setMode("append");
        data.setPeriodicTasks(List.of(
                rule("非法周期类型", "YEARLY", null, null),
                rule("非法cron", "CRON", null, "not-a-cron"),
                rule("越界每周执行日", "WEEKLY", 9, null)));

        ImportResult result = controller.importData(data);

        assertEquals(0, result.getPeriodicTasksSuccess());
        assertEquals(3, result.getPeriodicTasksFail());
        assertEquals(0, result.getPeriodicTasksSkipped());
        String errors = String.join("\n", result.getErrors());
        assertTrue(errors.contains("周期类型不合法"), errors);
        assertTrue(errors.contains("cron 表达式无效"), errors);
        assertTrue(errors.contains("每周执行日必须在 1-7 之间"), errors);
        for (String title : List.of("非法周期类型", "非法cron", "越界每周执行日")) {
            long stored = periodicTaskService.lambdaQuery().eq(PeriodicTask::getTitle, title).count();
            assertEquals(0L, stored, "非法规则不应入库：" + title);
        }
    }

    @Test
    void overwriteModeRejectsInvalidPeriodicRuleAndKeepsExistingData() {
        PersonalTask existing = new PersonalTask();
        existing.setTitle("覆盖导入前的存量任务");
        existing.setContent("");
        existing.setPtStatusId(defaultStatusId());
        existing.setCreatedTme(new Date());
        assertTrue(personalTaskService.save(existing), "存量任务写入失败");

        ImportData data = new ImportData();
        data.setMode("overwrite");
        data.setPeriodicTasks(List.of(rule("非法周期类型", "YEARLY", null, null)));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> controller.importData(data));
        assertTrue(ex.getMessage().contains("周期类型不合法"), ex.getMessage());
        assertTrue(ex.getMessage().contains("导入未执行"), ex.getMessage());
        assertNotNull(personalTaskService.getById(existing.getPtId()),
                "覆盖导入校验失败后旧任务应原样保留，不能被清空");

        personalTaskService.removeById(existing.getPtId());
    }

    private static PeriodicTaskExport rule(String title, String cycleType, Integer weeklyDay, String cronExpression) {
        PeriodicTaskExport rule = new PeriodicTaskExport();
        rule.setTitle(title);
        rule.setContent("");
        rule.setCycleType(cycleType);
        rule.setWeeklyDay(weeklyDay);
        rule.setCronExpression(cronExpression);
        return rule;
    }

    /** 默认状态取排序最小的未删除状态，与新建任务的落点一致 */
    private String defaultStatusId() {
        List<PtStatus> statuses = ptStatusService.lambdaQuery()
                .eq(PtStatus::getDeleteStatus, 0)
                .orderByAsc(PtStatus::getPtStatusOrder)
                .list();
        assertFalse(statuses.isEmpty(), "字典表应已初始化种子状态");
        return statuses.get(0).getPtStatusId();
    }
}
