import { buildQuery, request } from './crud'

const base = '/personalTask'

export const historyApi = {
  /** 分页查询已归档任务，返回 { total, records, page, size } */
  list: (params) => request(`${base}/history${buildQuery(params)}`),
  /** 恢复已归档任务到指定状态，支持批量（ptIds 可传多个） */
  restore: (ptIds, ptStatusId) =>
    request(`${base}/restore`, { method: 'PUT', body: JSON.stringify({ ptIds, ptStatusId }) }),
}
