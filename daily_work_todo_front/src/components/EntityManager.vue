<script setup>
import { ref, computed, onMounted } from 'vue'
import WarningConfirm from './WarningConfirm.vue'

const props = defineProps({
  title: { type: String, required: true },
  idKey: { type: String, required: true },
  fields: { type: Array, required: true },
  api: { type: Object, required: true },
  showCreate: { type: Boolean, default: true },
  useModalForValidation: { type: Boolean, default: false },
  // 开启后走服务端分页（api.page），关闭时沿用 api.list 全量加载
  paginated: { type: Boolean, default: false },
  pageSize: { type: Number, default: 10 },
  // 删除前检查：返回 { block } 阻止操作并提示，返回 { confirm } 要求二次确认
  checkDelete: { type: Function, default: null },
  // 保存前检查：入参为原始行与编辑草稿，返回值含义同 checkDelete
  checkSave: { type: Function, default: null },
})

const rows = ref([])
const form = ref(buildEmptyForm())
const editingId = ref('')
const editingRow = ref(null)
const editDraft = ref(null)
const loading = ref(false)
const page = ref(1)
const total = ref(0)
const message = ref({ type: '', text: '' })
const modalOpen = ref(false)
const modalText = ref('')
const confirmState = ref({ open: false, title: '', message: '', resolve: null })

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / props.pageSize)))

function openModal(text) {
  modalText.value = text
  modalOpen.value = true
}

function closeModal() {
  modalOpen.value = false
  modalText.value = ''
}

function askConfirm(title, text) {
  return new Promise((resolve) => {
    confirmState.value = { open: true, title, message: text, resolve }
  })
}

function settleConfirm(ok) {
  const resolve = confirmState.value.resolve
  confirmState.value = { open: false, title: '', message: '', resolve: null }
  if (resolve) resolve(ok)
}

// 执行调用方传入的前置检查：block 直接提示并中止，confirm 弹确认框由用户决定
async function evaluateCheck(checker, args) {
  let result
  try {
    result = await checker(...args)
  } catch (e) {
    showMessage('error', e.message)
    return false
  }
  if (!result) return true
  if (result.block) {
    openModal(result.block)
    return false
  }
  if (result.confirm) return askConfirm('请确认操作', result.confirm)
  return true
}

function buildEmptyForm() {
  const result = {}
  props.fields.forEach((field) => {
    if (field.type === 'number') result[field.key] = null
    else if (field.type === 'switch') result[field.key] = 0
    else result[field.key] = ''
  })
  return result
}

function toggleField(target, field) {
  target[field.key] = target[field.key] ? 0 : 1
}

function showMessage(type, text) {
  message.value = { type, text }
}

function validate(data) {
  const missing = props.fields.find(
    (field) => field.required && (data[field.key] === '' || data[field.key] === null),
  )
  if (missing) {
    const text = `请填写${missing.label}`
    if (props.useModalForValidation) {
      openModal(text)
    } else {
      showMessage('error', text)
    }
    return false
  }
  return true
}

// 根据指定字段的数值计算颜色：数值越小越接近红色，越大越接近绿色
function dotColor(key, value) {
  const nums = rows.value
    .map((row) => row[key])
    .filter((v) => v !== null && v !== undefined && v !== '')
    .map(Number)
    .filter((n) => Number.isFinite(n))
  const current = Number(value)
  if (!Number.isFinite(current) || !nums.length) return 'transparent'
  const min = Math.min(...nums)
  const max = Math.max(...nums)
  const ratio = max === min ? 1 : (current - min) / (max - min)
  return `hsl(${Math.round(ratio * 120)}, 72%, 45%)`
}

function handleInput(target, field, event) {
  const raw = event.target.value
  target[field.key] = field.type === 'number' ? (raw === '' ? null : Number(raw)) : raw
}

async function loadList() {
  loading.value = true
  try {
    if (props.paginated) {
      const result = await props.api.page({ page: page.value, size: props.pageSize })
      rows.value = result.records || []
      total.value = result.total || 0
      // 删除或筛选导致当前页为空时回退到最后一页
      if (!rows.value.length && page.value > 1) {
        page.value = Math.max(1, Math.ceil(total.value / props.pageSize))
        const fallback = await props.api.page({ page: page.value, size: props.pageSize })
        rows.value = fallback.records || []
        total.value = fallback.total || 0
      }
    } else {
      const list = await props.api.list()
      rows.value = list || []
      total.value = rows.value.length
    }
  } catch (e) {
    showMessage('error', `加载列表失败：${e.message}`)
  } finally {
    loading.value = false
  }
}

