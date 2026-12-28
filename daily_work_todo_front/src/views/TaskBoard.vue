<script setup>
import { ref, reactive, computed, watch, onMounted, onBeforeUnmount } from 'vue'
import { createCrudApi, request } from '../api/crud'
import { periodicApi } from '../api/periodic'
import { batchApi } from '../api/batch'
import PrioritySelect from '../components/PrioritySelect.vue'
import DatePicker from '../components/DatePicker.vue'
import TagMultiSelect from '../components/TagMultiSelect.vue'
import WarningConfirm from '../components/WarningConfirm.vue'

const taskApi = createCrudApi('/personalTask')
const statusApi = createCrudApi('/ptStatus')
const priorityApi = createCrudApi('/prioritys')
const tagApi = createCrudApi('/tags')

const statuses = ref([])
const priorities = ref([])
const tags = ref([])
// 每个状态列的服务端分页数据：key -> { records, total, page, loading }
const columnState = reactive({})
// 无筛选时看板任务总数，用于展示「已筛选 X / Y」
const boardTotal = ref(0)
const draggedId = ref('')
const dragOverId = ref('')
// 拖拽来源列、卡片级插入位置：同列拖拽表示手动排序，跨列表示状态变更
const dragSourceColumnKey = ref('')
const dropTargetId = ref('')
const dropAfter = ref(false)
const columnsRef = ref(null)
const selectedTaskId = ref('')
const selectedTask = ref(null)
const detailLoading = ref(false)
const message = ref('')
const collapsed = ref({})
const showCreate = ref(false)
const submitting = ref(false)
const createForm = ref({ title: '', content: '', tagId: '', priorityId: '', deadline: '' })
const filterPriorityId = ref('')
const filterTagId = ref('')
// 截止日期筛选：'' 全部、today 今日到期、overdue 已逾期、next7days 未来 7 天
const filterDeadline = ref('')
// 详情弹框中截止日期的本地输入值与原始值，用于区分「清空」与「未修改」
const detailDeadlineInput = ref('')
const detailDeadlineOriginal = ref('')
// 关键字搜索：停止输入 300ms 后生效，与优先级、标签筛选叠加
const keyword = ref('')
const keywordEffective = ref('')
let keywordTimer = null
watch(keyword, (value) => {
  if (keywordTimer) clearTimeout(keywordTimer)
  keywordTimer = setTimeout(() => {
    keywordEffective.value = (value || '').trim().toLowerCase()
  }, 300)
})

// 批量选择：看板卡片多选
const selectedTaskIds = ref([])
const selectedSet = computed(() => new Set(selectedTaskIds.value))
function isSelected(id) { return selectedSet.value.has(id) }
function toggleSelect(id) {
  if (selectedSet.value.has(id)) {
    selectedTaskIds.value = selectedTaskIds.value.filter((x) => x !== id)
  } else {
    selectedTaskIds.value = [...selectedTaskIds.value, id]
  }
}
function clearSelection() { selectedTaskIds.value = [] }
// 切换列内全选（可选）
function toggleColumnSelect(column) {
  const colIds = (column.tasks || []).map((t) => t.ptId)
  const allSelected = colIds.every((id) => selectedSet.value.has(id))
  if (allSelected) {
    // 取消本列所有选中
    selectedTaskIds.value = selectedTaskIds.value.filter((id) => !colIds.includes(id))
  } else {
    // 选中本列所有（去重）
    selectedTaskIds.value = [...new Set([...selectedTaskIds.value, ...colIds])]
  }
}

// 批量操作弹框
const batchOpOpen = ref(false)
const batchOpType = ref('') // 'status' | 'priority' | 'tag' | 'delete'
const batchOpTarget = ref('') // 目标状态/优先级/标签 ID
const batchOpTagMode = ref('replace') // replace | append | remove
const batchSubmitting = ref(false)
const batchDeleteConfirmOpen = ref(false)

// 列内每页条数，滚动加载更多时按页追加
const COLUMN_PAGE_SIZE = 20
// 状态不在当前状态列表中的任务归入「未分类」列
const UNCATEGORIZED_KEY = '__uncategorized__'

const COLUMN_COLORS = [
  '#9ca3af',
  '#3b82f6',
  '#f59e0b',
  '#10b981',
  '#ef4444',
  '#8b5cf6',
  '#06b6d4',
  '#ec4899',
]

// 已归档的任务不在任务看板展示，只保留在「历史任务回看」中
const ARCHIVED_STATUS_ID = 'status_archived'

const columns = computed(() => {
  const visibleStatuses = statuses.value.filter((status) => status.ptStatusId !== ARCHIVED_STATUS_ID)
  const result = visibleStatuses.map((status, index) => {
    const state = columnState[status.ptStatusId] || {}
    return {
      key: status.ptStatusId,
      id: status.ptStatusId,
      name: status.ptStatusName,
      color: COLUMN_COLORS[index % COLUMN_COLORS.length],
      tasks: state.records || [],
      total: state.total || 0,
      loading: !!state.loading,
    }
  })
  const uncategorized = columnState[UNCATEGORIZED_KEY]
  if (uncategorized && uncategorized.total > 0) {
    result.push({
      key: UNCATEGORIZED_KEY,
      // 未分类列不作为拖拽目标
      id: '',
      name: '未分类',
      color: '#d1d5db',
      tasks: uncategorized.records || [],
      total: uncategorized.total,
      loading: !!uncategorized.loading,
    })
  }
  return result
})

// 当前筛选结果总数：各列 total 之和
const filteredTotal = computed(() => columns.value.reduce((sum, column) => sum + column.total, 0))

const priorityNameMap = computed(() => {
  const map = {}
  priorities.value.forEach((item) => {
    map[item.priorityId] = item.priorityName
  })
  return map
})

const tagNameMap = computed(() => {
  const map = {}
  tags.value.forEach((item) => {
    map[item.tagId] = item.tagName
  })
  return map
})

// 任务标签以逗号分隔的标签id存储，兼容旧的单标签数据
function tagIdsOf(task) {
  return (task?.tagId || '')
    .split(',')
    .map((id) => id.trim())
    .filter(Boolean)
}

const filterTagIds = computed(() =>
  (filterTagId.value || '')
    .split(',')
    .map((id) => id.trim())
    .filter(Boolean),
)

const hasFilter = computed(
  () =>
    !!keywordEffective.value ||
    !!filterPriorityId.value ||
    filterTagIds.value.length > 0 ||
    !!filterDeadline.value,
)

// 与优先级管理页圆点保持一致：排序值越小越红，越大越绿
const priorityStyleMap = computed(() => {
  const list = priorities.value.filter(
    (item) => item.priorityOrder !== null && item.priorityOrder !== undefined && item.priorityOrder !== '',
  )
  const nums = list.map((item) => Number(item.priorityOrder)).filter((n) => Number.isFinite(n))
  const map = {}
  if (!nums.length) return map
  const min = Math.min(...nums)
  const max = Math.max(...nums)
  list.forEach((item) => {
    const current = Number(item.priorityOrder)
    if (!Number.isFinite(current)) return
    const ratio = max === min ? 1 : (current - min) / (max - min)
    const hue = Math.round(ratio * 120)
    map[item.priorityId] = {
      color: `hsl(${hue}, 72%, 45%)`,
      background: `hsl(${hue}, 80%, 94%)`,
    }
  })
  return map
})

