import { buildQuery, request } from './crud'

const base = '/notification'

export const notificationApi = {
  /** 查询通知列表，按创建时间降序；unreadOnly 为 true 时只返回未读 */
  list: (params) => request(`${base}/list${buildQuery(params)}`),
  /** 未读通知数量 */
  unreadCount: () => request(`${base}/unreadCount`),
  /** 标记单条已读 */
  markRead: (id) => request(`${base}/${id}/read`, { method: 'PUT' }),
  /** 全部标记已读 */
  markAllRead: () => request(`${base}/readAll`, { method: 'PUT' }),
}