function goToPage(target) {
  if (!props.paginated || loading.value) return
  if (target < 1 || target > totalPages.value || target === page.value) return
  page.value = target
  loadList()
}

function resetForm() {
  form.value = buildEmptyForm()
  showMessage('', '')
}

async function handleCreate() {
  if (!validate(form.value)) return
  try {
    const ok = await props.api.save({ ...form.value })
    if (!ok) {
      showMessage('error', '新增失败')
      return
    }
    showMessage('success', '新增成功')
    resetForm()
    await loadList()
  } catch (e) {
    showMessage('error', `新增失败：${e.message}`)
  }
}

function startEdit(row) {
  editingId.value = row[props.idKey]
  editingRow.value = row
  const draft = buildEmptyForm()
  props.fields.forEach((field) => {
    draft[field.key] = row[field.key] ?? draft[field.key]
  })
  editDraft.value = draft
  showMessage('', '')
}

function cancelEdit() {
  editingId.value = ''
  editingRow.value = null
  editDraft.value = null
  showMessage('', '')
}

async function saveEdit() {
  if (!editDraft.value || !validate(editDraft.value)) return
  if (props.checkSave && editingRow.value) {
    const allowed = await evaluateCheck(props.checkSave, [editingRow.value, editDraft.value])
    if (!allowed) return
  }
  try {
    const ok = await props.api.update({ [props.idKey]: editingId.value, ...editDraft.value })
    if (!ok) {
      showMessage('error', '修改失败')
      return
    }
    showMessage('success', '修改成功')
    cancelEdit()
    await loadList()
  } catch (e) {
    showMessage('error', `修改失败：${e.message}`)
  }
}

async function handleDelete(row) {
  if (props.checkDelete) {
    const allowed = await evaluateCheck(props.checkDelete, [row])
    if (!allowed) return
  } else if (!window.confirm('确定删除这条记录吗？')) {
    return
  }
  try {
    const ok = await props.api.remove(row[props.idKey])
    if (!ok) {
      showMessage('error', '删除失败')
      return
    }
    showMessage('success', '删除成功')
    if (editingId.value === row[props.idKey]) cancelEdit()
    await loadList()
  } catch (e) {
    showMessage('error', `删除失败：${e.message}`)
  }
}

onMounted(loadList)
</script>

<template>
  <div class="page">
    <h2 class="page-title">{{ title }}</h2>

    <section class="panel">
      <div class="panel-title">新增</div>
      <form class="form" @submit.prevent>
        <div v-for="field in fields" :key="field.key" class="field">
          <label class="field-label">
            {{ field.label }}
            <span v-if="field.required" class="required">*</span>
          </label>
          <label v-if="field.type === 'switch'" class="switch">
            <input type="checkbox" :checked="!!form[field.key]" @change="toggleField(form, field)" />
            <span class="switch-slider"></span>
            <span class="switch-text">{{ form[field.key] ? '开启' : '关闭' }}</span>
          </label>
          <input
            v-else
            class="field-input"
            :type="field.type === 'number' ? 'number' : 'text'"
            :placeholder="`请输入${field.label}`"
            :value="form[field.key] ?? ''"
            @input="handleInput(form, field, $event)"
          />
        </div>

        <div class="actions">
          <button type="button" class="btn primary" @click="handleCreate">新增</button>
          <button type="button" class="btn ghost" @click="resetForm">重置</button>
        </div>
      </form>
    </section>

    <section class="panel">
      <div class="panel-title">
        数据列表
        <span v-if="loading" class="loading">加载中...</span>
        <span v-if="message.text" class="message" :class="message.type">{{ message.text }}</span>
      </div>
      <div class="table-wrap">
        <table class="table">
          <thead>
            <tr>
              <th>ID</th>
              <th v-for="field in fields" :key="field.key">
                {{ field.label }}
                <span v-if="field.tooltip" class="tip" :data-tip="field.tooltip" aria-label="说明">?</span>
              </th>
              <th class="op-col">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in rows" :key="row[idKey]">
              <td class="id-cell">{{ row[idKey] }}</td>
              <template v-if="editingId === row[idKey]">
                <td v-for="field in fields" :key="field.key">
                  <label v-if="field.type === 'switch'" class="switch">
                    <input type="checkbox" :checked="!!editDraft[field.key]" @change="toggleField(editDraft, field)" />
                    <span class="switch-slider"></span>
                    <span class="switch-text">{{ editDraft[field.key] ? '开启' : '关闭' }}</span>
                  </label>
                  <input
                    v-else
                    class="row-input"
                    :type="field.type === 'number' ? 'number' : 'text'"
                    :value="editDraft[field.key] ?? ''"
                    @input="handleInput(editDraft, field, $event)"
                  />
                </td>
                <td class="op-cell">
                  <button type="button" class="link primary" @click="saveEdit">保存</button>
                  <button type="button" class="link" @click="cancelEdit">取消</button>
                </td>
              </template>
              <template v-else>
                <td v-for="field in fields" :key="field.key">
                  <span v-if="field.type === 'switch'" class="switch-badge" :class="{ on: row[field.key] }">
                    {{ row[field.key] ? '是' : '否' }}
                  </span>
                  <template v-else>
                    <span
                      v-if="field.dotColorKey"
                      class="dot"
                      :style="{ background: dotColor(field.dotColorKey, row[field.dotColorKey]) }"
                    ></span>
                    {{ row[field.key] ?? '' }}
                  </template>
                </td>
                <td class="op-cell">
                  <button type="button" class="link primary" @click="startEdit(row)">修改</button>
                  <button type="button" class="link danger" @click="handleDelete(row)">删除</button>
                </td>
              </template>
            </tr>
            <tr v-if="!rows.length && !loading">
              <td class="empty" :colspan="fields.length + 2">暂无数据</td>
            </tr>
          </tbody>
        </table>
      </div>
      <div v-if="paginated" class="pager">
        <span class="pager-info">共 {{ total }} 条，第 {{ page }} / {{ totalPages }} 页</span>
        <button type="button" class="pager-btn" :disabled="page <= 1 || loading" @click="goToPage(page - 1)">
          上一页
        </button>
        <button
          type="button"
          class="pager-btn"
          :disabled="page >= totalPages || loading"
          @click="goToPage(page + 1)"
        >
          下一页
        </button>
      </div>
    </section>

    <Teleport to="body">
      <div v-if="modalOpen" class="modal-mask" @click.self="closeModal">
        <div class="modal-box">
          <div class="modal-icon">!</div>
          <div class="modal-text">{{ modalText }}</div>
          <div class="modal-actions">
            <button type="button" class="btn primary" @click="closeModal">知道了</button>
          </div>
        </div>
      </div>
    </Teleport>

    <WarningConfirm
      :open="confirmState.open"
      :title="confirmState.title"
      :message="confirmState.message"
      confirm-text="继续"
      cancelable
      @confirm="settleConfirm(true)"
      @cancel="settleConfirm(false)"
    />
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