function formatDate(value) {
  if (!value) return '-'
  const date = new Date(value)
  if (isNaN(date.getTime())) return String(value)
  const pad = (n) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`
}

function formatDateOnly(value) {
  if (!value) return ''
  const date = new Date(value)
  if (isNaN(date.getTime())) return String(value)
  const pad = (n) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

// 截止日期输入框使用本地时间格式 YYYY-MM-DDTHH:mm
function toLocalInput(value) {
  if (!value) return ''
  const date = new Date(value)
  if (isNaN(date.getTime())) return ''
  const pad = (n) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`
}

// 本地输入值转为带时区的 ISO 字符串，避免后端按 UTC 解析造成时间偏移
function toISOStringOrNull(value) {
  if (!value) return null
  const date = new Date(value)
  return isNaN(date.getTime()) ? null : date.toISOString()
}

// 截止日期选择器的最小值：取「下一分钟」，避免选中已过去的当前分钟（语义为严格晚于当前时间）
const deadlineMin = ref('')
function refreshDeadlineMin() {
  const d = new Date(Date.now() + 60_000)
  d.setSeconds(0, 0)
  deadlineMin.value = toLocalInput(d)
}

// 截止日期校验：必须严格大于当前时间（等于也不允许）
function isDeadlineInFuture(value) {
  const iso = toISOStringOrNull(value)
  if (!iso) return true
  return new Date(iso).getTime() > Date.now()
}

// 逾期判定：未完成任务与当前时间比较；已完成（进入历史状态）任务与完成时间（归档时间）比较，
// 完成时未超过截止时间即视为按时完成，不再因时间流逝被打上逾期标记
function isOverdue(task) {
  if (!task?.deadlineTime) return false
  const deadline = new Date(task.deadlineTime).getTime()
  if (isNaN(deadline)) return false
  const finish = task.archivedTime ? new Date(task.archivedTime).getTime() : Date.now()
  return !isNaN(finish) && deadline < finish
}

function truncate(text, maxLen = 60) {
  if (!text) return ''
  return text.length > maxLen ? text.slice(0, maxLen) + '…' : text
}

function toggleColumn(id) {
  collapsed.value[id] = !collapsed.value[id]
}

function showMessage(text) {
  message.value = text
  window.setTimeout(() => {
    if (message.value === text) message.value = ''
  }, 2000)
}

async function loadData() {
  try {
    // 进入看板时检查并生成当天到期的周期任务
    try {
      await periodicApi.generate()
    } catch (e) {
      // 生成失败不影响看板展示
    }
    const [statusList, priorityList, tagList] = await Promise.all([
      statusApi.list(),
      priorityApi.list(),
      tagApi.list(),
    ])
    statuses.value = [...statusList].sort(
      (a, b) => (a.ptStatusOrder ?? 0) - (b.ptStatusOrder ?? 0),
    )
    priorities.value = priorityList
    tags.value = tagList
    await reloadColumns()
  } catch (e) {
    showMessage(`加载失败：${e.message}`)
  }
}

/**
 * 按当前筛选条件重新加载所有列的第一页
 */
async function reloadColumns() {
  // 重新加载后列内已加载任务集合会变化，清空批量选择，避免批量操作作用于不可见任务
  clearSelection()
  const keys = statuses.value
    .filter((status) => status.ptStatusId !== ARCHIVED_STATUS_ID)
    .map((status) => status.ptStatusId)
  keys.push(UNCATEGORIZED_KEY)
  keys.forEach((key) => {
    if (columnState[key]) {
      columnState[key].records = []
      columnState[key].page = 0
      columnState[key].total = 0
    }
  })
  await Promise.all(keys.map((key) => loadColumn(key, 1, false)))
  if (!hasFilter.value) boardTotal.value = filteredTotal.value
}

/**
 * 加载单列的一页任务；append 为 true 时追加到已有列表
 */
async function loadColumn(key, page, append) {
  // 先确保列状态存在，再从响应式对象中读取代理，直接写局部变量会绕过响应式追踪
  if (!columnState[key]) {
    columnState[key] = { records: [], total: 0, page: 0, loading: false }
  }
  const state = columnState[key]
  state.loading = true
  try {
    const params = {
      keyword: keywordEffective.value,
      priorityId: filterPriorityId.value,
      tagId: filterTagId.value,
      deadlineFilter: filterDeadline.value,
      page,
      size: COLUMN_PAGE_SIZE,
    }
    if (key === UNCATEGORIZED_KEY) params.uncategorized = true
    else params.ptStatusId = key
    const result = await taskApi.page(params)
    const records = result.records || []
    state.records = append ? [...state.records, ...records] : records
    state.total = result.total || 0
    state.page = page
  } catch (e) {
    showMessage(`加载失败：${e.message}`)
  } finally {
    state.loading = false
  }
}

function loadMore(column) {
  const state = columnState[column.key]
  if (!state || state.loading) return
  loadColumn(column.key, (state.page || 0) + 1, true)
}

// 筛选条件变化后重新拉取各列第一页
watch([keywordEffective, filterPriorityId, filterTagId, filterDeadline], () => {
  if (!statuses.value.length) return
  reloadColumns()
})

async function openDetail(task) {
  selectedTaskId.value = task.ptId
  detailLoading.value = true
  selectedTask.value = null
  refreshDeadlineMin()
  try {
    selectedTask.value = await taskApi.getById(task.ptId)
    detailDeadlineInput.value = toLocalInput(selectedTask.value.deadlineTime)
    detailDeadlineOriginal.value = selectedTask.value.deadlineTime || ''
  } catch (e) {
    showMessage(`加载详情失败：${e.message}`)
    selectedTaskId.value = ''
  } finally {
    detailLoading.value = false
  }
}

function closeDetail() {
  selectedTaskId.value = ''
  selectedTask.value = null
  detailDeadlineInput.value = ''
  detailDeadlineOriginal.value = ''
  deleteConfirmOpen.value = false
}

// 遮罩按下/抬起都在遮罩上才允许关闭，避免在输入框内选中文字拖到弹框外误关
const detailMaskDown = ref(false)
const createMaskDown = ref(false)

function onDetailMaskUp() {
  if (detailMaskDown.value) closeDetail()
  detailMaskDown.value = false
}

function onCreateMaskUp() {
  if (createMaskDown.value) closeCreate()
  createMaskDown.value = false
}

const saving = ref(false)

