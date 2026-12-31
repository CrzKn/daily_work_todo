/**
 * 全局业务时区工具：与后端 AppTime.ZONE、各调度 cron 保持一致（Asia/Shanghai）。
 * 所有「今天」判定与时间展示都必须经由本文件，禁止直接使用本地时区的 getFullYear/getMonth/getDate 取值，
 * 否则桌面版分发到非东八区机器后会出现日期 ±1 天偏差。
 */
export const APP_TIME_ZONE = 'Asia/Shanghai'

const PARTS_FORMATTER = new Intl.DateTimeFormat('en-US', {
  timeZone: APP_TIME_ZONE,
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
  hour: '2-digit',
  minute: '2-digit',
  second: '2-digit',
  hour12: false,
})

const pad = (n) => String(n).padStart(2, '0')

/** 业务时区在某时刻相对 UTC 的偏移（毫秒） */
function zoneOffsetAt(epoch) {
  const parts = zoneParts(epoch)
  const asUtc = Date.UTC(parts.year, parts.month - 1, parts.day, parts.hour, parts.minute, parts.second)
  return asUtc - Math.floor(epoch / 1000) * 1000
}

/**
 * 取业务时区的年月日时分秒；value 支持时间戳、Date、ISO 字符串；非法值返回 null
 */
export function zoneParts(value) {
  const date = value instanceof Date ? value : new Date(value)
  if (Number.isNaN(date.getTime())) return null
  const parts = PARTS_FORMATTER.formatToParts(date)
  const pick = (type) => Number(parts.find((item) => item.type === type)?.value ?? 0)
  return {
    year: pick('year'),
    month: pick('month'),
    day: pick('day'),
    // hour12:false 在部分引擎下会把午夜返回 24，取模保证落在 0-23
    hour: pick('hour') % 24,
    minute: pick('minute'),
    second: pick('second'),
  }
}

/** 业务时区的今天 */
export function todayParts() {
  return zoneParts(Date.now())
}

/** 业务时区的墙钟时间转时间戳（毫秒），月/日允许溢出，由 Date.UTC 归一化 */
export function zoneTime(year, month, day, hour = 0, minute = 0, second = 0) {
  const guess = Date.UTC(year, month - 1, day, hour, minute, second)
  const epoch = guess - zoneOffsetAt(guess)
  const corrected = guess - zoneOffsetAt(epoch)
  return corrected === epoch ? epoch : corrected
}

/** 日期部分加减天数，入参与返回值均为 { year, month, day } */
export function shiftDate(parts, days) {
  const date = new Date(Date.UTC(parts.year, parts.month - 1, parts.day + days))
  return { year: date.getUTCFullYear(), month: date.getUTCMonth() + 1, day: date.getUTCDate() }
}

/** 日期部分转 yyyy-MM-dd */
export function dateStr(parts) {
  return `${parts.year}-${pad(parts.month)}-${pad(parts.day)}`
}

/** 格式化为 yyyy-MM-dd HH:mm，空值返回 fallback */
export function formatDateTime(value, fallback = '-') {
  if (!value) return fallback
  const parts = zoneParts(value)
  if (!parts) return String(value)
  return `${dateStr(parts)} ${pad(parts.hour)}:${pad(parts.minute)}`
}

/** 格式化为 yyyy-MM-dd，空值返回 fallback */
export function formatDateOnly(value, fallback = '') {
  if (!value) return fallback
  const parts = zoneParts(value)
  if (!parts) return String(value)
  return dateStr(parts)
}

/** 供 datetime-local 输入框使用：业务时区的 yyyy-MM-ddTHH:mm */
export function toZoneInputValue(value) {
  if (!value) return ''
  const parts = zoneParts(value)
  if (!parts) return ''
  return `${dateStr(parts)}T${pad(parts.hour)}:${pad(parts.minute)}`
}

/** datetime-local 的业务时区墙钟值转 ISO 字符串，避免浏览器按本地时区解释造成偏移 */
export function zoneInputToIso(value) {
  if (!value) return null
  const match = String(value).match(/^(\d{4})-(\d{2})-(\d{2})(?:[T ](\d{2}):(\d{2}))?/)
  if (!match) return null
  const epoch = zoneTime(
    Number(match[1]),
    Number(match[2]),
    Number(match[3]),
    Number(match[4] ?? 0),
    Number(match[5] ?? 0),
  )
  return new Date(epoch).toISOString()
}
