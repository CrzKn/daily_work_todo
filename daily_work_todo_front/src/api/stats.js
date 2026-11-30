import { buildQuery, request } from './crud'

const base = '/stats'

export const statsApi = {
  /** 统计总览：KPI、状态分布、每日趋势、标签分布、周期规则成功率 */
  overview: (params) => request(`${base}/overview${buildQuery(params)}`),
}