async function saveTask() {
  const task = selectedTask.value
  if (!task || saving.value) return
  if (!task.title || !task.title.trim()) {
    showWarning('任务标题不能为空', '请先填写任务标题再保存。')
    return
  }
  // 方案A：以分钟精度比较截止日期是否被改动（后端返回值带秒，输入框仅到分钟，需归一化后比较）。
  // 仅当改动为一个非空未来值时才校验；未改动则不提交 deadlineTime，由后端保留原值（即使已过期）；清空走 clearDeadline。
  const inputVal = detailDeadlineInput.value
  const origLocal = toLocalInput(detailDeadlineOriginal.value)
  const deadlineChanged = inputVal !== origLocal
  const newDeadlineISO = toISOStringOrNull(inputVal)
  if (deadlineChanged && newDeadlineISO != null && !isDeadlineInFuture(inputVal)) {
    showWarning('截止日期无效', '截止日期必须晚于当前时间。')
    return
  }
  saving.value = true
  try {
    const payload = { ...task }
    payload.title = payload.title.trim()
    payload.content = payload.content ?? ''
    if (payload.priorityId === '') payload.priorityId = null
    if (payload.tagId === '') payload.tagId = null
    if (deadlineChanged) {
      // 改动时提交新值；清空时为 null，配合 clearDeadline 通知后端置空
      payload.deadlineTime = newDeadlineISO
      payload.clearDeadline = !inputVal && !!detailDeadlineOriginal.value
    } else {
      // 未改动截止日期：不提交该字段，后端保留原值（方案A，避免阻断已逾期任务的其他字段编辑）
      payload.deadlineTime = undefined
      payload.clearDeadline = false
    }
    const ok = await taskApi.update(payload)
    if (!ok) throw new Error('后端返回失败')
    // 保存成功后重新加载所有数据（后端 list 已改为按优先级/创建时间/更新时间排序）
    await loadData()
    // 保存成功后关闭详情弹框
    closeDetail()
    showMessage('已保存')
  } catch (e) {
    showMessage(`保存失败：${e.message}`)
  } finally {
    saving.value = false
  }
}

const deleteConfirmOpen = ref(false)

// 通用警告弹窗：校验任务标题非空时使用，其他类似警告也走这里
const warningOpen = ref(false)
const warningTitle = ref('')
const warningMessage = ref('')
function showWarning(title, message) {
  warningTitle.value = title
  warningMessage.value = message
  warningOpen.value = true
}

function askDelete() {
  deleteConfirmOpen.value = true
}

function cancelDelete() {
  deleteConfirmOpen.value = false
}

async function confirmDelete() {
  const task = selectedTask.value
  deleteConfirmOpen.value = false
  if (!task) return
  try {
    const ok = await taskApi.remove(task.ptId)
    if (!ok) throw new Error('后端返回失败')
    showMessage(`【${task.title || '未命名任务'}】已删除`)
    closeDetail()
    await reloadColumns()
  } catch (e) {
    showMessage(`删除失败：${e.message}`)
  }
}

// ========== 批量操作函数 ==========

function openBatchOp(type) {
  if (!selectedTaskIds.value.length) return
  batchOpType.value = type
  batchOpTarget.value = ''
  batchOpTagMode.value = 'replace'
  batchOpOpen.value = true
}

function closeBatchOp() {
  batchOpOpen.value = false
  batchOpType.value = ''
  batchOpTarget.value = ''
  batchOpTagMode.value = 'replace'
}

async function confirmBatchOp() {
  if (!selectedTaskIds.value.length || batchSubmitting.value) return
  const ids = [...selectedTaskIds.value]
  batchSubmitting.value = true
  try {
    let ok = false
    const n = ids.length
    const typeLabel = { status: '状态', priority: '优先级', tag: '标签' }[batchOpType.value] || ''
    let targetLabel = ''

    if (batchOpType.value === 'status') {
      if (!batchOpTarget.value) { showMessage('请选择目标状态'); return }
      ok = await batchApi.updateStatus(ids, batchOpTarget.value)
      targetLabel = statuses.value.find((s) => s.ptStatusId === batchOpTarget.value)?.ptStatusName || '目标状态'
    } else if (batchOpType.value === 'priority') {
      // 支持清除：空字符串 → null
      ok = await batchApi.updatePriority(ids, batchOpTarget.value || null)
      targetLabel = batchOpTarget.value
        ? (priorities.value.find((p) => p.priorityId === batchOpTarget.value)?.priorityName || '目标优先级')
        : '清除优先级'
    } else if (batchOpType.value === 'tag') {
      if (!batchOpTarget.value) { showMessage('请选择目标标签'); return }
      ok = await batchApi.updateTag(ids, batchOpTarget.value, batchOpTagMode.value)
      const tagName = tags.value.find((t) => t.tagId === batchOpTarget.value)?.tagName || '目标标签'
      const modeLabel = { replace: '替换为', append: '追加', remove: '移除' }[batchOpTagMode.value] || ''
      targetLabel = `${modeLabel}标签「${tagName}」`
    }

    if (!ok) throw new Error('后端返回失败')
    closeBatchOp()
    clearSelection()
    showMessage(`已对 ${n} 个任务执行：${typeLabel} → ${targetLabel}`)
    await reloadColumns()
  } catch (e) {
    showMessage(`批量操作失败：${e.message}`)
  } finally {
    batchSubmitting.value = false
  }
}

function askBatchDelete() {
  if (!selectedTaskIds.value.length) return
  batchDeleteConfirmOpen.value = true
}

function cancelBatchDelete() {
  batchDeleteConfirmOpen.value = false
}

async function confirmBatchDelete() {
  const ids = [...selectedTaskIds.value]
  const n = ids.length
  batchDeleteConfirmOpen.value = false
  try {
    const ok = await batchApi.delete(ids)
    if (!ok) throw new Error('后端返回失败')
    clearSelection()
    showMessage(`已删除 ${n} 个任务`)
    await reloadColumns()
  } catch (e) {
    showMessage(`批量删除失败：${e.message}`)
  }
}

function openCreate() {
  createForm.value = { title: '', content: '', tagId: '', priorityId: '', deadline: '' }
  refreshDeadlineMin()
  showCreate.value = true
}

function closeCreate() {
  showCreate.value = false
  submitting.value = false
}

async function submitCreate() {
  const { title, content, tagId, priorityId, deadline } = createForm.value
  if (!title.trim()) {
    showWarning('任务标题不能为空', '请先填写任务标题再创建。')
    return
  }
  if (deadline && !isDeadlineInFuture(deadline)) {
    showWarning('截止日期无效', '截止日期必须晚于当前时间。')
    return
  }
  submitting.value = true
  try {
    const ok = await taskApi.save({
      title: title.trim(),
      content: content?.trim() ?? '',
      tagId: tagId || null,
      priorityId: priorityId || null,
      deadlineTime: toISOStringOrNull(deadline),
    })
    if (!ok) throw new Error('后端返回失败')
    showMessage(`【${title.trim()}】已创建`)
    closeCreate()
    await loadData()
  } catch (e) {
    showMessage(`创建失败：${e.message}`)
  } finally {
    submitting.value = false
  }
}

function onKeydown(e) {
  if (e.key === 'Escape') {
    if (deleteConfirmOpen.value) cancelDelete()
    else if (showCreate.value) closeCreate()
    else if (selectedTaskId.value) closeDetail()
  }
}

