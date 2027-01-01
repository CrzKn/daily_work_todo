<script setup>
import { onMounted, ref } from 'vue'

const BASE_URL = '/api'

// 导出相关
const exporting = ref(false)
const exportError = ref('')

async function handleExport() {
  exporting.value = true
  exportError.value = ''
  try {
    const res = await fetch(BASE_URL + '/data/export')
    if (!res.ok) {
      const text = await res.text()
      throw new Error(text || `导出失败(${res.status})`)
    }
    const blob = await res.blob()
    // 从响应头取文件名，取不到则用默认值
    const disposition = res.headers.get('Content-Disposition') || ''
    let fileName = 'daily-work-todo-backup.json'
    const match = disposition.match(/filename="?([^";]+)"?/)
    if (match) {
      try { fileName = decodeURIComponent(match[1]) } catch (e) { fileName = match[1] }
    }
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = fileName
    document.body.appendChild(a)
    a.click()
    document.body.removeChild(a)
    URL.revokeObjectURL(url)
  } catch (e) {
    exportError.value = e.message || '导出失败'
  } finally {
    exporting.value = false
  }
}

// 导入相关
const importing = ref(false)
const importFile = ref(null)
const importResult = ref(null)
const importError = ref('')
const fileInput = ref(null)
// 导入模式：append 追加（去重）/ overwrite 覆盖（先清空）
const importMode = ref('append')

function onFileChange(e) {
  const f = e.target.files?.[0]
  if (f) {
    importFile.value = f
    importResult.value = null
    importError.value = ''
  }
}

function clearFile() {
  importFile.value = null
  importResult.value = null
  importError.value = ''
  if (fileInput.value) fileInput.value.value = ''
}

async function handleImport() {
  if (!importFile.value) {
    importError.value = '请先选择要导入的 JSON 文件'
    return
  }
  // overwrite 模式需要二次确认
  if (importMode.value === 'overwrite') {
    const ok = window.confirm('覆盖式导入会先清空所有任务和周期规则（失败会自动回滚，导入前会自动备份），确定继续吗？')
    if (!ok) return
  }
  importing.value = true
  importError.value = ''
  importResult.value = null
  try {
    const text = await importFile.value.text()
    const json = JSON.parse(text)
    json.mode = importMode.value
    const res = await fetch(BASE_URL + '/data/import', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(json),
    })
    if (!res.ok) {
      const data = await res.json().catch(() => ({}))
      throw new Error(data.message || `导入失败(${res.status})`)
    }
    importResult.value = await res.json()
  } catch (e) {
    importError.value = e.message || '导入失败'
  } finally {
    importing.value = false
  }
}

// 自动备份相关
const backups = ref([])
const backupDir = ref('')
const backupRetain = ref(7)
const backupRetainMonthly = ref(12)
const backupsLoading = ref(false)
const backupError = ref('')
const restoring = ref('')
const restoreMessage = ref('')
// 备份列表默认展开，可折叠起来只看标题
const backupExpanded = ref(true)
const openingDir = ref(false)

async function loadBackups() {
  backupsLoading.value = true
  backupError.value = ''
  try {
    const res = await fetch(BASE_URL + '/data/backups')
    if (!res.ok) throw new Error(`读取备份列表失败(${res.status})`)
    const data = await res.json()
    backups.value = data.files || []
    backupDir.value = data.dir || ''
    backupRetain.value = data.retainCount ?? 7
    backupRetainMonthly.value = data.retainMonthly ?? 12
  } catch (e) {
    backupError.value = e.message || '读取备份列表失败'
  } finally {
    backupsLoading.value = false
  }
}

onMounted(loadBackups)

