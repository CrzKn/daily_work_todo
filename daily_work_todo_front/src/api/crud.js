const BASE_URL = '/api'

export async function request(url, options = {}) {
  const res = await fetch(BASE_URL + url, {
    headers: { 'Content-Type': 'application/json' },
    ...options,
  })
  if (!res.ok) {
    throw new Error(`请求失败(${res.status})`)
  }
  return res.json()
}

/**
 * 将查询参数拼为 query string，忽略空值
 * @param {Object} params 查询参数
 */
export function buildQuery(params = {}) {
  const search = new URLSearchParams()
  Object.entries(params).forEach(([key, value]) => {
    if (value === undefined || value === null || value === '') return
    search.append(key, value)
  })
  const query = search.toString()
  return query ? `?${query}` : ''
}

/**
 * 根据后端基础路径创建一套增删改查接口
 * @param {string} base 例如 '/tags'
 */
export function createCrudApi(base) {
  return {
    list: () => request(`${base}/list`),
    page: (params) => request(`${base}/page${buildQuery(params)}`),
    save: (data) => request(base, { method: 'POST', body: JSON.stringify(data) }),
    update: (data) => request(base, { method: 'PUT', body: JSON.stringify(data) }),
    getById: (id) => request(`${base}/${id}`),
    remove: (id) => request(`${base}/${id}`, { method: 'DELETE' }),
  }
}