.page-title {
  margin: 0;
  font-size: 20px;
  color: var(--text-primary);
}

.panel {
  background: var(--bg-card);
  border-radius: 8px;
  padding: 20px;
  box-shadow: var(--shadow-panel);
}

.panel-title {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 14px;
  font-weight: 600;
  color: var(--text-secondary);
  margin-bottom: 16px;
}

.loading {
  font-weight: 400;
  color: var(--text-muted);
}

.pager {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 10px;
  margin-top: 14px;
}

.pager-info {
  font-size: 13px;
  font-weight: 400;
  color: var(--text-muted);
}

.pager-btn {
  height: 30px;
  padding: 0 12px;
  font-size: 13px;
  color: var(--text-secondary);
  background: var(--bg-card);
  border: 1px solid var(--border-strong);
  border-radius: 6px;
  cursor: pointer;
}

.pager-btn:hover:not(:disabled) {
  color: var(--text-primary);
  background: var(--bg-subtle);
}

.pager-btn:disabled {
  color: var(--text-muted);
  cursor: not-allowed;
  opacity: 0.6;
}

.message {
  font-weight: 400;
  font-size: 13px;
}

.message.success {
  color: var(--success-text);
}

.message.error {
  color: var(--error-text);
}

.form {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 16px;
}

.field {
  display: flex;
  flex-direction: column;
  gap: 6px;
  min-width: 220px;
}

.field-label {
  font-size: 13px;
  color: var(--text-regular);
}

.required {
  color: var(--danger);
}

.field-input,
.row-input {
  height: 34px;
  padding: 0 10px;
  font-size: 14px;
  color: var(--text-primary);
  background: var(--bg-card);
  border: 1px solid var(--border-strong);
  border-radius: 6px;
  outline: none;
  transition: border-color 0.2s;
  box-sizing: border-box;
}

.field-input:focus,
.row-input:focus {
  border-color: var(--accent);
}

.row-input {
  width: 100%;
  min-width: 120px;
  height: 30px;
}