async function handleRestore(file) {
  const ok = window.confirm(
    `将从备份「${file.fileName}」恢复数据：\n` +
    '· 当前全部任务和周期规则会被清空，并按该备份重建（任务与规则会分配新 ID）；\n' +
    '· 标签、优先级、状态只按名称合并，不会被删除或回滚；\n' +
    '· 截止/逾期/周期提醒会清空并按重建后的任务重新生成；\n' +
    '· 恢复前会自动把当前数据再备份一份（pre-restore-*.json）。\n' +
    '确定继续吗？'
  )
  if (!ok) return
  restoring.value = file.fileName
  backupError.value = ''
  restoreMessage.value = ''
  try {
    const res = await fetch(BASE_URL + '/data/backups/restore', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ fileName: file.fileName }),
    })
    if (!res.ok) {
      const data = await res.json().catch(() => ({}))
      throw new Error(data.message || `恢复失败(${res.status})`)
    }
    const result = await res.json()
    restoreMessage.value = `已从 ${file.fileName} 恢复：任务 ${result.tasksSuccess} 条，周期规则 ${result.periodicTasksSuccess} 条`
    // 恢复后可继续通过手动导入的列表核对结果
    importResult.value = null
    await loadBackups()
  } catch (e) {
    backupError.value = e.message || '恢复失败'
  } finally {
    restoring.value = ''
  }
}

async function openBackupDir() {
  openingDir.value = true
  backupError.value = ''
  try {
    const res = await fetch(BASE_URL + '/data/backups/openDir', { method: 'POST' })
    if (!res.ok) {
      const data = await res.json().catch(() => ({}))
      throw new Error(data.message || `打开备份目录失败(${res.status})`)
    }
  } catch (e) {
    backupError.value = e.message || '打开备份目录失败'
  } finally {
    openingDir.value = false
  }
}

function formatBackupTime(value) {
  if (value == null) return '-'
  const d = new Date(value)
  if (Number.isNaN(d.getTime())) return '-'
  return d.toLocaleString('zh-CN', { hour12: false })
}

function formatBackupSize(bytes) {
  if (!bytes) return '0 KB'
  if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + ' KB'
  return (bytes / 1024 / 1024).toFixed(1) + ' MB'
}
</script>

