<script setup>
import { ref, reactive, computed, watch, onMounted, onBeforeUnmount } from 'vue'
import { createCrudApi } from '../api/crud'
import { historyApi } from '../api/history'
import { batchApi } from '../api/batch'
import PrioritySelect from '../components/PrioritySelect.vue'
import TagMultiSelect from '../components/TagMultiSelect.vue'
import DatePicker from '../components/DatePicker.vue'

const statusApi = createCrudApi('/ptStatus')
const priorityApi = createCrudApi('/prioritys')
const tagApi = createCrudApi('/tags')

const historyTasks = ref([])
const total = ref(0)
const statuses = ref([])
const priorities = ref([])
const tags = ref([])
const loading = ref(false)
const message = ref('')

// 筛选条件
const keyword = ref('')
const keywordEffective = ref('')
let kwTimer = null
watch(keyword, (v) => {
  if (kwTimer) clearTimeout(kwTimer)
  kwTimer = setTimeout(() => {
    keywordEffective.value = (v || '').trim().toLowerCase()
  }, 300)
})

const filters = reactive({
  priorityId: '',
  tagId: '',
  deadlineFilter: '',
  archivedStart: '',
  archivedEnd: '',
})

const statusNameMap = computed(() => {
  const map = {}
  statuses.value.forEach((s) => { map[s.ptStatusId] = s.ptStatusName })
  return map
})

// 已归档状态不计入可恢复的目标状态
const ARCHIVED_STATUS_ID = 'status_archived'
// 可恢复的目标状态：列表接口已过滤软删除项，这里再排除归档/历史状态，避免恢复后立即被再次归档
const restoreTargetStatuses = computed(() =>
  statuses.value.filter((s) => s.ptStatusId !== ARCHIVED_STATUS_ID && s.isHistory !== 1),
)
const priorityNameMap = computed(() => {
  const map = {}
  priorities.value.forEach((p) => { map[p.priorityId] = p.priorityName })
  return map
})
const tagNameMap = computed(() => {
  const map = {}
  tags.value.forEach((t) => { map[t.tagId] = t.tagName })
  return map
})

// 任务标签以逗号分隔的标签id存储
function tagIdsOf(task) {
  return (task?.tagId || '')
    .split(',')
    .map((id) => id.trim())
    .filter(Boolean)
}

function tagNamesOf(task) {
  return tagIdsOf(task)
    .map((id) => tagNameMap.value[id])
    .filter(Boolean)
}

// 优先级颜色：与看板、优先级管理页保持一致（排序值越小越红，越大越绿）
const priorityStyleMap = computed(() => {
  const list = priorities.value.filter(
    (p) => p.priorityOrder !== null && p.priorityOrder !== undefined && p.priorityOrder !== '',
  )
  const nums = list.map((p) => Number(p.priorityOrder)).filter((n) => Number.isFinite(n))
  const map = {}
  if (!nums.length) return map
  const min = Math.min(...nums)
  const max = Math.max(...nums)
  list.forEach((p) => {
    const current = Number(p.priorityOrder)
    if (!Number.isFinite(current)) return
    const ratio = max === min ? 1 : (current - min) / (max - min)
    const hue = Math.round(ratio * 120)
    map[p.priorityId] = {
      color: `hsl(${hue}, 72%, 45%)`,
      background: `hsl(${hue}, 80%, 94%)`,
    }
  })
  return map
})

function showMessage(text) {
  message.value = text
  window.setTimeout(() => { if (message.value === text) message.value = '' }, 2000)
}

async function loadData() {
  loading.value = true
  try {
    const result = await historyApi.list({
      keyword: keywordEffective.value,
      priorityId: filters.priorityId,
      tagId: filters.tagId,
      deadlineFilter: filters.deadlineFilter,
      archivedStart: filters.archivedStart,
      archivedEnd: filters.archivedEnd,
      page: currentPage.value,
      size: pageSize.value,
    })
    historyTasks.value = result.records || []
    total.value = result.total || 0
    selectedIds.value = []
    // 数据量减少时修正页码，回退后由 currentPage 监听重新加载
    if (currentPage.value > totalPages.value) {
      currentPage.value = totalPages.value
    }
  } catch (e) {
    showMessage(`加载失败：${e.message}`)
  } finally {
    loading.value = false
  }
}

