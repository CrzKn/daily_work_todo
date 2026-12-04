<script setup>
import { ref, reactive, computed, watch, onMounted, onBeforeUnmount } from 'vue'
import { periodicApi } from '../api/periodic'
import { createCrudApi } from '../api/crud'
import PrioritySelect from '../components/PrioritySelect.vue'
import TagMultiSelect from '../components/TagMultiSelect.vue'

const priorityApi = createCrudApi('/prioritys')
const tagApi = createCrudApi('/tags')

const rules = ref([])
const total = ref(0)
const priorities = ref([])
const tags = ref([])
const loading = ref(false)
const message = ref('')

// 查询条件：关键字停止输入 300ms 后生效
const keyword = ref('')
const keywordEffective = ref('')
let keywordTimer = null
watch(keyword, (value) => {
  if (keywordTimer) clearTimeout(keywordTimer)
  keywordTimer = setTimeout(() => {
    keywordEffective.value = (value || '').trim()
  }, 300)
})
const filters = reactive({ enableStatus: '' })

// 启用状态筛选下拉：选项复用列表状态标签的胶囊样式
const STATUS_OPTIONS = [
  { value: '', label: '全部状态' },
  { value: '1', label: '启用中' },
  { value: '0', label: '已停用' },
]
const statusOpen = ref(false)
const statusTriggerRef = ref(null)
const statusPanelStyle = ref({})

function toggleStatus() {
  if (statusOpen.value) {
    statusOpen.value = false
    return
  }
  const trigger = statusTriggerRef.value
  if (trigger) {
    const rect = trigger.getBoundingClientRect()
    statusPanelStyle.value = {
      top: `${rect.bottom + 4}px`,
      left: `${rect.left}px`,
      minWidth: `${Math.max(rect.width, 120)}px`,
    }
  }
  statusOpen.value = true
}

function selectStatus(value) {
  filters.enableStatus = value
  statusOpen.value = false
}

function onScrollClose() {
  if (statusOpen.value) statusOpen.value = false
}

// 分页
const pageSizeOptions = [10, 20, 50]
const pageSize = ref(10)
const page = ref(1)
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize.value)))
const hasFilter = computed(() => !!keywordEffective.value || filters.enableStatus !== '')

const showForm = ref(false)
const editingId = ref('')
const submitting = ref(false)
// 弹框内的表单错误提示，避免校验失败信息被弹框遮挡
const formError = ref('')
const form = ref(defaultForm())

const deleteTarget = ref(null)
const formMaskDown = ref(false)

const WEEK_TEXT = ['一', '二', '三', '四', '五', '六', '日']

function pad(n) {
  return String(n).padStart(2, '0')
}

function todayDate() {
  const now = new Date()
  return new Date(now.getFullYear(), now.getMonth(), now.getDate())
}

