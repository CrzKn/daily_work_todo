import { buildQuery, createCrudApi, request } from './crud'

const base = '/periodicTask'

export const periodicApi = {
  ...createCrudApi(base),
  /** 分页查询周期规则，返回 { total, records, page, size } */
  page: (params) => request(`${base}/page${buildQuery(params)}`),
  generate: () => request(`${base}/generate`, { method: 'POST' }),
  generateFor: (id) => request(`${base}/${id}/generate`, { method: 'POST' }),
  setEnable: (id, enable) => request(`${base}/${id}/enable/${enable}`, { method: 'PUT' }),
  retry: (id) => request(`${base}/${id}/retry`, { method: 'POST' }),
}