function onDragStart(task, column, event) {
  draggedId.value = task.ptId
  dragSourceColumnKey.value = column.key
  event.dataTransfer.effectAllowed = 'move'
  event.dataTransfer.setData('text/plain', task.ptId)
}

function onDragEnd() {
  resetDragState()
}

// 清空拖拽状态，跨列移动与列内排序共用
function resetDragState() {
  draggedId.value = ''
  dragOverId.value = ''
  dragSourceColumnKey.value = ''
  dropTargetId.value = ''
  dropAfter.value = false
  stopDragScroll()
}

// 拖动任务到看板左右边缘时自动横向滚动，便于拖到当前视口外的状态列
const DRAG_SCROLL_EDGE = 80
const DRAG_SCROLL_MAX_SPEED = 20
let dragScrollFrame = 0
let dragPointerX = 0
let dragPointerY = 0

function onWindowDragOver(event) {
  if (!draggedId.value) return
  dragPointerX = event.clientX
  dragPointerY = event.clientY
  if (!dragScrollFrame) dragScrollFrame = requestAnimationFrame(autoScrollColumns)
}

function autoScrollColumns() {
  dragScrollFrame = 0
  const el = columnsRef.value
  if (!el || !draggedId.value) return
  const rect = el.getBoundingClientRect()
  if (dragPointerY < rect.top - 60 || dragPointerY > rect.bottom + 60) return
  let delta = 0
  if (dragPointerX < rect.left + DRAG_SCROLL_EDGE) {
    const ratio = (rect.left + DRAG_SCROLL_EDGE - dragPointerX) / DRAG_SCROLL_EDGE
    delta = -Math.ceil(Math.min(ratio, 1) * DRAG_SCROLL_MAX_SPEED)
  } else if (dragPointerX > rect.right - DRAG_SCROLL_EDGE) {
    const ratio = (dragPointerX - (rect.right - DRAG_SCROLL_EDGE)) / DRAG_SCROLL_EDGE
    delta = Math.ceil(Math.min(ratio, 1) * DRAG_SCROLL_MAX_SPEED)
  }
  if (!delta) return
  const before = el.scrollLeft
  el.scrollLeft = before + delta
  if (el.scrollLeft !== before) dragScrollFrame = requestAnimationFrame(autoScrollColumns)
}

function stopDragScroll() {
  if (dragScrollFrame) {
    cancelAnimationFrame(dragScrollFrame)
    dragScrollFrame = 0
  }
}

function onDragOver(column) {
  // 同列拖拽用于手动排序，不做整列高亮
  if (!column.id || dragSourceColumnKey.value === column.key) return
  dragOverId.value = column.id
  dropTargetId.value = ''
  dropAfter.value = false
}

function onDragLeave(column) {
  if (dragOverId.value === column.id) dragOverId.value = ''
}

// 拖拽进入卡片：同列显示插入位置指示线，跨列高亮目标列
function onCardDragOver(column, task, event) {
  if (!draggedId.value || draggedId.value === task.ptId) return
  if (!column.id || dragSourceColumnKey.value !== column.key) {
    dragOverId.value = column.id
    dropTargetId.value = ''
    dropAfter.value = false
    return
  }
  const rect = event.currentTarget.getBoundingClientRect()
  dragOverId.value = ''
  dropTargetId.value = task.ptId
  dropAfter.value = event.clientY > rect.top + rect.height / 2
}

function onCardDragLeave(task, event) {
  // 在卡片内部元素间移动时不清除指示线
  if (event && event.currentTarget && event.relatedTarget
    && event.currentTarget.contains(event.relatedTarget)) {
    return
  }
  if (dropTargetId.value === task.ptId) {
    dropTargetId.value = ''
    dropAfter.value = false
  }
}

// 拖到卡片上：跨列修改状态并由后端按优先级归位，同列为手动排序
async function onCardDrop(column, task) {
  const taskId = draggedId.value
  if (!taskId) {
    resetDragState()
    return
  }
  if (!column.id || dragSourceColumnKey.value !== column.key) {
    await moveTaskToColumn(taskId, column)
    return
  }
  const after = dropAfter.value
  resetDragState()
  await reorderColumnTask(column, taskId, task.ptId, after)
}

// 拖到列空白处：跨列时修改状态并按目标列现有规则归位，同列不做处理
async function onDrop(column) {
  const taskId = draggedId.value
  if (!taskId || !column.id) {
    resetDragState()
    return
  }
  await moveTaskToColumn(taskId, column)
}

async function moveTaskToColumn(taskId, column) {
  resetDragState()
  if (!taskId || !column.id) return

  const sourceKey = Object.keys(columnState).find((key) =>
    (columnState[key].records || []).some((item) => item.ptId === taskId),
  )
  const task = sourceKey ? columnState[sourceKey].records.find((item) => item.ptId === taskId) : null
  if (!task || task.ptStatusId === column.id) return

  try {
    const ok = await taskApi.update({ ptId: taskId, ptStatusId: column.id })
    if (!ok) throw new Error('后端返回失败')
    showMessage(`【${task.title || '未命名任务'}】已移动到${column.name}`)
    if (selectedTaskId.value === taskId && selectedTask.value) {
      selectedTask.value = { ...selectedTask.value, ptStatusId: column.id }
    }
    // 跨列移动只重载来源列与目标列第一页，原选中项可能已不在可见范围，清空选择
    clearSelection()
    // 只刷新来源列与目标列，保留其他列已加载的分页数据
    await Promise.all([
      sourceKey ? loadColumn(sourceKey, 1, false) : Promise.resolve(),
      loadColumn(column.id, 1, false),
    ])
  } catch (e) {
    showMessage(`移动失败：${e.message}`)
  }
}

// 列内手动排序：先本地重排，再按列内当前顺序提交排序值，失败时回滚为服务端顺序
async function reorderColumnTask(column, taskId, targetTaskId, after) {
  const state = columnState[column.key]
  if (!state || taskId === targetTaskId) return
  const records = [...(state.records || [])]
  const fromIndex = records.findIndex((item) => item.ptId === taskId)
  if (fromIndex < 0) return
  const [moved] = records.splice(fromIndex, 1)
  let toIndex = records.findIndex((item) => item.ptId === targetTaskId)
  if (toIndex < 0) toIndex = records.length
  if (after) toIndex += 1
  // 落点未变化时不提交
  if (toIndex === fromIndex) return
  records.splice(toIndex, 0, moved)
  state.records = records
  try {
    const ok = await request('/personalTask/sort', {
      method: 'PUT',
      body: JSON.stringify({ ptStatusId: column.id, ptIds: records.map((item) => item.ptId) }),
    })
    if (!ok) throw new Error('后端返回失败')
    showMessage('已调整列内顺序')
  } catch (e) {
    showMessage(`排序失败：${e.message}`)
    await loadColumn(column.key, 1, false)
  }
}

onMounted(() => {
  loadData()
  window.addEventListener('keydown', onKeydown)
  window.addEventListener('dragover', onWindowDragOver)
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKeydown)
  window.removeEventListener('dragover', onWindowDragOver)
  stopDragScroll()
  if (keywordTimer) clearTimeout(keywordTimer)
})
</script>