<template>
  <div class="data-manage">
    <h2 class="page-title">数据导入导出</h2>

    <!-- 导出区域 -->
    <section class="section">
      <h3 class="section-title">导出数据</h3>
      <p class="section-desc">
        把全部数据（标签、优先级、状态、任务、周期规则）导出为 JSON 文件，可用于备份或跨设备迁移。
        文件名格式：<code>daily-work-todo-backup-YYYY-MM-DD.json</code>。
      </p>
      <div class="section-actions">
        <button
          type="button"
          class="btn btn-primary"
          :disabled="exporting"
          @click="handleExport"
        >
          <span v-if="exporting">导出中…</span>
          <span v-else>导出为 JSON 文件</span>
        </button>
      </div>
      <p v-if="exportError" class="error">{{ exportError }}</p>
    </section>

    <!-- 自动备份区域 -->
    <section class="section">
      <div class="section-head">
        <h3 class="section-title">自动备份</h3>
        <button
          type="button"
          class="section-toggle"
          :title="backupExpanded ? '收起备份列表' : '展开备份列表'"
          @click="backupExpanded = !backupExpanded"
        >
          {{ backupExpanded ? '收起' : '展开' }}
        </button>
      </div>

      <p class="section-desc">
        程序每天 <strong>00:20</strong> 自动把全部数据备份到数据目录的 <code>backup</code> 子目录
        （文件名 <code>auto-YYYY-MM-DD.json</code>），保留最近 {{ backupRetain }} 份；
        另外每月留存一份 <code>monthly-YYYY-MM.json</code>，共保留 {{ backupRetainMonthly }} 份，
        误删可回溯近一年。当天没运行过时会在下次启动补一份。桌面版可在托盘菜单「打开备份目录」直接查看。
      </p>
      <div v-if="backupDir" class="backup-dir-row">
        <span class="backup-dir">备份目录：{{ backupDir }}</span>
        <button type="button" class="link-btn" :disabled="openingDir" @click="openBackupDir">
          {{ openingDir ? '打开中…' : '打开文件夹' }}
        </button>
      </div>

      <div v-show="backupExpanded" class="backup-body">
        <div class="section-actions">
          <button type="button" class="btn btn-ghost" :disabled="backupsLoading" @click="loadBackups">
            <span v-if="backupsLoading">读取中…</span>
            <span v-else>刷新列表</span>
          </button>
        </div>

        <p v-if="backupError" class="error">{{ backupError }}</p>
        <p v-if="restoreMessage" class="restore-ok">{{ restoreMessage }}</p>

        <div v-if="backups.length" class="backup-table">
          <div class="backup-row backup-head">
            <span>文件名</span>
            <span>时间</span>
            <span>大小</span>
            <span>任务</span>
            <span></span>
          </div>
          <div v-for="b in backups" :key="b.fileName" class="backup-row">
            <span class="backup-name" :title="b.fileName">{{ b.fileName }}</span>
            <span class="backup-muted">{{ formatBackupTime(b.lastModified) }}</span>
            <span class="backup-muted">{{ formatBackupSize(b.sizeBytes) }}</span>
            <span class="backup-muted">{{ b.taskCount == null ? '-' : b.taskCount }}</span>
            <button
              type="button"
              class="link-btn"
              :disabled="restoring === b.fileName"
              @click="handleRestore(b)"
            >
              {{ restoring === b.fileName ? '恢复中…' : '恢复' }}
            </button>
          </div>
        </div>
        <p v-else-if="!backupsLoading" class="backup-empty">暂无备份文件，程序每天 00:20 完成首次备份后会显示在这里</p>
      </div>
    </section>

    <!-- 导入区域 -->
    <section class="section">
      <h3 class="section-title">导入数据</h3>
      <p class="section-desc">
        选择之前导出的 JSON 文件导入。导入时会按名称自动匹配字典项：已存在的标签/优先级/状态会复用，
        不存在的会自动创建。所有任务和周期规则都会生成新 ID，不会与现有数据冲突。
      </p>

      <div class="mode-picker">
        <label class="mode-option">
          <input type="radio" v-model="importMode" value="append" />
          <div class="mode-text">
            <div class="mode-name">追加导入（推荐）</div>
            <div class="mode-desc">按「标题+创建时间」自动去重，已存在的任务/周期规则会跳过，可重复导入</div>
          </div>
        </label>
        <label class="mode-option danger">
          <input type="radio" v-model="importMode" value="overwrite" />
          <div class="mode-text">
            <div class="mode-name">覆盖导入</div>
            <div class="mode-desc">先清空所有任务和周期规则，再导入文件内容；失败会整体回滚，导入前自动备份</div>
          </div>
        </label>
      </div>

      <div class="file-picker">
        <input
          ref="fileInput"
          type="file"
          accept=".json,application/json"
          @change="onFileChange"
        />
        <div v-if="importFile" class="file-info">
          <span class="file-name">{{ importFile.name }}</span>
          <span class="file-size">{{ (importFile.size / 1024).toFixed(1) }} KB</span>
          <button type="button" class="link-btn" @click="clearFile">移除</button>
        </div>
      </div>

      <div class="section-actions" v-if="importFile">
        <button
          type="button"
          class="btn btn-primary"
          :disabled="importing"
          @click="handleImport"
        >
          <span v-if="importing">导入中…</span>
          <span v-else>开始导入</span>
        </button>
      </div>

      <p v-if="importError" class="error">{{ importError }}</p>

      <!-- 导入结果 -->
      <div v-if="importResult" class="result-card">
        <div class="result-title">导入完成</div>
        <div class="result-grid">
          <div class="result-group">
            <div class="result-group-title">字典表</div>
            <div class="result-row">
              <span>标签</span>
              <span class="result-num">新建 {{ importResult.tagsCreated }}</span>
              <span class="result-num muted">复用 {{ importResult.tagsReused }}</span>
            </div>
            <div class="result-row">
              <span>优先级</span>
              <span class="result-num">新建 {{ importResult.prioritiesCreated }}</span>
              <span class="result-num muted">复用 {{ importResult.prioritiesReused }}</span>
            </div>
            <div class="result-row">
              <span>状态</span>
              <span class="result-num">新建 {{ importResult.statusesCreated }}</span>
              <span class="result-num muted">复用 {{ importResult.statusesReused }}</span>
            </div>
          </div>
          <div class="result-group">
            <div class="result-group-title">业务数据</div>
            <div class="result-row">
              <span>任务</span>
              <span class="result-num ok">成功 {{ importResult.tasksSuccess }}</span>
              <span v-if="importResult.tasksSkipped" class="result-num muted">跳过 {{ importResult.tasksSkipped }}</span>
              <span v-if="importResult.tasksFail" class="result-num fail">失败 {{ importResult.tasksFail }}</span>
            </div>
            <div class="result-row">
              <span>周期规则</span>
              <span class="result-num ok">成功 {{ importResult.periodicTasksSuccess }}</span>
              <span v-if="importResult.periodicTasksSkipped" class="result-num muted">跳过 {{ importResult.periodicTasksSkipped }}</span>
              <span v-if="importResult.periodicTasksFail" class="result-num fail">失败 {{ importResult.periodicTasksFail }}</span>
            </div>
          </div>
        </div>
        <div v-if="importResult.warnings && importResult.warnings.length" class="result-errors result-warnings">
          <div class="result-errors-title">提示：</div>
          <ul class="error-list warning-list">
            <li v-for="(w, idx) in importResult.warnings" :key="idx">{{ w }}</li>
          </ul>
        </div>
        <div v-if="importResult.errors && importResult.errors.length" class="result-errors">
          <div class="result-errors-title">问题明细：</div>
          <ul class="error-list">
            <li v-for="(err, idx) in importResult.errors" :key="idx">{{ err }}</li>
          </ul>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.data-manage {
  padding: 24px 32px;
  max-width: 720px;
}