.actions {
  display: flex;
  gap: 8px;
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

.btn.ghost {
  color: var(--text-muted);
}

.table-wrap {
  overflow-x: auto;
}

.table {
  width: 100%;
  border-collapse: collapse;
  font-size: 14px;
}

.table th,
.table td {
  padding: 10px 12px;
  text-align: left;
  border-bottom: 1px solid var(--border-weak);
}

.table th {
  background: var(--bg-subtle);
  color: var(--text-regular);
  font-weight: 600;
  white-space: nowrap;
}

.table tbody tr:hover {
  background: var(--bg-subtle);
}

.id-cell {
  color: var(--text-muted);
  font-family: Consolas, monospace;
  font-size: 12px;
}

.dot {
  display: inline-block;
  width: 8px;
  height: 8px;
  margin-right: 6px;
  border-radius: 50%;
  vertical-align: middle;
}

.op-col {
  width: 120px;
}

.op-cell {
  white-space: nowrap;
}

.link {
  padding: 0;
  margin-right: 12px;
  font-size: 13px;
  border: none;
  background: none;
  color: var(--text-muted);
  cursor: pointer;
}

.link:hover {
  text-decoration: underline;
}

.link.primary {
  color: var(--accent);
}

.link.danger {
  color: var(--danger);
}

.empty {
  text-align: center;
  color: var(--text-faint);
  padding: 24px 0;
}

/* 开关字段 */
.switch {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
  user-select: none;
}

.switch input {
  position: absolute;
  opacity: 0;
  width: 0;
  height: 0;
}

.switch-slider {
  position: relative;
  width: 38px;
  height: 20px;
  background: var(--border-strong);
  border-radius: 999px;
  transition: background 0.2s;
}

.switch-slider::after {
  content: '';
  position: absolute;
  top: 2px;
  left: 2px;
  width: 16px;
  height: 16px;
  background: #ffffff;
  border-radius: 50%;
  transition: transform 0.2s;
  box-shadow: var(--shadow-switch-knob);
}

.switch input:checked + .switch-slider {
  background: var(--accent);
}

.switch input:checked + .switch-slider::after {
  transform: translateX(18px);
}

.switch-text {
  font-size: 13px;
  color: var(--text-regular);
}

.switch-badge {
  display: inline-block;
  padding: 2px 10px;
  font-size: 12px;
  border-radius: 999px;
  color: var(--text-muted);
  background: var(--bg-muted);
}

.switch-badge.on {
  color: var(--accent-text);
  background: var(--accent-soft-strong);
}

.tip {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 16px;
  height: 16px;
  margin-left: 6px;
  font-size: 11px;
  font-weight: 700;
  color: var(--text-muted);
  background: var(--border);
  border-radius: 50%;
  cursor: help;
  vertical-align: middle;
  position: relative;
  line-height: 1;
}

.tip:hover,
.tip:focus {
  color: var(--text-primary);
  background: var(--border-strong);
}

.tip::after {
  content: attr(data-tip);
  position: absolute;
  left: 50%;
  top: calc(100% + 8px);
  transform: translateX(-50%);
  width: 260px;
  padding: 8px 10px;
  font-size: 12px;
  font-weight: 400;
  line-height: 1.5;
  color: var(--tooltip-text);
  background: var(--tooltip-bg);
  border-radius: 6px;
  box-shadow: var(--shadow-tooltip);
  white-space: pre-wrap;
  z-index: 1000;
  opacity: 0;
  pointer-events: none;
  transition: opacity 0.15s ease;
}

.tip::before {
  content: '';
  position: absolute;
  left: 50%;
  top: calc(100% + 2px);
  transform: translateX(-50%);
  border: 4px solid transparent;
  border-bottom-color: var(--tooltip-bg);
  opacity: 0;
  pointer-events: none;
  transition: opacity 0.15s ease;
  z-index: 1000;
}

.tip:hover::after,
.tip:hover::before,
.tip:focus::after,
.tip:focus::before {
  opacity: 1;
}

.modal-mask {
  position: fixed;
  inset: 0;
  background: var(--mask);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 2000;
}

.modal-box {
  width: 320px;
  padding: 28px 24px 20px;
  background: var(--bg-card);
  border-radius: 10px;
  text-align: center;
  box-shadow: var(--shadow-modal);
  animation: modalPop 0.18s ease-out;
}

@keyframes modalPop {
  from {
    opacity: 0;
    transform: scale(0.92);
  }
  to {
    opacity: 1;
    transform: scale(1);
  }
}

.modal-icon {
  width: 40px;
  height: 40px;
  margin: 0 auto 16px;
  border-radius: 50%;
  background: var(--error-soft);
  color: var(--danger);
  font-size: 22px;
  font-weight: 700;
  line-height: 40px;
}

.modal-text {
  margin-bottom: 20px;
  font-size: 15px;
  color: var(--text-secondary);
}

.modal-actions {
  display: flex;
  justify-content: center;
}
</style>