<template>
  <div class="board">
    <header class="board-header">
      <h2 class="board-title">任务看板</h2>
      <span v-if="message" class="board-message">{{ message }}</span>
      <button type="button" class="btn-new" @click="openCreate">+ 新建任务</button>
    </header>

    <div class="filter-bar">
      <div class="filter-item">
        <span class="filter-label">关键字</span>
        <input
          v-model="keyword"
          class="keyword-input"
          type="text"
          placeholder="搜索标题或内容"
          aria-label="搜索任务标题或内容"
        />
      </div>
      <div class="filter-item">
        <span class="filter-label">优先级</span>
        <PrioritySelect
          v-model="filterPriorityId"
          :priorities="priorities"
          input-id="board-filter-priority"
          placeholder="全部优先级"
        />
      </div>
      <div class="filter-item">
        <span class="filter-label">标签</span>
        <TagMultiSelect
          v-model="filterTagId"
          :tags="tags"
          :allow-create="false"
          input-id="board-filter-tag"
          placeholder="全部标签"
          @created="tags = $event"
        />
      </div>
      <div class="filter-item">
        <span class="filter-label">截止日期</span>
        <select v-model="filterDeadline" class="keyword-input">
          <option value="">全部</option>
          <option value="today">今日到期</option>
          <option value="overdue">已逾期</option>
          <option value="next7days">未来 7 天</option>
        </select>
      </div>
      <span v-if="hasFilter" class="filter-tip">已筛选 {{ filteredTotal }} / {{ boardTotal }} 个任务</span>
    </div>

    <!-- 批量操作工具栏：有选中任务时显示 -->
    <div v-if="selectedTaskIds.length" class="batch-bar">
      <span class="batch-count">已选 <strong>{{ selectedTaskIds.length }}</strong> 个任务</span>
      <div class="batch-actions">
        <button type="button" class="batch-btn" @click="openBatchOp('status')">批量改状态</button>
        <button type="button" class="batch-btn" @click="openBatchOp('priority')">批量改优先级</button>
        <button type="button" class="batch-btn" @click="openBatchOp('tag')">批量改标签</button>
        <button type="button" class="batch-btn danger" @click="askBatchDelete">批量删除</button>
        <button type="button" class="batch-btn ghost" @click="clearSelection">清空选择</button>
      </div>
    </div>

    <div ref="columnsRef" class="columns">
      <section
        v-for="column in columns"
        :key="column.key"
        class="column"
        :class="{ 'drop-active': dragOverId === column.id }"
        @dragover.prevent="onDragOver(column)"
        @dragleave="onDragLeave(column)"
        @drop.prevent="onDrop(column)"
      >
        <header class="column-header">
          <span class="dot" :style="{ background: column.color }"></span>
          <span class="column-name">{{ column.name }}</span>
          <span class="count">{{ column.total }}</span>
          <button
            type="button"
            class="col-toggle"
            :title="collapsed[column.id] ? '展开任务内容' : '收起任务内容'"
            @click.stop="toggleColumn(column.id)"
          >
            {{ collapsed[column.id] ? '展开' : '收起' }}
          </button>
        </header>

        <div class="cards">
          <article
            v-for="task in column.tasks"
            :key="task.ptId"
            class="card"
            :class="{
              dragging: draggedId === task.ptId,
              selected: selectedTaskId === task.ptId,
              'card-selected': isSelected(task.ptId),
              'insert-before': dropTargetId === task.ptId && !dropAfter,
              'insert-after': dropTargetId === task.ptId && dropAfter,
            }"
            draggable="true"
            @click="openDetail(task)"
            @dragstart="onDragStart(task, column, $event)"
            @dragend="onDragEnd"
            @dragover.prevent.stop="onCardDragOver(column, task, $event)"
            @dragleave.stop="onCardDragLeave(task, $event)"
            @drop.prevent.stop="onCardDrop(column, task)"
          >
            <!-- 批量选择复选框 -->
            <label class="card-checkbox" @click.stop>
              <input
                type="checkbox"
                :checked="isSelected(task.ptId)"
                @change="toggleSelect(task.ptId)"
              />
            </label>
            <div v-if="task.title" class="card-title">{{ task.title }}</div>
            <p v-if="task.content && !collapsed[column.id]" class="card-content">{{ truncate(task.content) }}</p>
            <div
              v-if="!collapsed[column.id] && ((task.priorityId && priorityNameMap[task.priorityId]) || tagIdsOf(task).length)"
              class="card-tags"
            >
              <span
                v-if="task.priorityId && priorityNameMap[task.priorityId]"
                class="chip priority"
                :style="priorityStyleMap[task.priorityId]"
              >
                优先级：{{ priorityNameMap[task.priorityId] }}
              </span>
              <template v-for="tagId in tagIdsOf(task)" :key="tagId">
                <span v-if="tagNameMap[tagId]" class="chip tag">{{ tagNameMap[tagId] }}</span>
              </template>
            </div>
            <p class="card-meta">创建于 {{ formatDateOnly(task.createdTme) }}</p>
            <p v-if="task.deadlineTime" class="card-deadline" :class="{ overdue: isOverdue(task) }">
              截止 {{ formatDate(task.deadlineTime) }}
              <span v-if="isOverdue(task)" class="overdue-tag">已逾期</span>
            </p>
          </article>

          <p v-if="column.loading && !column.tasks.length" class="empty">加载中…</p>
          <p v-else-if="!column.tasks.length" class="empty">
            {{ hasFilter ? '没有符合筛选的任务' : '这个状态还没有任务' }}
          </p>
          <button
            v-if="column.tasks.length < column.total"
            type="button"
            class="load-more"
            :disabled="column.loading"
            @click.stop="loadMore(column)"
          >
            {{ column.loading ? '加载中…' : `加载更多（${column.tasks.length}/${column.total}）` }}
          </button>
        </div>
      </section>
    </div>
  </div>

  <Teleport to="body">
    <div v-if="selectedTaskId" class="modal-mask" @mousedown.self="detailMaskDown = true" @mouseup.self="onDetailMaskUp">
      <div class="detail-dialog" role="dialog" aria-modal="true" aria-label="任务详情" @mousedown="detailMaskDown = false">
        <header class="detail-header">
          <h3 class="detail-title">任务详情</h3>
          <button type="button" class="detail-close" @click="closeDetail" aria-label="关闭">×</button>
        </header>

        <div v-if="detailLoading" class="detail-loading">加载中…</div>

        <div v-else-if="selectedTask" class="detail-body">
          <section class="detail-section">
            <label class="detail-label" for="dt-title">任务标题</label>
            <input
              id="dt-title"
              v-model="selectedTask.title"
              class="form-input"
              placeholder="请输入任务标题"
              maxlength="200"
            />
          </section>

          <section class="detail-section">
            <label class="detail-label" for="dt-content">任务内容</label>
            <textarea
              id="dt-content"
              v-model="selectedTask.content"
              class="form-textarea"
              placeholder="请输入任务内容"
              rows="5"
            ></textarea>
          </section>

          <section class="detail-section">
            <label class="detail-label" for="dt-priority">优先级</label>
            <PrioritySelect v-model="selectedTask.priorityId" :priorities="priorities" input-id="dt-priority" />
          </section>

          <section class="detail-section">
            <label class="detail-label" for="dt-tag">标签（可多选）</label>
            <TagMultiSelect v-model="selectedTask.tagId" :tags="tags" input-id="dt-tag" @created="tags = $event" />
          </section>

          <section class="detail-section">
            <label class="detail-label" for="dt-deadline">截止日期</label>
            <div class="deadline-row">
              <DatePicker
                v-model="detailDeadlineInput"
                type="datetime"
                :min="deadlineMin"
                input-id="dt-deadline"
                input-class="form-input"
                placeholder="选择截止时间"
              />
              <button
                v-if="detailDeadlineInput"
                type="button"
                class="link-btn"
                @click="detailDeadlineInput = ''"
              >
                清除
              </button>
              <span v-if="isOverdue(selectedTask)" class="overdue-tag">已逾期</span>
            </div>
          </section>

          <section class="detail-section">
            <div class="detail-label">创建时间</div>
            <div class="detail-value">{{ formatDate(selectedTask.createdTme) }}</div>
          </section>

          <section class="detail-section">
            <div class="detail-label">更新时间</div>
            <div class="detail-value">{{ formatDate(selectedTask.updatedTime) }}</div>
          </section>
        </div>

        <footer v-if="selectedTask && !detailLoading" class="detail-footer">
          <button type="button" class="btn-save" :disabled="saving" @click="saveTask">{{ saving ? '保存中…' : '保存' }}</button>
          <button type="button" class="btn-delete" @click="askDelete">删除</button>
        </footer>
      </div>

    </div>

    <div v-if="deleteConfirmOpen" class="modal-mask confirm-mask" @click.self="cancelDelete">
      <div class="confirm-dialog" role="alertdialog" aria-modal="true" aria-label="删除确认">
        <div class="confirm-title">删除任务</div>
        <div class="confirm-text">确定删除任务「{{ selectedTask?.title || '未命名任务' }}」吗？删除后不可恢复。</div>
        <div class="confirm-actions">
          <button type="button" class="confirm-btn cancel" @click="cancelDelete">取消</button>
          <button type="button" class="confirm-btn danger" @click="confirmDelete">确定删除</button>
        </div>
      </div>
    </div>

    <WarningConfirm v-model:open="warningOpen" :title="warningTitle" :message="warningMessage" />

    <!-- 批量操作弹框 -->
    <div v-if="batchOpOpen" class="modal-mask" @click.self="closeBatchOp">
      <div class="batch-op-dialog" role="dialog" aria-modal="true" aria-label="批量操作">
        <div class="batch-op-title">
          {{ { status: '批量修改状态', priority: '批量修改优先级', tag: '批量修改标签' }[batchOpType] || '批量操作' }}
        </div>
        <div class="batch-op-subtitle">已选择 {{ selectedTaskIds.length }} 个任务</div>

        <div class="batch-op-body">
          <!-- 状态选择 -->
          <template v-if="batchOpType === 'status'">
            <label class="batch-op-label">目标状态</label>
            <select v-model="batchOpTarget" class="form-input batch-op-select">
              <option value="">请选择状态</option>
              <option
                v-for="s in statuses.filter((x) => x.isHistory !== 1 && x.ptStatusId !== ARCHIVED_STATUS_ID)"
                :key="s.ptStatusId"
                :value="s.ptStatusId"
              >{{ s.ptStatusName }}</option>
            </select>
          </template>

          <!-- 优先级选择 -->
          <template v-if="batchOpType === 'priority'">
            <label class="batch-op-label">目标优先级</label>
            <select v-model="batchOpTarget" class="form-input batch-op-select">
              <option value="">（清除优先级）</option>
              <option v-for="p in priorities" :key="p.priorityId" :value="p.priorityId">{{ p.priorityName }}</option>
            </select>
          </template>

          <!-- 标签选择 -->
          <template v-if="batchOpType === 'tag'">
            <label class="batch-op-label">目标标签</label>
            <select v-model="batchOpTarget" class="form-input batch-op-select">
              <option value="">请选择标签</option>
              <option v-for="t in tags" :key="t.tagId" :value="t.tagId">{{ t.tagName }}</option>
            </select>
            <label class="batch-op-label">操作方式</label>
            <select v-model="batchOpTagMode" class="form-input batch-op-select">
              <option value="replace">替换现有标签</option>
              <option value="append">追加到现有标签</option>
              <option value="remove">从现有标签中移除</option>
            </select>
          </template>
        </div>

        <div class="batch-op-actions">
          <button type="button" class="confirm-btn cancel" :disabled="batchSubmitting" @click="closeBatchOp">取消</button>
          <button type="button" class="confirm-btn danger" :disabled="batchSubmitting" @click="confirmBatchOp">
            {{ batchSubmitting ? '处理中…' : '确定' }}
          </button>
        </div>
      </div>
    </div>

    <!-- 批量删除确认弹框 -->
    <div v-if="batchDeleteConfirmOpen" class="modal-mask confirm-mask" @click.self="cancelBatchDelete">
      <div class="confirm-dialog" role="alertdialog" aria-modal="true" aria-label="批量删除确认">
        <div class="confirm-title">批量删除任务</div>
        <div class="confirm-text">
          确定删除选中的 <strong>{{ selectedTaskIds.length }}</strong> 个任务吗？删除后不可恢复。
        </div>
        <div class="confirm-actions">
          <button type="button" class="confirm-btn cancel" @click="cancelBatchDelete">取消</button>
          <button type="button" class="confirm-btn danger" @click="confirmBatchDelete">确定删除</button>
        </div>
      </div>
    </div>

    <div v-if="showCreate" class="modal-mask" @mousedown.self="createMaskDown = true" @mouseup.self="onCreateMaskUp">
      <form class="detail-dialog" role="dialog" aria-modal="true" aria-label="新建任务" @submit.prevent="submitCreate" @mousedown="createMaskDown = false">
        <header class="detail-header">
          <h3 class="detail-title">新建任务</h3>
          <button type="button" class="detail-close" @click="closeCreate" aria-label="关闭">×</button>
        </header>

        <div class="detail-body">
          <section class="detail-section">
            <label class="detail-label" for="nc-title">任务标题</label>
            <input id="nc-title" v-model="createForm.title" class="form-input" placeholder="请输入任务标题" maxlength="200" />
          </section>

          <section class="detail-section">
            <label class="detail-label" for="nc-content">任务内容</label>
            <textarea
              id="nc-content"
              v-model="createForm.content"
              class="form-textarea"
              placeholder="请输入任务内容"
              rows="5"
            ></textarea>
          </section>

          <section class="detail-section">
            <label class="detail-label" for="nc-priority">优先级</label>
            <PrioritySelect v-model="createForm.priorityId" :priorities="priorities" input-id="nc-priority" />
          </section>

          <section class="detail-section">
            <label class="detail-label" for="nc-tag">标签（可多选）</label>
            <TagMultiSelect v-model="createForm.tagId" :tags="tags" input-id="nc-tag" @created="tags = $event" />
          </section>

          <section class="detail-section">
            <label class="detail-label" for="nc-deadline">截止日期</label>
            <DatePicker
              v-model="createForm.deadline"
              type="datetime"
              :min="deadlineMin"
              input-id="nc-deadline"
              input-class="form-input"
              placeholder="选择截止时间"
            />
          </section>
        </div>

        <footer class="dialog-footer">
          <button type="button" class="btn cancel" :disabled="submitting" @click="closeCreate">取消</button>
          <button type="submit" class="btn primary" :disabled="submitting">{{ submitting ? '创建中…' : '创建' }}</button>
        </footer>
      </form>
    </div>
  </Teleport>