.page-title {
  font-size: 20px;
  font-weight: 600;
  color: var(--text-primary);
  margin: 0 0 24px;
}

.section {
  background: var(--bg-card);
  border: 1px solid var(--border);
  border-radius: 10px;
  padding: 20px 24px;
  margin-bottom: 16px;
}

.section-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
  margin: 0 0 8px;
}

.section-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 8px;
}

.section-head .section-title {
  margin: 0;
}

.section-toggle {
  flex: none;
  padding: 2px 8px;
  font-size: 12px;
  font-family: inherit;
  color: var(--accent);
  background: transparent;
  border: 1px solid var(--accent-soft-border);
  border-radius: 4px;
  cursor: pointer;
  transition: background 0.15s;
}

.section-toggle:hover {
  background: var(--accent-soft);
}

.section-desc {
  font-size: 13px;
  color: var(--text-muted);
  line-height: 1.6;
  margin: 0 0 16px;
}

.section-desc code {
  font-size: 12px;
  background: var(--bg-muted);
  padding: 1px 6px;
  border-radius: 4px;
  color: var(--text-secondary);
}

.section-actions {
  display: flex;
  gap: 8px;
  margin-top: 12px;
}

.btn {
  padding: 8px 18px;
  font-size: 13px;
  font-family: inherit;
  border: 1px solid transparent;
  border-radius: 6px;
  cursor: pointer;
  transition: background 0.15s, opacity 0.15s;
}

.btn-primary {
  background: var(--accent);
  color: var(--on-accent);
}

.btn-primary:hover:not(:disabled) {
  background: var(--accent-strong);
}

.btn-primary:disabled {
  background: var(--border-stronger);
  cursor: not-allowed;
  opacity: 0.8;
}

.error {
  font-size: 13px;
  color: var(--error-text);
  margin: 8px 0 0;
}

.btn-ghost {
  background: var(--bg-muted);
  color: var(--text-secondary);
  border-color: var(--border);
}

.btn-ghost:hover:not(:disabled) {
  background: var(--bg-subtle);
}

.backup-dir-row {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 0 0 12px;
}

.backup-dir {
  font-size: 12px;
  color: var(--text-faint);
  word-break: break-all;
}

.backup-dir-row .link-btn {
  margin-left: 0;
  flex: none;
  font-size: 12px;
  white-space: nowrap;
}

.backup-dir-row .link-btn:disabled {
  color: var(--text-faint);
  cursor: not-allowed;
  text-decoration: none;
}

.restore-ok {
  font-size: 13px;
  color: var(--success-text);
  margin: 8px 0 0;
}