async function loadDictionaries() {
  try {
    const [statusList, priorityList, tagList] = await Promise.all([
      statusApi.list(),
      priorityApi.list(),
      tagApi.list(),
    ])
    statuses.value = [...(statusList || [])].sort((a, b) => (a.ptStatusOrder ?? 0) - (b.ptStatusOrder ?? 0))
    priorities.value = priorityList || []
    tags.value = tagList || []
  } catch (e) {
    showMessage(`加载失败：${e.message}`)
  }
}

function resetFilters() {
  keyword.value = ''
  keywordEffective.value = ''
  filters.priorityId = ''
  filters.tagId = ''
  filters.deadlineFilter = ''
  filters.archivedStart = ''
  filters.archivedEnd = ''
  currentPage.value = 1
}

const hasFilter = computed(
  () =>
    !!keywordEffective.value ||
    !!filters.priorityId ||
    !!filters.tagId ||
    !!filters.deadlineFilter ||
    !!filters.archivedStart ||
    !!filters.archivedEnd,
)

// 分页
const pageSizeOptions = [10, 20, 50]
const pageSize = ref(10)
const currentPage = ref(1)

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize.value)))

// 筛选条件或每页条数变化时回到第一页，页码变化由 currentPage 监听触发加载
watch(
  [
    keywordEffective,
    pageSize,
    () => filters.priorityId,
    () => filters.tagId,
    () => filters.deadlineFilter,
    () => filters.archivedStart,
    () => filters.archivedEnd,
  ],
  () => {
    if (currentPage.value === 1) loadData()
    else currentPage.value = 1
  },
)
watch(currentPage, () => loadData())

// 批量恢复：选择范围限定在当前页，筛选或翻页后自动清空
const selectedIds = ref([])
const selectedSet = computed(() => new Set(selectedIds.value))
const pageIds = computed(() => historyTasks.value.map((t) => t.ptId))
const allPageSelected = computed(
  () => pageIds.value.length > 0 && pageIds.value.every((id) => selectedSet.value.has(id)),
)
const somePageSelected = computed(() => pageIds.value.some((id) => selectedSet.value.has(id)))

function isSelected(id) {
  return selectedSet.value.has(id)
}

function toggleSelect(task) {
  selectedIds.value = selectedSet.value.has(task.ptId)
    ? selectedIds.value.filter((id) => id !== task.ptId)
    : [...selectedIds.value, task.ptId]
}

function toggleSelectPage() {
  selectedIds.value = allPageSelected.value
    ? selectedIds.value.filter((id) => !pageIds.value.includes(id))
    : [...new Set([...selectedIds.value, ...pageIds.value])]
}

function clearSelection() {
  selectedIds.value = []
}

const selectedTasks = computed(() => historyTasks.value.filter((t) => selectedSet.value.has(t.ptId)))

// 恢复弹框：单条与批量共用，恢复时选择目标状态
const restoreOpen = ref(false)
const restoreTasks = ref([])
const restoreStatusId = ref('')
const restoring = ref(false)

// 批量修改优先级/标签弹框
const batchEditOpen = ref(false)
const batchEditType = ref('') // 'priority' | 'tag'
const batchEditTarget = ref('')
const batchEditTagMode = ref('replace')
const batchEditing = ref(false)
const batchDeleteConfirmOpen = ref(false)