</template>

<style scoped>
.board {
  display: flex;
  flex-direction: column;
  height: 100%;
  padding: 20px 24px;
  box-sizing: border-box;
  gap: 16px;
}

.board-header {
  display: flex;
  align-items: center;
  gap: 12px;
}

.board-title {
  margin: 0;
  font-size: 20px;
  color: var(--text-primary);
}

.board-message {
  font-size: 13px;
  color: var(--accent);
}

.btn-new {
  margin-left: auto;
  padding: 7px 16px;
  font-size: 13px;
  font-weight: 500;
  color: var(--on-accent);
  background: var(--accent);
  border: none;
  border-radius: 6px;
  cursor: pointer;
  transition: background 0.15s, box-shadow 0.15s;
}

.btn-new:hover {
  background: var(--accent-strong);
  box-shadow: 0 2px 6px rgba(59, 130, 246, 0.3);
}

.filter-bar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 16px;
}

.filter-item {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 240px;
}

.filter-label {
  flex-shrink: 0;
  font-size: 13px;
  color: var(--text-regular);
}

.filter-item :deep(.priority-select) {
  flex: 1;
  min-width: 0;
}

.filter-item :deep(.tag-select-trigger) {
  flex: 1;
  min-width: 0;
}

.keyword-input {
  flex: 1;
  min-width: 0;
  height: 34px;
  padding: 0 10px;
  font-size: 13px;
  color: var(--text-primary);
  background: var(--bg-card);
  border: 1px solid var(--border-strong);
  border-radius: 6px;
  outline: none;
  box-sizing: border-box;
}

