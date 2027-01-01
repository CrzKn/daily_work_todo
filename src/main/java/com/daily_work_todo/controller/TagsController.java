package com.daily_work_todo.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.daily_work_todo.dto.PageResult;
import com.daily_work_todo.entity.Tags;
import com.daily_work_todo.service.TagsService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * 标签表(Tags)表控制层
 *
 * @author makejava
 * @since 2026-11-07 22:42:23
 */
@RestController
@RequestMapping("/tags")
public class TagsController {

    /** 页码上限：避免超大 OFFSET 拖慢查询，同时防止 (page-1)*size 乘法溢出 */
    private static final long MAX_PAGE = 100_000L;

    @Autowired
    private TagsService tagsService;

    /** 名称去首尾空白：与导入按名称匹配字典的口径一致，避免「工作 」与「工作」被当成两个标签 */
    private static String trimName(String name) {
        return name == null ? "" : name.trim();
    }

    /**
     * 新增标签。
     * 名称与字典表唯一约束一致（含已软删除行），因此先按名称回查：
     * 命中未删除行视为重名直接拒绝；命中已软删除行则恢复该行（ID 不变，历史任务的标签引用自动重新生效），
     * 避免删除标签后同名标签永久不可重建。
     */
    @PostMapping
    public boolean save(@RequestBody Tags tags) {
        String name = trimName(tags.getTagName());
        if (name.isEmpty()) {
            throw new IllegalArgumentException("标签名称不能为空");
        }
        Tags existing = tagsService.lambdaQuery().eq(Tags::getTagName, name).one();
        tags.setTagName(name);
        // 新增时删除状态默认为 0（未删除）
        tags.setDeleteStatus(0);
        if (existing == null) {
            return tagsService.save(tags);
        }
        if (!Integer.valueOf(1).equals(existing.getDeleteStatus())) {
            throw new IllegalArgumentException("标签名称「" + name + "」已存在");
        }
        tags.setTagId(existing.getTagId());
        if (!tagsService.updateById(tags)) {
            throw new IllegalStateException("恢复标签失败：标签可能已被并发修改，请刷新后重试");
        }
        return true;
    }

    /**
     * 根据主键删除标签（软删除：将 deleteStatus 置为 1）
     */
    @DeleteMapping("/{id}")
    public boolean removeById(@PathVariable("id") String id) {
        if (tagsService.getById(id) == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "标签不存在或已被删除");
        }
        Tags tags = new Tags();
        tags.setTagId(id);
        tags.setDeleteStatus(1);
        if (!tagsService.updateById(tags)) {
            throw new IllegalStateException("删除标签失败：标签可能已被并发修改，请刷新后重试");
        }
        return true;
    }

    /**
     * 根据主键更新标签。
     * 改名同样受唯一约束（含已软删除行）限制，先给出可读提示，避免只拿到数据库约束的通用报错。
     */
    @PutMapping
    public boolean updateById(@RequestBody Tags tags) {
        if (tags.getTagId() == null) {
            throw new IllegalArgumentException("缺少标签 ID");
        }
        if (tagsService.getById(tags.getTagId()) == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "标签不存在或已被删除");
        }
        if (tags.getTagName() != null) {
            String name = trimName(tags.getTagName());
            if (name.isEmpty()) {
                throw new IllegalArgumentException("标签名称不能为空");
            }
            tags.setTagName(name);
            Tags sameName = tagsService.lambdaQuery().eq(Tags::getTagName, name).one();
            if (sameName != null && !sameName.getTagId().equals(tags.getTagId())) {
                throw new IllegalArgumentException(Integer.valueOf(1).equals(sameName.getDeleteStatus())
                        ? "标签名称「" + name + "」已被已删除的同名标签占用，请更换名称"
                        : "标签名称「" + name + "」已存在");
            }
        }
        if (!tagsService.updateById(tags)) {
            throw new IllegalStateException("更新标签失败：标签可能已被并发修改，请刷新后重试");
        }
        return true;
    }

    /**
     * 根据主键查询标签
     */
    @GetMapping("/{id}")
    public Tags getById(@PathVariable("id") String id) {
        Tags tags = tagsService.getById(id);
        if (tags == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "标签不存在或已被删除");
        }
        return tags;
    }

    /**
     * 查询全部标签（仅查询 deleteStatus 为 0 的数据）
     */
    @GetMapping("/list")
    public List<Tags> list() {
        return tagsService.lambdaQuery()
                .eq(Tags::getDeleteStatus, 0)
                .list();
    }

    /**
     * 分页查询标签（仅查询 deleteStatus 为 0 的数据）。
     * 未配置 MyBatis-Plus 分页插件，这里用 count + LIMIT/OFFSET 实现，并按主键升序保证翻页稳定。
     */
    @GetMapping("/page")
    public PageResult<Tags> page(@RequestParam(defaultValue = "1") long page,
                                 @RequestParam(defaultValue = "10") long size) {
        long normalizedPage = Math.min(Math.max(1, page), MAX_PAGE);
        long normalizedSize = Math.min(100, Math.max(1, size));
        long total = tagsService.lambdaQuery()
                .eq(Tags::getDeleteStatus, 0)
                .count();
        List<Tags> records = total == 0
                ? List.of()
                : tagsService.lambdaQuery()
                        .eq(Tags::getDeleteStatus, 0)
                        .orderByAsc(Tags::getTagId)
                        .last("LIMIT " + normalizedSize + " OFFSET " + (normalizedPage - 1) * normalizedSize)
                        .list();
        return PageResult.of(total, records, normalizedPage, normalizedSize);
    }
}