function openBatchEdit(type) {
  if (!selectedIds.value.length) return
  batchEditType.value = type
  batchEditTarget.value = ''
  batchEditTagMode.value = 'replace'
  batchEditOpen.value = true
}
function closeBatchEdit() {
  batchEditOpen.value = false
  batchEditType.value = ''
  batchEditTarget.value = ''
  batchEditTagMode.value = 'replace'
}
async function confirmBatchEdit() {
  if (!selectedIds.value.length || batchEditing.value) return
  const ids = [...selectedIds.value]
  batchEditing.value = true
  try {
    let ok = false
    const n = ids.length
    if (batchEditType.value === 'priority') {
      ok = await batchApi.updatePriority(ids, batchEditTarget.value || null)
    } else if (batchEditType.value === 'tag') {
      if (!batchEditTarget.value) { showMessage('请选择目标标签'); return }
      ok = await batchApi.updateTag(ids, batchEditTarget.value, batchEditTagMode.value)
    }
    if (!ok) throw new Error('后端返回失败')
    closeBatchEdit()
    clearSelection()
    showMessage(`已对 ${n} 个任务执行批量${batchEditType.value === 'priority' ? '修改优先级' : '修改标签'}`)
    await loadData()
  } catch (e) {
    showMessage(`批量操作失败：${e.message}`)
  } finally {
    batchEditing.value = false
  }
}
function askBatchDelete() {
  if (!selectedIds.value.length) return
  batchDeleteConfirmOpen.value = true
}
function cancelBatchDelete() {
  batchDeleteConfirmOpen.value = false
}
async function confirmBatchDelete() {
  const ids = [...selectedIds.value]
  const n = ids.length
  batchDeleteConfirmOpen.value = false
  try {
    const ok = await batchApi.delete(ids)
    if (!ok) throw new Error('后端返回失败')
    clearSelection()
    showMessage(`已删除 ${n} 个任务`)
    await loadData()
  } catch (e) {
    showMessage(`批量删除失败：${e.message}`)
  }
}

function openRestore(target) {
  const list = (Array.isArray(target) ? target : [target]).filter(Boolean)
  if (!list.length) return
  if (!restoreTargetStatuses.value.length) {
    showMessage('没有可恢复的目标状态，请先在设置中维护任务状态')
    return
  }
  restoreTasks.value = list
  restoreStatusId.value = restoreTargetStatuses.value[0].ptStatusId
  restoreOpen.value = true
}

function closeRestore() {
  restoreOpen.value = false
  restoreTasks.value = []
  restoreStatusId.value = ''
}

async function confirmRestore() {
  const ids = restoreTasks.value.map((t) => t.ptId)
  if (!ids.length || !restoreStatusId.value || restoring.value) return
  const count = ids.length
  const firstTitle = restoreTasks.value[0]?.title || '未命名任务'
  const targetName = statusNameMap.value[restoreStatusId.value] || '目标状态'
  restoring.value = true
  try {
    const ok = await historyApi.restore(ids, restoreStatusId.value)
    if (!ok) throw new Error('后端返回失败')
    closeRestore()
    closeDetail()
    clearSelection()
    showMessage(count > 1 ? `已恢复 ${count} 个任务到${targetName}` : `【${firstTitle}】已恢复到${targetName}`)
    await loadData()
  } catch (e) {
    showMessage(`恢复失败：${e.message}`)
  } finally {
    restoring.value = false
  }
}

// 选择依赖当前页与筛选结果，变化后清空，避免恢复不可见的任务
watch([keywordEffective, pageSize, currentPage, filters], clearSelection)