.keyword-input:focus {
  border-color: var(--accent);
}

.filter-tip {
  font-size: 13px;
  color: var(--text-muted);
}

.columns {
  flex: 1;
  min-height: 0;
  display: flex;
  gap: 12px;
  justify-content: safe center;
  overflow-x: auto;
}

.column {
  flex: 1 0 240px;
  max-width: 340px;
  display: flex;
  flex-direction: column;
  min-height: 0;
  background: var(--bg-card);
  border: 1px solid var(--border);
  border-radius: 8px;
  transition: border-color 0.2s, background 0.2s;
}

.column.drop-active {
  border-color: var(--accent);
  background: var(--accent-soft);
}

.column-header {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 14px 14px 10px;
}

.dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex-shrink: 0;
}

.column-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
}

.count {
  margin-left: auto;
  min-width: 22px;
  padding: 1px 7px;
  font-size: 12px;
  text-align: center;
  color: var(--text-muted);
  background: var(--bg-muted);
  border-radius: 10px;
}

.col-toggle {
  margin-left: 6px;
  padding: 2px 8px;
  font-size: 12px;
  color: var(--accent);
  background: transparent;
  border: 1px solid var(--accent-soft-border);
  border-radius: 4px;
  cursor: pointer;
  transition: background 0.15s;
}

.col-toggle:hover {
  background: var(--accent-soft);
}

.cards {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 0 10px 12px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.card {
  padding: 10px 12px;
  background: var(--bg-card);
  border: 1px solid var(--border);
  border-radius: 8px;
  box-shadow: var(--shadow-card);
  cursor: grab;
  transition: box-shadow 0.2s, border-color 0.2s;
}

.card:hover {
  border-color: var(--border-strong);
  box-shadow: var(--shadow-card-hover);
}

.card.selected {
  border-color: var(--accent);
  box-shadow: 0 0 0 2px rgba(59, 130, 246, 0.2);
}

.card.dragging {
  opacity: 0.85;
}

/* 列内手动排序的插入位置指示线 */
.card.insert-before::before,
.card.insert-after::after {
  content: '';
  position: absolute;
  left: 6px;
  right: 6px;
  height: 2px;
  background: var(--accent);
  border-radius: 1px;
  pointer-events: none;
}

.card.insert-before::before {
  top: -5px;
}

.card.insert-after::after {
  bottom: -5px;
}

.card-title {
  margin: 0 0 6px;
  font-size: 14px;
  font-weight: 600;
  line-height: 1.4;
  color: var(--text-primary);
}

.card-content {
  margin: 0 0 8px;
  font-size: 13px;
  line-height: 1.5;
  color: var(--text-muted);
  white-space: pre-wrap;
  word-break: break-word;
}

.card-meta {
  margin: 0;
  font-size: 12px;
  color: var(--text-faint);
}

.card-deadline {
  margin: 4px 0 0;
  font-size: 12px;
  color: var(--text-muted);
}

.card-deadline.overdue {
  color: var(--error-text);
}

.overdue-tag {
  display: inline-block;
  margin-left: 6px;
  padding: 1px 6px;
  font-size: 11px;
  color: #ffffff;
  background: #ef4444;
  border-radius: 8px;
  white-space: nowrap;
}

.deadline-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.link-btn {
  padding: 0;
  font-size: 13px;
  color: var(--accent);
  background: transparent;
  border: none;
  cursor: pointer;
}

.link-btn:hover {
  text-decoration: underline;
}

.card-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin: 0 0 8px;
}

.chip {
  padding: 1px 8px;
  font-size: 12px;
  line-height: 18px;
  border-radius: 10px;
  white-space: nowrap;
}

.chip.priority {
  color: #b45309;
  background: #fef3c7;
}

.chip.tag {
  color: var(--accent-text);
  background: var(--bg-card);
  border: 1px solid currentColor;
  border-radius: 999px;
}

.empty {
  margin: 24px 0;
  text-align: center;
  font-size: 13px;
  color: var(--border-strong);
}

.load-more {
  flex-shrink: 0;
  padding: 7px 0;
  font-size: 12px;
  color: var(--accent);
  background: var(--bg-subtle);
  border: 1px dashed var(--border-strong);
  border-radius: 6px;
  cursor: pointer;
  transition: background 0.15s, border-color 0.15s;
}

.load-more:hover:not(:disabled) {
  background: var(--accent-soft);
  border-color: var(--accent-border-strong);
}

.load-more:disabled {
  color: var(--text-faint);
  cursor: not-allowed;
}

.modal-mask {
  position: fixed;
  inset: 0;
  background: var(--mask);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 2000;
  animation: fadeIn 0.15s ease-out;
}

@keyframes fadeIn {
  from { opacity: 0; }
  to { opacity: 1; }
}