.backup-table {
  margin-top: 12px;
  border: 1px solid var(--border);
  border-radius: 6px;
  overflow: hidden;
}

.backup-row {
  display: grid;
  grid-template-columns: minmax(0, 2.2fr) 1.6fr 0.7fr 0.5fr 76px;
  align-items: center;
  gap: 10px;
  padding: 8px 12px;
  font-size: 13px;
  border-top: 1px solid var(--border-weak);
}

.backup-row:first-child {
  border-top: none;
}

.backup-head {
  background: var(--bg-subtle);
  color: var(--text-muted);
  font-size: 12px;
}

.backup-name {
  color: var(--text-primary);
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 12px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.backup-muted {
  color: var(--text-muted);
  font-size: 12px;
}

.backup-row .link-btn {
  margin-left: 0;
  justify-self: end;
}

.backup-row .link-btn:disabled {
  color: var(--text-faint);
  cursor: not-allowed;
  text-decoration: none;
}

.backup-empty {
  font-size: 12px;
  color: var(--text-faint);
  margin: 12px 0 0;
}

.mode-picker {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin: 12px 0 16px;
}

.mode-option {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 10px 12px;
  border: 1px solid var(--border);
  border-radius: 6px;
  cursor: pointer;
  transition: border-color 0.15s, background 0.15s;
}

.mode-option:hover {
  background: var(--bg-subtle);
}

.mode-option:has(input:checked) {
  border-color: var(--accent);
  background: var(--accent-soft);
}

.mode-option.danger:has(input:checked) {
  border-color: var(--error-text);
  background: var(--error-soft);
}

.mode-option input[type="radio"] {
  margin-top: 2px;
  cursor: pointer;
}

.mode-text {
  flex: 1;
}

.mode-name {
  font-size: 13px;
  font-weight: 500;
  color: var(--text-primary);
}

.mode-desc {
  font-size: 12px;
  color: var(--text-muted);
  margin-top: 2px;
  line-height: 1.5;
}

.mode-option.danger .mode-name {
  color: var(--error-text);
}

.file-picker {
  margin-top: 8px;
}

.file-picker input[type="file"] {
  font-size: 13px;
  color: var(--text-secondary);
}

.file-info {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 8px;
  padding: 8px 12px;
  background: var(--bg-subtle);
  border: 1px solid var(--border);
  border-radius: 6px;
  font-size: 13px;
}

.file-name {
  font-weight: 500;
  color: var(--text-primary);
}

.file-size {
  color: var(--text-muted);
}

.link-btn {
  margin-left: auto;
  padding: 0;
  font-size: 13px;
  color: var(--accent);
  background: none;
  border: none;
  cursor: pointer;
}

.link-btn:hover {
  text-decoration: underline;
}

.result-card {
  margin-top: 16px;
  padding: 16px 20px;
  background: #f0fdf4;
  border: 1px solid #86efac;
  border-radius: 8px;
}

.result-title {
  font-size: 14px;
  font-weight: 600;
  color: #15803d;
  margin-bottom: 12px;
}

.result-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}

.result-group-title {
  font-size: 12px;
  color: var(--text-muted);
  margin-bottom: 6px;
}

.result-row {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 13px;
  padding: 3px 0;
}

.result-row > span:first-child {
  color: var(--text-secondary);
  width: 60px;
}

.result-num {
  color: var(--text-primary);
}

.result-num.ok {
  color: var(--success-text);
  font-weight: 500;
}

.result-num.fail {
  color: var(--error-text);
  font-weight: 500;
}

.result-num.muted {
  color: var(--text-faint);
}

.result-errors {
  margin-top: 12px;
  padding-top: 12px;
  border-top: 1px dashed #bbf7d0;
}

.result-errors-title {
  font-size: 12px;
  color: var(--text-muted);
  margin-bottom: 4px;
}

.error-list {
  margin: 0;
  padding-left: 18px;
  font-size: 12px;
  color: #b91c1c;
  line-height: 1.6;
}

.result-warnings {
  border-top-color: var(--border-weak);
}

.warning-list {
  color: var(--text-muted);
}
</style>