function formatDateTime(value) {
  if (!value) return '-'
  const d = new Date(value)
  if (isNaN(d.getTime())) return String(value)
  const pad = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`
}

function isOverdue(task) {
  if (!task?.deadlineTime) return false
  const time = new Date(task.deadlineTime).getTime()
  return !isNaN(time) && time < Date.now()
}

function truncate(text, max = 60) {
  if (!text) return ''
  return text.length > max ? text.slice(0, max) + '…' : text
}

// 归档时间展示：为空时用更新时间兜底
function archivedDisplay(t) {
  return t.archivedTime ? t.archivedTime : t.updatedTime
}

// 只读详情
const selectedTask = ref(null)
const maskDown = ref(false)

function openDetail(task) {
  selectedTask.value = task
}
function closeDetail() {
  selectedTask.value = null
}
function onMaskUp() {
  if (maskDown.value) closeDetail()
  maskDown.value = false
}

function onKeydown(e) {
  if (e.key !== 'Escape') return
  if (restoreOpen.value) closeRestore()
  else if (selectedTask.value) closeDetail()
}

onMounted(async () => {
  window.addEventListener('keydown', onKeydown)
  await loadDictionaries()
  await loadData()
})
onBeforeUnmount(() => {
  if (kwTimer) clearTimeout(kwTimer)
  window.removeEventListener('keydown', onKeydown)
})
</script>

<template>
  <div class="page">
    <header class="page-header">
      <h2 class="page-title">已归档任务</h2>
      <span v-if="message" class="page-message">{{ message }}</span>
      <span v-if="selectedIds.length" class="selection-tip">
        已选 {{ selectedIds.length }} 条
        <button type="button" class="link-btn" @click="openRestore(selectedTasks)">批量恢复</button>
        <button type="button" class="link-btn" @click="openBatchEdit('priority')">批量改优先级</button>
        <button type="button" class="link-btn" @click="openBatchEdit('tag')">批量改标签</button>
        <button type="button" class="link-btn danger" @click="askBatchDelete">批量删除</button>
        <button type="button" class="link-btn muted" @click="clearSelection">清空选择</button>
      </span>
      <span class="result-count" v-if="!loading">共 {{ total }} 条</span>
    </header>

    <section class="panel filter-panel">
      <div class="filter-row">
        <div class="filter-item keyword">
          <label class="filter-label">关键字</label>
          <input
            v-model="keyword"
            class="filter-input"
            type="text"
            placeholder="匹配任务标题或内容"
          />
        </div>
        <div class="filter-item inline">
          <label class="filter-label">优先级</label>
          <PrioritySelect
            v-model="filters.priorityId"
            :priorities="priorities"
            input-id="history-filter-priority"
            placeholder="全部优先级"
          />
        </div>
        <div class="filter-item inline">
          <label class="filter-label">标签</label>
          <TagMultiSelect
            v-model="filters.tagId"
            :tags="tags"
            :allow-create="false"
            input-id="history-filter-tag"
            placeholder="全部标签"
            @created="tags = $event"
          />
        </div>
        <div class="filter-item inline">
          <label class="filter-label">截止日期</label>
          <select id="history-filter-deadline" v-model="filters.deadlineFilter" class="filter-input">
            <option value="">全部</option>
            <option value="today">今日到期</option>
            <option value="overdue">已逾期</option>
            <option value="next7days">未来 7 天</option>
          </select>
        </div>
        <div class="filter-item date-range">
          <label class="filter-label">归档时间</label>
          <div class="date-range-inputs">
            <DatePicker v-model="filters.archivedStart" input-class="filter-input" placeholder="开始日期" />
            <span class="date-sep">至</span>
            <DatePicker v-model="filters.archivedEnd" input-class="filter-input" placeholder="结束日期" />
          </div>
        </div>
        <div class="filter-item actions">
          <button type="button" class="btn ghost" @click="resetFilters">重置</button>
          <button type="button" class="btn primary" @click="loadData">刷新</button>
        </div>
      </div>
    </section>

    <section class="panel">
      <div v-if="loading" class="empty">加载中…</div>
      <div v-else-if="!historyTasks.length" class="empty">
        {{ hasFilter ? '暂无符合条件的历史任务' : '暂无历史任务，任务流转到历史状态后会出现在这里' }}
      </div>
      <div v-else class="table-wrap">
        <table class="table">
          <thead>
            <tr>
              <th class="select-col">
                <input
                  type="checkbox"
                  :checked="allPageSelected"
                  :indeterminate.prop="somePageSelected && !allPageSelected"
                  :disabled="!pageIds.length"
                  aria-label="全选本页任务"
                  @change="toggleSelectPage"
                />
              </th>
              <th>任务标题</th>
              <th>内容摘要</th>
              <th>状态</th>
              <th>优先级</th>
              <th>标签</th>
              <th>截止时间</th>
              <th>归档时间</th>
              <th>创建时间</th>
              <th class="ops-col">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr
              v-for="task in historyTasks"
              :key="task.ptId"
              class="task-row"
              @click="openDetail(task)"
            >
              <td class="select-col" @click.stop>
                <input
                  type="checkbox"
                  :checked="isSelected(task.ptId)"
                  aria-label="选择任务"
                  @change="toggleSelect(task)"
                />
              </td>
              <td class="title-cell">{{ task.title || '未命名任务' }}</td>
              <td class="content-cell">{{ truncate(task.content) }}</td>
              <td>{{ statusNameMap[task.ptStatusId] || '未设置' }}</td>
              <td>
                <span
                  v-if="task.priorityId && priorityNameMap[task.priorityId]"
                  class="chip priority"
                  :style="priorityStyleMap[task.priorityId]"
                >
                  {{ priorityNameMap[task.priorityId] }}
                </span>
                <span v-else class="muted">未设置</span>
              </td>
              <td>
                <div v-if="tagNamesOf(task).length" class="tag-list">
                  <span v-for="name in tagNamesOf(task)" :key="name" class="chip tag">{{ name }}</span>
                </div>
                <span v-else class="muted">未设置</span>
              </td>
              <td class="nowrap">
                <template v-if="task.deadlineTime">
                  <span :class="{ 'deadline-overdue': isOverdue(task) }">{{ formatDateTime(task.deadlineTime) }}</span>
                  <span v-if="isOverdue(task)" class="overdue-tag">已逾期</span>
                </template>
                <span v-else class="muted">未设置</span>
              </td>
              <td class="nowrap">
                {{ formatDateTime(archivedDisplay(task)) }}
                <span v-if="!task.archivedTime" class="muted note">（更新时间兜底）</span>
              </td>
              <td class="muted nowrap">{{ formatDateTime(task.createdTme) }}</td>
              <td class="ops-col" @click.stop>
                <button type="button" class="link-btn" @click="openRestore(task)">恢复</button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <div v-if="!loading && total > 0" class="pagination">
        <div class="page-size">
          <span>每页</span>
          <select v-model.number="pageSize" class="page-size-select">
            <option v-for="size in pageSizeOptions" :key="size" :value="size">{{ size }}</option>
          </select>
          <span>条</span>
        </div>
        <div class="page-nav">
          <button type="button" class="btn ghost" :disabled="currentPage <= 1" @click="currentPage--">
            上一页
          </button>
          <span class="page-info">{{ currentPage }} / {{ totalPages }}</span>
          <button
            type="button"
            class="btn ghost"
            :disabled="currentPage >= totalPages"
            @click="currentPage++"
          >
            下一页
          </button>
        </div>
      </div>
    </section>

    <Teleport to="body">
      <div
        v-if="selectedTask"
        class="modal-mask"
        @mousedown.self="maskDown = true"
        @mouseup.self="onMaskUp"
      >
        <div class="detail-dialog" role="dialog" aria-modal="true" aria-label="历史任务详情" @mousedown="maskDown = false">
          <header class="detail-header">
            <h3 class="detail-title">历史任务详情</h3>
            <button type="button" class="detail-close" @click="closeDetail" aria-label="关闭">×</button>
          </header>
          <div class="detail-body">
            <section class="detail-section">
              <div class="detail-label">任务标题</div>
              <div class="detail-value">{{ selectedTask.title || '未命名任务' }}</div>
            </section>
            <section class="detail-section">
              <div class="detail-label">任务内容</div>
              <div class="detail-value content">{{ selectedTask.content || '-' }}</div>
            </section>
            <section class="detail-section">
              <div class="detail-label">状态</div>
              <div class="detail-value">{{ statusNameMap[selectedTask.ptStatusId] || '未设置' }}</div>
            </section>
            <section class="detail-section">
              <div class="detail-label">优先级</div>
              <div class="detail-value">
                <span
                  v-if="selectedTask.priorityId && priorityNameMap[selectedTask.priorityId]"
                  class="chip priority"
                  :style="priorityStyleMap[selectedTask.priorityId]"
                >
                  {{ priorityNameMap[selectedTask.priorityId] }}
                </span>
                <span v-else>未设置</span>
              </div>
            </section>
            <section class="detail-section">
              <div class="detail-label">标签</div>
              <div class="detail-value">
                <div v-if="tagNamesOf(selectedTask).length" class="tag-list">
                  <span v-for="name in tagNamesOf(selectedTask)" :key="name" class="chip tag">{{ name }}</span>
                </div>
                <span v-else>未设置</span>
              </div>
            </section>
            <section class="detail-section">
              <div class="detail-label">截止时间</div>
              <div class="detail-value">
                <template v-if="selectedTask.deadlineTime">
                  <span :class="{ 'deadline-overdue': isOverdue(selectedTask) }">{{ formatDateTime(selectedTask.deadlineTime) }}</span>
                  <span v-if="isOverdue(selectedTask)" class="overdue-tag">已逾期</span>
                </template>
                <span v-else>未设置</span>
              </div>
            </section>
            <section class="detail-section">
              <div class="detail-label">创建时间</div>
              <div class="detail-value">{{ formatDateTime(selectedTask.createdTme) }}</div>
            </section>
            <section class="detail-section">
              <div class="detail-label">更新时间</div>
              <div class="detail-value">{{ formatDateTime(selectedTask.updatedTime) }}</div>
            </section>
            <section class="detail-section">
              <div class="detail-label">归档时间</div>
              <div class="detail-value">
                {{ formatDateTime(archivedDisplay(selectedTask)) }}
                <span v-if="!selectedTask.archivedTime" class="muted note">（更新时间兜底）</span>
              </div>
            </section>
          </div>
          <footer class="detail-footer">
            <button type="button" class="btn ghost" @click="openRestore(selectedTask)">恢复</button>
            <button type="button" class="btn primary" @click="closeDetail">关闭</button>
          </footer>
        </div>
      </div>

      <div v-if="restoreOpen" class="modal-mask restore-mask" @click.self="closeRestore">
        <div class="restore-dialog" role="dialog" aria-modal="true" aria-label="恢复任务">
          <div class="restore-title">恢复任务</div>
          <div class="restore-text">
            将
            <strong>{{ restoreTasks.length > 1 ? `${restoreTasks.length} 个任务` : `「${restoreTasks[0]?.title || '未命名任务'}」` }}</strong>
            恢复到以下状态，恢复后将重新出现在任务看板。
          </div>
          <label class="restore-label" for="restore-status">目标状态</label>
          <select id="restore-status" v-model="restoreStatusId" class="filter-input restore-select">
            <option v-for="status in restoreTargetStatuses" :key="status.ptStatusId" :value="status.ptStatusId">
              {{ status.ptStatusName }}
            </option>
          </select>
          <div class="restore-actions">
            <button type="button" class="btn ghost" :disabled="restoring" @click="closeRestore">取消</button>
            <button
              type="button"
              class="btn primary"
              :disabled="restoring || !restoreStatusId"
              @click="confirmRestore"
            >
              {{ restoring ? '恢复中…' : '确定恢复' }}
            </button>
          </div>
        </div>
      </div>

      <!-- 批量修改优先级/标签弹框 -->
      <div v-if="batchEditOpen" class="modal-mask restore-mask" @click.self="closeBatchEdit">
        <div class="restore-dialog" role="dialog" aria-modal="true" aria-label="批量修改">
          <div class="restore-title">
            {{ batchEditType === 'priority' ? '批量修改优先级' : '批量修改标签' }}
          </div>
          <div class="restore-text">已选择 {{ selectedIds.length }} 个任务</div>

          <template v-if="batchEditType === 'priority'">
            <label class="restore-label">目标优先级</label>
            <select v-model="batchEditTarget" class="filter-input restore-select">
              <option value="">（清除优先级）</option>
              <option v-for="p in priorities" :key="p.priorityId" :value="p.priorityId">{{ p.priorityName }}</option>
            </select>
          </template>

          <template v-if="batchEditType === 'tag'">
            <label class="restore-label">目标标签</label>
            <select v-model="batchEditTarget" class="filter-input restore-select">
              <option value="">请选择标签</option>
              <option v-for="t in tags" :key="t.tagId" :value="t.tagId">{{ t.tagName }}</option>
            </select>
            <label class="restore-label">操作方式</label>
            <select v-model="batchEditTagMode" class="filter-input restore-select">
              <option value="replace">替换现有标签</option>
              <option value="append">追加到现有标签</option>
              <option value="remove">从现有标签中移除</option>
            </select>
          </template>

          <div class="restore-actions">
            <button type="button" class="btn ghost" :disabled="batchEditing" @click="closeBatchEdit">取消</button>
            <button type="button" class="btn primary" :disabled="batchEditing" @click="confirmBatchEdit">
              {{ batchEditing ? '处理中…' : '确定' }}
            </button>
          </div>
        </div>
      </div>

      <!-- 批量删除确认弹框 -->
      <div v-if="batchDeleteConfirmOpen" class="modal-mask restore-mask" @click.self="cancelBatchDelete">
        <div class="restore-dialog" role="alertdialog" aria-modal="true" aria-label="批量删除确认">
          <div class="restore-title">批量删除任务</div>
          <div class="restore-text">
            确定删除选中的 <strong>{{ selectedIds.length }}</strong> 个任务吗？删除后不可恢复。
          </div>
          <div class="restore-actions">
            <button type="button" class="btn ghost" @click="cancelBatchDelete">取消</button>
            <button type="button" class="btn danger" @click="confirmBatchDelete">确定删除</button>
          </div>
        </div>
      </div>
    </Teleport>
  </div>
</template>

<style scoped>
.page {
  padding: 24px;
  display: flex;
  flex-direction: column;
  gap: 16px;
  height: 100%;
  box-sizing: border-box;
  overflow-y: auto;
}

.page-header {
  display: flex;
  align-items: center;
  gap: 12px;
}

.page-title {
  margin: 0;
  font-size: 20px;
  color: var(--text-primary);
}

.page-message {
  font-size: 13px;
  color: var(--accent);
}

.selection-tip {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 13px;
  color: var(--text-regular);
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

.link-btn.muted {
  color: var(--text-muted);
}

.link-btn.danger {
  color: var(--error-text);
}

.link-btn.danger:hover {
  color: var(--error-text-strong);
  text-decoration: underline;
}

.result-count {
  margin-left: auto;
  font-size: 13px;
  color: var(--text-muted);
}

.panel {
  background: var(--bg-card);
  border-radius: 8px;
  padding: 20px;
  box-shadow: var(--shadow-panel);
}

.filter-row {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 16px;
}

.filter-item {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

/* 与任务看板筛选框一致：标签与控件同行、固定宽度 */
.filter-item.inline {
  flex-direction: row;
  align-items: center;
  gap: 8px;
  width: 240px;
}

.filter-item.inline .filter-label {
  flex-shrink: 0;
}

.filter-item.inline :deep(.priority-select),
.filter-item.inline :deep(.tag-select-trigger) {
  flex: 1;
  min-width: 0;
}

.filter-item.inline .filter-input {
  flex: 1;
  min-width: 0;
}

.filter-item.keyword {
  min-width: 240px;
}

.filter-item.date-range {
  min-width: 320px;
}

.filter-label {
  font-size: 13px;
  color: var(--text-regular);
}

.filter-input {
  height: 34px;
  padding: 0 10px;
  font-size: 14px;
  color: var(--text-primary);
  border: 1px solid var(--border-strong);
  border-radius: 6px;
  outline: none;
  box-sizing: border-box;
  background: var(--bg-card);
}

.filter-input:focus {
  border-color: var(--accent);
}

.date-range-inputs {
  display: flex;
  align-items: center;
  gap: 6px;
}

.date-range-inputs .filter-input {
  flex: 1;
  min-width: 0;
}

.date-sep {
  font-size: 13px;
  color: var(--text-muted);
}

.filter-item.actions {
  flex-direction: row;
  align-items: flex-end;
  gap: 8px;
  margin-left: auto;
}

.btn {
  height: 34px;
  padding: 0 16px;
  font-size: 14px;
  border: 1px solid var(--border-strong);
  border-radius: 6px;
  background: var(--bg-card);
  color: var(--text-secondary);
  cursor: pointer;
  transition: all 0.2s;
}

.btn:hover {
  border-color: var(--border-stronger);
  background: var(--bg-subtle);
}

.btn.primary {
  background: var(--accent);
  border-color: var(--accent);
  color: var(--on-accent);
}

.btn.primary:hover {
  background: var(--accent-strong);
  border-color: var(--accent-strong);
}

.btn.danger {
  background: var(--danger);
  border-color: var(--danger);
  color: var(--on-accent);
}

.btn.danger:hover {
  background: var(--danger-strong);
  border-color: var(--danger-strong);
}

.btn.ghost {
  color: var(--text-muted);
}

.btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.pagination {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
  margin-top: 16px;
}

.page-size {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: var(--text-muted);
}

.page-size-select {
  height: 30px;
  padding: 0 6px;
  font-size: 13px;
  color: var(--text-primary);
  border: 1px solid var(--border-strong);
  border-radius: 6px;
  outline: none;
  background: var(--bg-card);
  box-sizing: border-box;
}

.page-size-select:focus {
  border-color: var(--accent);
}

.page-nav {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-left: auto;
}

.page-info {
  font-size: 13px;
  color: var(--text-muted);
}

.table-wrap {
  overflow-x: auto;
}

.table {
  width: 100%;
  min-width: 1120px;
  border-collapse: collapse;
  font-size: 14px;
}

.table th,
.table td {
  padding: 10px 12px;
  text-align: left;
  border-bottom: 1px solid var(--border-weak);
  vertical-align: top;
}

.table th {
  background: var(--bg-subtle);
  color: var(--text-regular);
  font-weight: 600;
  white-space: nowrap;
}

.task-row {
  cursor: pointer;
  transition: background 0.15s;
}

.task-row:hover {
  background: var(--bg-subtle);
}

.title-cell {
  font-weight: 600;
  color: var(--text-primary);
  white-space: nowrap;
}

.select-col {
  width: 36px;
  padding-right: 0;
  text-align: center;
}

.select-col input {
  cursor: pointer;
}

.ops-col {
  white-space: nowrap;
  width: 1%;
}

.content-cell {
  max-width: 320px;
  color: var(--text-regular);
}

.muted {
  color: var(--text-faint);
}

.nowrap {
  white-space: nowrap;
}

.note {
  font-size: 12px;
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

.deadline-overdue {
  color: var(--error-text);
}

.chip {
  display: inline-block;
  padding: 2px 10px;
  font-size: 12px;
  border-radius: 999px;
  white-space: nowrap;
}

.chip.priority {
  font-weight: 500;
}

.tag-list {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.chip.tag {
  padding: 1px 8px;
  line-height: 18px;
  color: var(--accent-text);
  background: var(--bg-card);
  border: 1px solid currentColor;
  border-radius: 999px;
}

.empty {
  text-align: center;
  color: var(--text-faint);
  padding: 32px 0;
  font-size: 14px;
}

/* 只读详情弹框 */
.modal-mask {
  position: fixed;
  inset: 0;
  background: var(--mask);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 2000;
}

.detail-dialog {
  width: 560px;
  max-width: calc(100vw - 40px);
  max-height: calc(100vh - 80px);
  display: flex;
  flex-direction: column;
  background: var(--bg-card);
  border-radius: 10px;
  box-shadow: var(--shadow-modal);
  overflow: hidden;
}

.detail-header {
  display: flex;
  align-items: center;
  padding: 16px 20px;
  border-bottom: 1px solid var(--border-weak);
}

.detail-title {
  margin: 0;
  font-size: 16px;
  color: var(--text-primary);
}

.detail-close {
  margin-left: auto;
  border: none;
  background: none;
  font-size: 22px;
  line-height: 1;
  color: var(--text-faint);
  cursor: pointer;
}

.detail-close:hover {
  color: var(--text-secondary);
}

.detail-body {
  padding: 16px 20px;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.detail-section {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.detail-label {
  font-size: 12px;
  color: var(--text-muted);
}

.detail-value {
  font-size: 14px;
  color: var(--text-primary);
  word-break: break-word;
}

.detail-value.content {
  white-space: pre-wrap;
  line-height: 1.6;
  color: var(--text-secondary);
}

.detail-footer {
  padding: 14px 20px;
  border-top: 1px solid var(--border-weak);
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}

/* 恢复任务弹框 */
.restore-mask {
  z-index: 3000;
}

.restore-dialog {
  width: 400px;
  max-width: calc(100vw - 32px);
  padding: 20px;
  background: var(--bg-card);
  border-radius: 10px;
  box-shadow: var(--shadow-modal);
}

.restore-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
  margin-bottom: 8px;
}

.restore-text {
  font-size: 13px;
  color: var(--text-muted);
  line-height: 1.6;
  margin-bottom: 16px;
}

.restore-text strong {
  color: var(--text-primary);
  font-weight: 600;
}

.restore-label {
  display: block;
  font-size: 12px;
  color: var(--text-muted);
  margin-bottom: 6px;
}

.restore-select {
  width: 100%;
}

.restore-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 20px;
}
</style>
