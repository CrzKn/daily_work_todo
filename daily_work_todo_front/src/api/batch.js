import { request } from './crud'

const base = '/personalTask'

export const batchApi = {
  /** 批量删除任务（物理删除，不可恢复） */
  delete: (ptIds) =>
    request(`${base}/batch`, { method: 'DELETE', body: JSON.stringify(ptIds) }),

  /** 批量修改状态 */
  updateStatus: (ptIds, ptStatusId) =>
    request(`${base}/batch/status`, { method: 'PUT', body: JSON.stringify({ ptIds, ptStatusId }) }),

  /** 批量修改优先级 */
  updatePriority: (ptIds, priorityId) =>
    request(`${base}/batch/priority`, { method: 'PUT', body: JSON.stringify({ ptIds, priorityId }) }),

  /** 批量修改标签（replace/append/remove） */
  updateTag: (ptIds, tagId, tagMode = 'replace') =>
    request(`${base}/batch/tag`, { method: 'PUT', body: JSON.stringify({ ptIds, tagId, tagMode }) }),

  /** 批量清空标签 */
  clearTag: (ptIds) =>
    request(`${base}/batch/tag/clear`, { method: 'PUT', body: JSON.stringify({ ptIds }) }),
}
