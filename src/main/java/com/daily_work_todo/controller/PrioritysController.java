package com.daily_work_todo.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.daily_work_todo.entity.Prioritys;
import com.daily_work_todo.service.PrioritysService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * 优先级表(Prioritys)表控制层
 *
 * @author makejava
 * @since 2026-11-07 22:44:41
 */
@RestController
@RequestMapping("/prioritys")
public class PrioritysController {

    @Autowired
    private PrioritysService prioritysService;

    /** 名称去首尾空白：与导入按名称匹配字典的口径一致 */
    private static String trimName(String name) {
        return name == null ? "" : name.trim();
    }

    /**
     * 新增优先级。
     * 名称与字典表唯一约束一致（含已软删除行），因此先按名称回查：
     * 命中未删除行视为重名直接拒绝；命中已软删除行则恢复该行（ID 不变，历史任务的优先级引用自动重新生效），
     * 避免删除优先级后同名优先级永久不可重建。
     */
    @PostMapping
    public boolean save(@RequestBody Prioritys prioritys) {
        String name = trimName(prioritys.getPriorityName());
        if (name.isEmpty()) {
            throw new IllegalArgumentException("优先级名称不能为空");
        }
        Prioritys existing = prioritysService.lambdaQuery().eq(Prioritys::getPriorityName, name).one();
        prioritys.setPriorityName(name);
        // 新增时删除状态默认为 0（未删除）
        prioritys.setDeleteStatus(0);
        if (existing == null) {
            return prioritysService.save(prioritys);
        }
        if (!Integer.valueOf(1).equals(existing.getDeleteStatus())) {
            throw new IllegalArgumentException("优先级名称「" + name + "」已存在");
        }
        prioritys.setPriorityId(existing.getPriorityId());
        if (!prioritysService.updateById(prioritys)) {
            throw new IllegalStateException("恢复优先级失败：优先级可能已被并发修改，请刷新后重试");
        }
        return true;
    }

    /**
     * 根据主键删除优先级（软删除：将 deleteStatus 置为 1）
     */
    @DeleteMapping("/{id}")
    public boolean removeById(@PathVariable("id") String id) {
        if (prioritysService.getById(id) == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "优先级不存在或已被删除");
        }
        Prioritys prioritys = new Prioritys();
        prioritys.setPriorityId(id);
        prioritys.setDeleteStatus(1);
        if (!prioritysService.updateById(prioritys)) {
            throw new IllegalStateException("删除优先级失败：优先级可能已被并发修改，请刷新后重试");
        }
        return true;
    }

    /**
     * 根据主键更新优先级。
     * 改名同样受唯一约束（含已软删除行）限制，先给出可读提示，避免只拿到数据库约束的通用报错。
     */
    @PutMapping
    public boolean updateById(@RequestBody Prioritys prioritys) {
        if (prioritys.getPriorityId() == null) {
            throw new IllegalArgumentException("缺少优先级 ID");
        }
        if (prioritysService.getById(prioritys.getPriorityId()) == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "优先级不存在或已被删除");
        }
        if (prioritys.getPriorityName() != null) {
            String name = trimName(prioritys.getPriorityName());
            if (name.isEmpty()) {
                throw new IllegalArgumentException("优先级名称不能为空");
            }
            prioritys.setPriorityName(name);
            Prioritys sameName = prioritysService.lambdaQuery().eq(Prioritys::getPriorityName, name).one();
            if (sameName != null && !sameName.getPriorityId().equals(prioritys.getPriorityId())) {
                throw new IllegalArgumentException(Integer.valueOf(1).equals(sameName.getDeleteStatus())
                        ? "优先级名称「" + name + "」已被已删除的同名优先级占用，请更换名称"
                        : "优先级名称「" + name + "」已存在");
            }
        }
        if (!prioritysService.updateById(prioritys)) {
            throw new IllegalStateException("更新优先级失败：优先级可能已被并发修改，请刷新后重试");
        }
        return true;
    }

    /**
     * 根据主键查询优先级
     */
    @GetMapping("/{id}")
    public Prioritys getById(@PathVariable("id") String id) {
        Prioritys prioritys = prioritysService.getById(id);
        if (prioritys == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "优先级不存在或已被删除");
        }
        return prioritys;
    }

    /**
     * 查询全部优先级（仅查询 deleteStatus 为 0 的数据）
     */
    @GetMapping("/list")
    public List<Prioritys> list() {
        return prioritysService.lambdaQuery()
                .eq(Prioritys::getDeleteStatus, 0)
                .orderByAsc(Prioritys::getPriorityOrder)
                .list();
    }
}
