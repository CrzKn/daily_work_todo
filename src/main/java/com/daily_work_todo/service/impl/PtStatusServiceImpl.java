package com.daily_work_todo.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.daily_work_todo.entity.PtStatus;
import com.daily_work_todo.mapper.PtStatusMapper;
import com.daily_work_todo.service.PtStatusService;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 任务状态表(PtStatus)表服务实现类
 *
 * @author makejava
 * @since 2026-11-07 22:45:31
 */
@Service
public class PtStatusServiceImpl extends ServiceImpl<PtStatusMapper, PtStatus> implements PtStatusService {

    @Override
    public void validateDefaultStatusNotHistory(PtStatus pending, String removingId) {
        List<PtStatus> effective = new ArrayList<>();
        for (PtStatus status : lambdaQuery().eq(PtStatus::getDeleteStatus, 0).list()) {
            if (removingId != null && removingId.equals(status.getPtStatusId())) {
                continue;
            }
            effective.add(status);
        }
        if (pending != null) {
            boolean merged = false;
            for (int i = 0; i < effective.size(); i++) {
                if (pending.getPtStatusId() != null
                        && pending.getPtStatusId().equals(effective.get(i).getPtStatusId())) {
                    effective.set(i, merge(effective.get(i), pending));
                    merged = true;
                    break;
                }
            }
            if (!merged) {
                effective.add(merge(null, pending));
            }
        }

        PtStatus first = null;
        for (PtStatus status : effective) {
            if (first == null || orderOf(status) < orderOf(first)) {
                first = status;
            }
        }
        if (first == null) {
            return;
        }
        // 默认状态查询是 ORDER BY order LIMIT 1，排序值相同的状态谁被取到不确定，
        // 因此排序最小的那一组里只要有一个「视为已完成」，整组都不能作为默认状态
        int minOrder = orderOf(first);
        PtStatus offending = null;
        for (PtStatus status : effective) {
            if (orderOf(status) == minOrder && Integer.valueOf(1).equals(status.getIsHistory())) {
                offending = status;
                break;
            }
        }
        if (offending != null) {
            throw new IllegalArgumentException("操作后「" + offending.getPtStatusName()
                    + "」将成为排序最小的状态（新建任务的默认状态），而它被标记为「视为已完成」，"
                    + "会导致新建任务一创建就被视为已完成并从看板消失。请先调整排序或关闭该状态的「视为已完成」");
        }
    }

    /**
     * 排序值缺失时按数据库 NULL 排最前处理，同样视为默认状态
     */
    private int orderOf(PtStatus status) {
        return status.getPtStatusOrder() == null ? Integer.MIN_VALUE : status.getPtStatusOrder();
    }

    /**
     * 按「请求未携带的字段保持原值」合并出本次变更后的状态视图
     */
    private PtStatus merge(PtStatus origin, PtStatus pending) {
        PtStatus merged = new PtStatus();
        merged.setPtStatusId(pick(pending.getPtStatusId(), origin == null ? null : origin.getPtStatusId()));
        merged.setPtStatusName(pick(pending.getPtStatusName(), origin == null ? null : origin.getPtStatusName()));
        merged.setPtStatusOrder(pick(pending.getPtStatusOrder(), origin == null ? null : origin.getPtStatusOrder()));
        merged.setIsHistory(pick(pending.getIsHistory(), origin == null ? null : origin.getIsHistory()));
        merged.setDeleteStatus(0);
        return merged;
    }

    private <T> T pick(T pendingValue, T originValue) {
        return pendingValue != null ? pendingValue : originValue;
    }
}