function toDateStr(date) {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

function fromDateStr(value) {
  if (!value) return null
  const match = String(value).match(/^(\d{4})-(\d{2})-(\d{2})/)
  if (!match) return null
  return new Date(Number(match[1]), Number(match[2]) - 1, Number(match[3]))
}

function addDays(date, n) {
  return new Date(date.getFullYear(), date.getMonth(), date.getDate() + n)
}

function sameDay(a, b) {
  return a.getFullYear() === b.getFullYear() && a.getMonth() === b.getMonth() && a.getDate() === b.getDate()
}

function isoWeekday(date) {
  return date.getDay() === 0 ? 7 : date.getDay()
}

function nextMonthly(base, day) {
  let cursor = new Date(base.getFullYear(), base.getMonth(), 1)
  for (let i = 0; i < 24; i++) {
    const length = new Date(cursor.getFullYear(), cursor.getMonth() + 1, 0).getDate()
    if (day <= length) {
      const date = new Date(cursor.getFullYear(), cursor.getMonth(), day)
      if (date >= base) return date
    }
    cursor = new Date(cursor.getFullYear(), cursor.getMonth() + 1, 1)
  }
  return null
}

function calcNextPlanDate(rule) {
  const today = todayDate()
  let base = fromDateStr(rule.startDate) || today
  if (base < today) base = today
  let candidate = null
  if (rule.cycleType === 'DAILY') {
    candidate = base
  } else if (rule.cycleType === 'WEEKLY') {
    const weekday = Number(rule.weeklyDay)
    if (!weekday) return null
    candidate = addDays(base, (weekday - isoWeekday(base) + 7) % 7)
  } else if (rule.cycleType === 'MONTHLY') {
    const day = Number(rule.monthlyDay)
    if (!day) return null
    candidate = nextMonthly(base, day)
  }
  if (!candidate) return null
  if (sameDay(candidate, today) && rule.lastGenerateDate === toDateStr(today)) {
    if (rule.cycleType === 'DAILY') candidate = addDays(candidate, 1)
    else if (rule.cycleType === 'WEEKLY') candidate = addDays(candidate, 7)
    else candidate = nextMonthly(addDays(candidate, 1), Number(rule.monthlyDay))
  }
  return candidate
}

function cycleLabel(rule) {
  if (rule.cycleType === 'DAILY') return '每天'
  if (rule.cycleType === 'WEEKLY') return `每周${WEEK_TEXT[Number(rule.weeklyDay) - 1] || ''}`
  if (rule.cycleType === 'MONTHLY') return `每月 ${Number(rule.monthlyDay)} 日`
  return '—'
}

function formatDateOnly(value) {
  if (!value) return '—'
  if (typeof value === 'string') {
    const match = value.match(/^(\d{4})-(\d{2})-(\d{2})/)
    if (match) return `${match[1]}-${match[2]}-${match[3]}`
  }
  const date = new Date(value)
  if (isNaN(date.getTime())) return String(value)
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

function formatDate(value) {
  if (!value) return '—'
  const date = new Date(value)
  if (isNaN(date.getTime())) return String(value)
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`
}

function defaultForm() {
  const today = todayDate()
  return {
    title: '',
    content: '',
    priorityId: '',
    tagId: '',
    cycleType: 'DAILY',
    startDate: toDateStr(today),
    weeklyDay: isoWeekday(today),
    monthlyDay: today.getDate(),
  }
}

const formPreview = computed(() => {
  const rule = { ...form.value, enableStatus: 1 }
  const next = calcNextPlanDate(rule)
  return {
    cycle: cycleLabel(rule),
    next: next ? toDateStr(next) : '—',
  }
})

function showMessage(text) {
  message.value = text
  window.setTimeout(() => {
    if (message.value === text) message.value = ''
  }, 2200)
}

async function load() {
  loading.value = true
  try {
    const result = await periodicApi.page({
      keyword: keywordEffective.value,
      enableStatus: filters.enableStatus,
      page: page.value,
      size: pageSize.value,
    })
    rules.value = result.records || []
    total.value = result.total || 0
    // 数据量减少时修正页码，回退后由 page 监听重新加载
    if (page.value > totalPages.value) {
      page.value = totalPages.value
    }
  } catch (e) {
    showMessage(`加载失败：${e.message}`)
  } finally {
    loading.value = false
  }
}

function resetFilters() {
  keyword.value = ''
  keywordEffective.value = ''
  filters.enableStatus = ''
  page.value = 1
}

// 查询条件或每页条数变化时回到第一页，页码变化由 page 监听触发加载
watch([keywordEffective, pageSize, () => filters.enableStatus], () => {
  if (page.value === 1) load()
  else page.value = 1
})
watch(page, () => load())

function openCreate() {
  editingId.value = ''
  form.value = defaultForm()
  formError.value = ''
  showForm.value = true
}

function openEdit(rule) {
  editingId.value = rule.periodicTaskId
  formError.value = ''
  form.value = {
    title: rule.title || '',
    content: rule.content || '',
    priorityId: rule.priorityId || '',
    tagId: rule.tagId || '',
    cycleType: rule.cycleType || 'DAILY',
    startDate: formatDateOnly(rule.startDate),
    weeklyDay: rule.weeklyDay || isoWeekday(todayDate()),
    monthlyDay: rule.monthlyDay || todayDate().getDate(),
  }
  showForm.value = true
}

function closeForm() {
  showForm.value = false
  editingId.value = ''
  submitting.value = false
  formError.value = ''
  formMaskDown.value = false
}

function onFormMaskUp() {
  if (formMaskDown.value) closeForm()
  formMaskDown.value = false
}

async function submit() {
  if (submitting.value) return
  formError.value = ''
  const title = form.value.title.trim()
  const content = form.value.content.trim()
  if (!title) {
    formError.value = '请填写任务标题'
    return
  }
  if (!content) {
    formError.value = '请填写任务内容'
    return
  }
  if (!form.value.startDate) {
    formError.value = '请选择开始日期'
    return
  }
  if (form.value.cycleType === 'WEEKLY' && !form.value.weeklyDay) {
    formError.value = '请选择每周执行日'
    return
  }
  if (form.value.cycleType === 'MONTHLY') {
    const day = Number(form.value.monthlyDay)
    if (!Number.isInteger(day) || day < 1 || day > 31) {
      formError.value = '每月日期需为 1～31 的整数'
      return
    }
  }
  const payload = {
    title,
    content,
    priorityId: form.value.priorityId || null,
    tagId: form.value.tagId || null,
    cycleType: form.value.cycleType,
    startDate: form.value.startDate,
    weeklyDay: form.value.cycleType === 'WEEKLY' ? Number(form.value.weeklyDay) : null,
    monthlyDay: form.value.cycleType === 'MONTHLY' ? Number(form.value.monthlyDay) : null,
  }
  submitting.value = true
  try {
    const ok = editingId.value
      ? await periodicApi.update({ ...payload, periodicTaskId: editingId.value })
      : await periodicApi.save(payload)
    if (!ok) throw new Error('后端返回失败')
    showMessage(editingId.value ? '规则已保存' : '规则已创建')
    closeForm()
    await load()
  } catch (e) {
    formError.value = `保存失败：${e.message}`
  } finally {
    submitting.value = false
  }
}

async function toggleEnable(rule) {
  const enable = rule.enableStatus === 1 ? 0 : 1
  try {
    const ok = await periodicApi.setEnable(rule.periodicTaskId, enable)
    if (!ok) throw new Error('后端返回失败')
    showMessage(enable === 1 ? '已启用' : '已停用')
    await load()
  } catch (e) {
    showMessage(`操作失败：${e.message}`)
  }
}

function isFailed(rule) {
  return !!rule.lastFailDate
}

async function immediateGenerate(rule) {
  try {
    const count = await periodicApi.generateFor(rule.periodicTaskId)
    showMessage(count > 0 ? `已补生成 ${count} 个任务` : '没有待补生成的任务')
    await load()
  } catch (e) {
    showMessage(`生成失败：${e.message}`)
  }
}

async function retry(rule) {
  try {
    const ok = await periodicApi.retry(rule.periodicTaskId)
    if (!ok) throw new Error('本期任务仍生成失败')
    showMessage('已重新生成本期任务')
    await load()
  } catch (e) {
    showMessage(`重试失败：${e.message}`)
  }
}

function askDelete(rule) {
  deleteTarget.value = rule
}

function cancelDelete() {
  deleteTarget.value = null
}

async function confirmDelete() {
  const rule = deleteTarget.value
  deleteTarget.value = null
  if (!rule) return
  try {
    const ok = await periodicApi.remove(rule.periodicTaskId)
    if (!ok) throw new Error('后端返回失败')
    showMessage('规则已删除')
    await load()
  } catch (e) {
    showMessage(`删除失败：${e.message}`)
  }
}

function onKeydown(e) {
  if (e.key !== 'Escape') return
  if (statusOpen.value) statusOpen.value = false
  else if (deleteTarget.value) cancelDelete()
  else if (showForm.value) closeForm()
}

onMounted(async () => {
  window.addEventListener('keydown', onKeydown)
  window.addEventListener('scroll', onScrollClose, true)
  try {
    const [priorityList, tagList] = await Promise.all([priorityApi.list(), tagApi.list()])
    priorities.value = priorityList
    tags.value = tagList
  } catch (e) {
    showMessage(`基础数据加载失败：${e.message}`)
  }
  try {
    // 进入周期任务页时检查并生成当天到期的任务，失败不阻塞列表展示
    await periodicApi.generate()
  } catch (e) {
    // 生成失败由列表标记失败并允许重试
  }
  await load()
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKeydown)
  window.removeEventListener('scroll', onScrollClose, true)
  if (keywordTimer) clearTimeout(keywordTimer)
})
</script>

<template>
  <div class="periodic">
    <header class="page-header">
      <h2 class="page-title">周期任务</h2>
      <span v-if="message" class="page-message">{{ message }}</span>
      <button type="button" class="btn-new" @click="openCreate">+ 新建周期任务</button>
    </header>

    <div class="filter-bar">
      <div class="filter-item">
        <span class="filter-label">关键字</span>
        <input v-model="keyword" class="filter-input" type="text" placeholder="搜索规则标题或内容" />
      </div>
      <div class="filter-item">
        <span class="filter-label">启用状态</span>
        <div class="status-select" :class="{ open: statusOpen }">
          <button
            ref="statusTriggerRef"
            type="button"
            class="status-trigger"
            aria-haspopup="listbox"
            :aria-expanded="statusOpen"
            @click="toggleStatus"
          >
            <span v-if="filters.enableStatus === '1'" class="status-pill">启用中</span>
            <span v-else-if="filters.enableStatus === '0'" class="status-pill off">已停用</span>
            <span v-else class="status-trigger-text">全部状态</span>
            <span class="status-arrow" aria-hidden="true"></span>
          </button>

          <Teleport to="body">
            <div v-if="statusOpen" class="status-backdrop" @mousedown="statusOpen = false"></div>
            <div v-if="statusOpen" class="status-panel" role="listbox" :style="statusPanelStyle">
              <button
                v-for="opt in STATUS_OPTIONS"
                :key="opt.value"
                type="button"
                class="status-option"
                :class="{ active: filters.enableStatus === opt.value }"
                @click="selectStatus(opt.value)"
              >
                <span v-if="opt.value === '1'" class="status-pill">启用中</span>
                <span v-else-if="opt.value === '0'" class="status-pill off">已停用</span>
                <span v-else class="status-option-text">全部状态</span>
              </button>
            </div>
          </Teleport>
        </div>
      </div>
      <div class="filter-actions">
        <button type="button" class="filter-btn" @click="resetFilters">重置</button>
        <button type="button" class="filter-btn primary" @click="load">刷新</button>
      </div>
      <span class="filter-tip">共 {{ total }} 条</span>
    </div>

    <div class="table-wrap">
      <table class="rule-table">
        <thead>
          <tr>
            <th>任务标题</th>
            <th>周期规则</th>
            <th>开始日期</th>
            <th>下次计划</th>
            <th>待补生成</th>
            <th>状态</th>
            <th>创建时间</th>
            <th class="ops-col">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="rule in rules" :key="rule.periodicTaskId">
            <td>
              <div class="rule-title">{{ rule.title || '未命名任务' }}</div>
              <div v-if="isFailed(rule)" class="fail-hint">
                {{ formatDateOnly(rule.lastFailDate) }} 生成失败
                <button type="button" class="link-btn" @click="retry(rule)">重试</button>
              </div>
            </td>
            <td>{{ cycleLabel(rule) }}</td>
            <td>{{ formatDateOnly(rule.startDate) }}</td>
            <td>{{ rule.enableStatus === 1 ? formatDateOnly(rule.nextPlanDate) : '—' }}</td>
            <td>
              <template v-if="rule.enableStatus === 1 && rule.pendingCount > 0">
                <span class="pending-count">{{ rule.pendingCount }} 期</span>
                <button type="button" class="link-btn" @click="immediateGenerate(rule)">立即生成</button>
              </template>
              <span v-else>—</span>
            </td>
            <td>
              <span class="status-pill" :class="{ off: rule.enableStatus !== 1 }">
                {{ rule.enableStatus === 1 ? '启用中' : '已停用' }}
              </span>
            </td>
            <td>{{ formatDate(rule.createdTime) }}</td>
            <td class="ops-col">
              <button type="button" class="link-btn" @click="openEdit(rule)">修改</button>
              <button type="button" class="link-btn" @click="toggleEnable(rule)">
                {{ rule.enableStatus === 1 ? '停用' : '启用' }}
              </button>
              <button type="button" class="link-btn danger" @click="askDelete(rule)">删除</button>
            </td>
          </tr>
        </tbody>
      </table>
      <p v-if="loading" class="empty">加载中…</p>
      <p v-else-if="!rules.length" class="empty">
        {{ hasFilter ? '暂无符合条件周期任务' : '暂无周期任务，点击右上角新建' }}
      </p>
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
        <button type="button" class="filter-btn" :disabled="page <= 1" @click="page--">上一页</button>
        <span class="page-info">{{ page }} / {{ totalPages }}</span>
        <button type="button" class="filter-btn" :disabled="page >= totalPages" @click="page++">下一页</button>
      </div>
    </div>

    <Teleport to="body">
      <div v-if="showForm" class="modal-mask" @mousedown.self="formMaskDown = true" @mouseup.self="onFormMaskUp">
        <form
          class="dialog"
          role="dialog"
          aria-modal="true"
          aria-label="周期任务规则"
          @submit.prevent="submit"
          @mousedown="formMaskDown = false"
        >
          <header class="dialog-header">
            <h3 class="dialog-title">{{ editingId ? '修改周期任务' : '新建周期任务' }}</h3>
            <button type="button" class="dialog-close" aria-label="关闭" @click="closeForm">×</button>
          </header>

          <div class="dialog-body">
            <section class="field">
              <label class="field-label" for="pt-title">任务标题</label>
              <input id="pt-title" v-model="form.title" class="form-input" maxlength="200" placeholder="请输入任务标题" />
            </section>

            <section class="field">
              <label class="field-label" for="pt-content">任务内容</label>
              <textarea id="pt-content" v-model="form.content" class="form-textarea" rows="4" placeholder="请输入任务内容"></textarea>
            </section>

            <div class="field-row">
              <section class="field">
                <label class="field-label" for="pt-priority">优先级</label>
                <PrioritySelect v-model="form.priorityId" :priorities="priorities" input-id="pt-priority" />
              </section>

              <section class="field">
                <label class="field-label" for="pt-tag">标签</label>
                <TagMultiSelect
                  v-model="form.tagId"
                  :tags="tags"
                  :multiple="false"
                  input-id="pt-tag"
                  placeholder="不设置"
                  @created="tags = $event"
                />
              </section>
            </div>

            <section class="field">
              <div class="field-label">周期类型</div>
              <div class="radio-group">
                <label class="radio-item">
                  <input v-model="form.cycleType" type="radio" value="DAILY" />
                  <span>每日</span>
                </label>
                <label class="radio-item">
                  <input v-model="form.cycleType" type="radio" value="WEEKLY" />
                  <span>每周</span>
                </label>
                <label class="radio-item">
                  <input v-model="form.cycleType" type="radio" value="MONTHLY" />
                  <span>每月</span>
                </label>
              </div>
            </section>

            <div class="field-row">
              <section class="field">
                <label class="field-label" for="pt-start">开始日期</label>
                <input id="pt-start" v-model="form.startDate" type="date" class="form-input" />
              </section>

              <section v-if="form.cycleType === 'WEEKLY'" class="field">
                <label class="field-label" for="pt-weekday">每周执行日</label>
                <select id="pt-weekday" v-model="form.weeklyDay" class="form-input">
                  <option v-for="day in 7" :key="day" :value="day">周{{ WEEK_TEXT[day - 1] }}</option>
                </select>
              </section>

              <section v-if="form.cycleType === 'MONTHLY'" class="field">
                <label class="field-label" for="pt-monthday">每月执行日</label>
                <input
                  id="pt-monthday"
                  v-model="form.monthlyDay"
                  type="number"
                  min="1"
                  max="31"
                  class="form-input"
                  placeholder="1～31"
                />
              </section>
            </div>

            <div class="preview">
              <span>规则预览：{{ formPreview.cycle }}</span>
              <span>下次计划：{{ formPreview.next }}</span>
            </div>

            <p v-if="formError" class="form-error">{{ formError }}</p>
          </div>

          <footer class="dialog-footer">
            <button type="button" class="btn cancel" :disabled="submitting" @click="closeForm">取消</button>
            <button type="submit" class="btn primary" :disabled="submitting">
              {{ submitting ? '保存中…' : '保存' }}
            </button>
          </footer>
        </form>
      </div>

      <div v-if="deleteTarget" class="modal-mask confirm-mask" @click.self="cancelDelete">
        <div class="confirm-dialog" role="alertdialog" aria-modal="true" aria-label="删除确认">
          <div class="confirm-title">删除周期任务</div>
          <div class="confirm-text">
            确定删除规则「{{ deleteTarget.title || '未命名任务' }}」吗？仅停止后续生成，已生成任务将保留。
          </div>
          <div class="confirm-actions">
            <button type="button" class="confirm-btn cancel" @click="cancelDelete">取消</button>
            <button type="button" class="confirm-btn danger" @click="confirmDelete">确定删除</button>
          </div>
        </div>
      </div>
    </Teleport>
  </div>
</template>

<style scoped>
.periodic {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 20px 24px;
  box-sizing: border-box;
  min-height: 100%;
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

.filter-bar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 16px;
  padding: 12px 16px;
  background: var(--bg-card);
  border: 1px solid var(--border);
  border-radius: 8px;
}

.filter-item {
  display: flex;
  align-items: center;
  gap: 8px;
}

.filter-label {
  font-size: 13px;
  color: var(--text-regular);
  white-space: nowrap;
}

.filter-input {
  height: 32px;
  padding: 0 10px;
  font-size: 13px;
  color: var(--text-primary);
  background: var(--bg-card);
  border: 1px solid var(--border-strong);
  border-radius: 6px;
  outline: none;
  box-sizing: border-box;
}

.filter-input:focus {
  border-color: var(--accent);
}

.status-select {
  position: relative;
}

.status-trigger {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  height: 32px;
  min-width: 120px;
  padding: 0 10px;
  font-size: 13px;
  font-family: inherit;
  color: var(--text-primary);
  text-align: left;
  background: var(--bg-card);
  border: 1px solid var(--border-strong);
  border-radius: 6px;
  outline: none;
  cursor: pointer;
  transition: border-color 0.15s;
}

.status-trigger:focus,
.status-select.open .status-trigger {
  border-color: var(--accent);
}

.status-trigger-text {
  color: var(--text-primary);
}

.status-arrow {
  width: 0;
  height: 0;
  flex-shrink: 0;
  border-left: 4px solid transparent;
  border-right: 4px solid transparent;
  border-top: 5px solid var(--border-stronger);
  transition: transform 0.15s;
}

.status-select.open .status-arrow {
  transform: rotate(180deg);
}

.status-backdrop {
  position: fixed;
  inset: 0;
  z-index: 2400;
}

.status-panel {
  position: fixed;
  z-index: 2402;
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 6px;
  background: var(--bg-card);
  border: 1px solid var(--border);
  border-radius: 8px;
  box-shadow: var(--shadow-pop);
  animation: fadeIn 0.12s ease-out;
}

.status-option {
  display: flex;
  align-items: center;
  padding: 4px 8px;
  background: transparent;
  border: none;
  border-radius: 6px;
  text-align: left;
  font-family: inherit;
  cursor: pointer;
  transition: background 0.15s;
}

.status-option:hover {
  background: var(--bg-muted);
}

.status-option.active {
  background: var(--accent-soft);
}

.status-option-text {
  font-size: 13px;
  color: var(--text-muted);
}

.filter-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.filter-btn {
  height: 32px;
  padding: 0 14px;
  font-size: 13px;
  color: var(--text-secondary);
  background: var(--bg-card);
  border: 1px solid var(--border-strong);
  border-radius: 6px;
  cursor: pointer;
  transition: background 0.15s, border-color 0.15s;
}

.filter-btn:hover:not(:disabled) {
  background: var(--bg-subtle);
  border-color: var(--border-stronger);
}

.filter-btn.primary {
  color: var(--on-accent);
  background: var(--accent);
  border-color: var(--accent);
}

.filter-btn.primary:hover:not(:disabled) {
  background: var(--accent-strong);
  border-color: var(--accent-strong);
}

.filter-btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.filter-tip {
  margin-left: auto;
  font-size: 13px;
  color: var(--text-muted);
}

.pagination {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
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

.table-wrap {
  background: var(--bg-card);
  border: 1px solid var(--border);
  border-radius: 8px;
  overflow-x: auto;
}

.rule-table {
  width: 100%;
  min-width: 960px;
  border-collapse: collapse;
  font-size: 13px;
  color: var(--text-secondary);
}

.rule-table th,
.rule-table td {
  padding: 12px 14px;
  text-align: left;
  border-bottom: 1px solid var(--border-weak);
  vertical-align: top;
}

.rule-table th {
  font-size: 12px;
  font-weight: 600;
  color: var(--text-muted);
  background: var(--bg-subtle);
}

.rule-table tbody tr:last-child td {
  border-bottom: none;
}

.rule-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
}

.fail-hint {
  margin-top: 4px;
  font-size: 12px;
  color: var(--error-text);
}

.pending-count {
  margin-right: 8px;
  font-size: 12px;
  color: var(--warning-text);
}

.ops-col {
  white-space: nowrap;
}

.link-btn {
  padding: 0;
  margin-right: 10px;
  font-size: 13px;
  color: var(--accent);
  background: transparent;
  border: none;
  cursor: pointer;
}

.link-btn:hover {
  text-decoration: underline;
}

.link-btn.danger {
  margin-right: 0;
  color: var(--danger);
}

.status-pill {
  padding: 2px 9px;
  font-size: 12px;
  color: #065f46;
  background: #d1fae5;
  border-radius: 10px;
  white-space: nowrap;
}

.status-pill.off {
  color: var(--text-muted);
  background: var(--bg-muted);
}

.empty {
  margin: 0;
  padding: 32px 0;
  text-align: center;
  font-size: 13px;
  color: var(--text-faint);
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

.dialog {
  width: 560px;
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

.dialog-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 20px;
  border-bottom: 1px solid var(--border);
  flex-shrink: 0;
}

.dialog-title {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
  color: var(--text-primary);
}

.dialog-close {
  width: 32px;
  height: 32px;
  padding: 0;
  font-size: 22px;
  line-height: 32px;
  color: var(--text-faint);
  background: transparent;
  border: none;
  border-radius: 6px;
  cursor: pointer;
}

.dialog-close:hover {
  color: var(--text-secondary);
  background: var(--bg-muted);
}

.dialog-body {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 20px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.field {
  display: flex;
  flex-direction: column;
  gap: 6px;
  flex: 1;
  min-width: 0;
}

.field-row {
  display: flex;
  gap: 12px;
}

.field-label {
  font-size: 12px;
  font-weight: 500;
  color: var(--text-muted);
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
  font-family: inherit;
  transition: border-color 0.15s, box-shadow 0.15s;
}

.form-input:focus,
.form-textarea:focus {
  border-color: var(--accent);
  box-shadow: var(--ring-accent);
}

.form-textarea {
  resize: vertical;
  min-height: 80px;
}

.radio-group {
  display: flex;
  gap: 16px;
  padding: 8px 0;
}

.radio-item {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 14px;
  color: var(--text-secondary);
  cursor: pointer;
}

.radio-item input {
  accent-color: var(--accent);
}

.preview {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  padding: 10px 12px;
  font-size: 12px;
  color: var(--text-regular);
  background: var(--accent-soft);
  border: 1px solid var(--accent-soft-border);
  border-radius: 6px;
}

.form-error {
  margin: 0;
  padding: 8px 12px;
  font-size: 13px;
  color: var(--error-text-strong);
  background: var(--error-soft);
  border: 1px solid var(--error-soft-border);
  border-radius: 6px;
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

.confirm-mask {
  z-index: 3000;
}

.confirm-dialog {
  width: 380px;
  max-width: calc(100vw - 32px);
  padding: 20px;
  background: var(--bg-card);
  border-radius: 10px;
  box-shadow: var(--shadow-modal);
  animation: dialogPop 0.18s ease-out;
}

.confirm-title {
  margin-bottom: 8px;
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
}

.confirm-text {
  margin-bottom: 16px;
  font-size: 14px;
  line-height: 1.6;
  color: var(--text-regular);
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
</style>