.detail-dialog {
  width: 480px;
  max-width: calc(100vw - 32px);
  max-height: calc(100vh - 48px);
  display: flex;
  flex-direction: column;
  background: var(--bg-card);
  border-radius: 10px;
  box-shadow: var(--shadow-modal);
  overflow: hidden;
  animation: dialogPop 0.18s ease-out;
}

@keyframes dialogPop {
  from {
    opacity: 0;
    transform: scale(0.94) translateY(8px);
  }
  to {
    opacity: 1;
    transform: scale(1) translateY(0);
  }
}

.detail-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 20px;
  border-bottom: 1px solid var(--border);
  flex-shrink: 0;
}

.detail-title {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
  color: var(--text-primary);
}

.detail-close {
  width: 32px;
  height: 32px;
  border: none;
  background: transparent;
  font-size: 22px;
  line-height: 32px;
  color: var(--text-faint);
  cursor: pointer;
  border-radius: 6px;
  padding: 0;
  transition: background 0.15s, color 0.15s;
}

.detail-close:hover {
  color: var(--text-secondary);
  background: var(--bg-muted);
}

.detail-loading {
  padding: 48px 0;
  text-align: center;
  color: var(--text-faint);
  font-size: 13px;
}

.detail-body {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 20px;
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.detail-section {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.detail-label {
  font-size: 12px;
  color: var(--text-muted);
  font-weight: 500;
}

.detail-value {
  font-size: 14px;
  color: var(--text-primary);
}

.detail-footer {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  padding: 12px 20px;
  border-top: 1px solid var(--border);
  flex-shrink: 0;
}

.btn-save {
  padding: 8px 16px;
  font-size: 14px;
  color: var(--on-accent);
  background: var(--accent);
  border: none;
  border-radius: 6px;
  cursor: pointer;
  transition: background 0.2s;
}

.btn-save:hover {
  background: var(--accent-strong);
}

.btn-save:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.btn-delete {
  padding: 8px 16px;
  font-size: 14px;
  color: #ffffff;
  background: #ef4444;
  border: none;
  border-radius: 6px;
  cursor: pointer;
  transition: background 0.2s;
}

.btn-delete:hover {
  background: #dc2626;
}

.confirm-mask {
  z-index: 3000;
}

.confirm-dialog {
  width: 360px;
  max-width: calc(100vw - 32px);
  background: var(--bg-card);
  border-radius: 10px;
  box-shadow: var(--shadow-modal);
  padding: 20px;
  animation: dialogPop 0.18s ease-out;
}

.confirm-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
  margin-bottom: 8px;
}

.confirm-text {
  font-size: 14px;
  color: var(--text-regular);
  line-height: 1.6;
  margin-bottom: 16px;
}

.confirm-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}

.confirm-btn {
  padding: 7px 14px;
  font-size: 13px;
  border-radius: 6px;
  cursor: pointer;
  transition: background 0.15s;
}

.confirm-btn.cancel {
  color: var(--text-secondary);
  background: var(--bg-card);
  border: 1px solid var(--border-strong);
}

.confirm-btn.cancel:hover {
  background: var(--bg-muted);
}

.confirm-btn.danger {
  color: #ffffff;
  background: #ef4444;
  border: none;
}

.confirm-btn.danger:hover {
  background: #dc2626;
}

.form-input,
.form-textarea {
  width: 100%;
  box-sizing: border-box;
  padding: 8px 10px;
  font-size: 14px;
  color: var(--text-primary);
  background: var(--bg-card);
  border: 1px solid var(--border-strong);
  border-radius: 6px;
  outline: none;
  transition: border-color 0.15s, box-shadow 0.15s;
  font-family: inherit;
}

.form-input:focus,
.form-textarea:focus {
  border-color: var(--accent);
  box-shadow: var(--ring-accent);
}

.form-textarea {
  resize: vertical;
  min-height: 90px;
}

.dialog-footer {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  padding: 12px 20px 16px;
  border-top: 1px solid var(--border);
  flex-shrink: 0;
}

.btn {
  padding: 7px 16px;
  font-size: 13px;
  border: none;
  border-radius: 6px;
  cursor: pointer;
  transition: background 0.15s;
}

.btn.cancel {
  color: var(--text-secondary);
  background: var(--bg-muted);
}

.btn.cancel:hover:not(:disabled) {
  background: var(--border);
}

.btn.primary {
  color: var(--on-accent);
  background: var(--accent);
}

.btn.primary:hover:not(:disabled) {
  background: var(--accent-strong);
}

.btn:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

/* ========== 批量操作样式 ========== */

/* 批量操作工具栏 */
.batch-bar {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 10px 16px;
  background: var(--accent-soft);
  border: 1px solid var(--accent-soft-border);
  border-radius: 8px;
}

.batch-count {
  font-size: 13px;
  color: var(--accent-text);
}

.batch-count strong {
  font-size: 15px;
  color: var(--accent-text);
}

.batch-actions {
  display: flex;
  gap: 8px;
  margin-left: auto;
}

.batch-btn {
  padding: 6px 12px;
  font-size: 13px;
  color: var(--accent-text);
  background: var(--bg-card);
  border: 1px solid var(--accent-soft-border);
  border-radius: 6px;
  cursor: pointer;
  transition: all 0.15s;
}

.batch-btn:hover {
  background: var(--accent-soft-strong);
  border-color: var(--accent-border-strong);
}

.batch-btn.danger {
  color: var(--error-text-strong);
  border-color: var(--error-soft-border);
}

.batch-btn.danger:hover {
  background: var(--error-soft-strong);
  border-color: var(--error-border-strong);
}

.batch-btn.ghost {
  color: var(--text-muted);
  background: transparent;
  border-color: var(--border-strong);
}

.batch-btn.ghost:hover {
  background: var(--bg-muted);
}

/* 卡片复选框 */
.card-checkbox {
  position: absolute;
  top: 8px;
  right: 8px;
  opacity: 0;
  transition: opacity 0.15s;
  cursor: pointer;
}

.card:hover .card-checkbox,
.card-selected .card-checkbox {
  opacity: 1;
}

.card-checkbox input {
  cursor: pointer;
  width: 14px;
  height: 14px;
}

.card.card-selected {
  border-color: var(--accent);
  box-shadow: 0 0 0 2px rgba(59, 130, 246, 0.2);
  background: var(--accent-soft);
}

.card {
  position: relative;
}

/* 批量操作弹框 */
.batch-op-dialog {
  width: 360px;
  max-width: calc(100vw - 32px);
  background: var(--bg-card);
  border-radius: 10px;
  box-shadow: var(--shadow-modal);
  padding: 20px;
  animation: dialogPop 0.18s ease-out;
}

.batch-op-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
  margin-bottom: 4px;
}

.batch-op-subtitle {
  font-size: 13px;
  color: var(--text-muted);
  margin-bottom: 16px;
}

.batch-op-body {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.batch-op-label {
  font-size: 13px;
  color: var(--text-regular);
  font-weight: 500;
  margin-bottom: 4px;
}

.batch-op-select {
  width: 100%;
}

.batch-op-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 20px;
}
</style>
