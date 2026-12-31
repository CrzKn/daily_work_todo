<script setup>
import EntityManager from '../components/EntityManager.vue'
import { createCrudApi, request } from '../api/crud'

const api = createCrudApi('/ptStatus')

// 系统预置状态被归档、恢复、周期生成等逻辑硬编码依赖，禁止删除与修改「视为已完成」
const PROTECTED_STATUS_IDS = ['status_todo', 'status_done', 'status_archived']

const fields = [
  { key: 'ptStatusName', label: '任务状态名称', type: 'text', required: true },
  {
    key: 'ptStatusOrder',
    label: '排序',
    type: 'number',
    required: true,
    tooltip: '数值越小越靠前，用于状态展示顺序。\n例：待办 1 < 进行中 2 < 已完成 3 < 已归档 4',
  },
  {
    key: 'isHistory',
    label: '视为已完成',
    type: 'switch',
    tooltip: '开启后，该状态等同于「已完成」：进入即记录完成时间、计入完成率、停止逾期提醒，并在完成日期次日自动转入「已归档」。\n系统预置的「已完成」「已归档」默认开启且不可修改。',
  },
]

async function impactOf(statusId) {
  const result = await request(`/ptStatus/${statusId}/impact`)
  return {
    count: Number(result?.taskCount || 0),
    migrateTargetName: result?.suggestedTargetName || '',
  }
}

// 排序值缺失按最前处理，与后端一致
function orderOf(status) {
  const value = Number(status?.ptStatusOrder)
  return Number.isFinite(value) ? value : Number.NEGATIVE_INFINITY
}

// 默认状态取排序最小者；排序相同时取到谁不确定，因此最小那一组里只要有「视为已完成」就算冲突
function firstHistoryInMinGroup(list) {
  if (!list.length) return null
  const minOrder = Math.min(...list.map(orderOf))
  return list.find((item) => orderOf(item) === minOrder && Number(item.isHistory) === 1) || null
}

async function checkDelete(row) {
  if (PROTECTED_STATUS_IDS.includes(row.ptStatusId)) {
    return {
      block: `「${row.ptStatusName}」是系统预置状态，删除会导致归档、恢复或周期任务生成失效，因此不允许删除。`,
    }
  }
  const others = (await api.list()).filter((item) => item.ptStatusId !== row.ptStatusId)
  const first = firstHistoryInMinGroup(others)
  if (first) {
    return {
      block: `删除「${row.ptStatusName}」后，「${first.ptStatusName}」会成为排序最小的状态（新建任务的默认状态），而它被标记为「视为已完成」，新建任务会一创建就被算作已完成并从看板消失。请先调整排序或关闭该状态的「视为已完成」。`,
    }
  }
  const { count, migrateTargetName } = await impactOf(row.ptStatusId)
  const impact = count
    ? `该状态下的 ${count} 个任务会先迁移到${migrateTargetName ? `「${migrateTargetName}」` : '默认状态'}，随状态一起删除的只有状态本身，任务不会被删除。`
    : '当前没有任务使用该状态。'
  return { confirm: `删除后「${row.ptStatusName}」会从看板移除，${impact}` }
}

async function checkSave(row, draft) {
  const before = Number(row.isHistory || 0)
  const after = Number(draft.isHistory || 0)
  if (before !== after && PROTECTED_STATUS_IDS.includes(row.ptStatusId)) {
    return {
      block: `「${row.ptStatusName}」是系统预置状态，修改「视为已完成」会改变新建任务的落位与归档行为，因此不允许修改。`,
    }
  }
  const draftOrder = Number(draft.ptStatusOrder)
  const orderChanged = Number.isFinite(draftOrder) && draftOrder !== orderOf(row)
  // 排序最小的是新建任务的默认状态，开启「视为已完成」后新任务一创建就会被当作已完成
  if (orderChanged || before !== after) {
    const all = await api.list()
    const effective = all.map((item) =>
      item.ptStatusId === row.ptStatusId
        ? { ...item, ptStatusOrder: Number.isFinite(draftOrder) ? draftOrder : item.ptStatusOrder, isHistory: after }
        : item
    )
    const first = firstHistoryInMinGroup(effective)
    if (first) {
      return {
        block: `调整后「${first.ptStatusName}」会成为排序最小的状态（新建任务的默认状态），而它被标记为「视为已完成」，新建任务会一创建就被算作已完成并从看板消失。请先把排序调到大于其他状态，或关闭该状态的「视为已完成」。`,
      }
    }
  }
  if (before === after) return null
  const { count } = await impactOf(row.ptStatusId)
  const impact = after
    ? `该状态已有的 ${count} 个任务不会补写完成时间，而是按最近更新时间推算完成日期，早于今天的会在下次打开看板时立即转入「已归档」；此后进入该状态的任务在完成次日自动归档。同时批量改状态与恢复操作将不再允许把任务改到该状态。`
    : `该状态已有的 ${count} 个任务保持原样，但此后离开该状态的任务会清空完成时间，逾期提醒也会重新扫描该状态下的任务；已转入「已归档」的任务不受影响。`
  return { confirm: `确定${after ? '开启' : '关闭'}「${row.ptStatusName}」的「视为已完成」吗？${impact}` }
}
</script>

<template>
  <EntityManager
    title="任务状态管理"
    id-key="ptStatusId"
    :fields="fields"
    :api="api"
    :show-create="false"
    :use-modal-for-validation="true"
    :check-delete="checkDelete"
    :check-save="checkSave"
  />
</template>
