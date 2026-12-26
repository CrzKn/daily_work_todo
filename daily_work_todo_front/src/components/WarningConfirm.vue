<script setup>
/**
 * 通用警告/确认弹窗
 * 用法示例：
 *   <WarningConfirm v-model:open="titleWarnOpen"
 *     title="任务标题不能为空"
 *     message="请先填写任务标题再保存。"
 *     confirm-text="我知道了" />
 * 需要用户做选择时传 cancelable，取消、点遮罩或按 Esc 都会触发 cancel 事件。
 */
const props = defineProps({
  open: { type: Boolean, default: false },
  title: { type: String, default: '提示' },
  message: { type: String, default: '' },
  confirmText: { type: String, default: '我知道了' },
  cancelable: { type: Boolean, default: false },
})
const emit = defineEmits(['update:open', 'confirm', 'cancel'])

function close() {
  emit('update:open', false)
  if (props.cancelable) emit('cancel')
}

function onConfirm() {
  emit('update:open', false)
  emit('confirm')
}

function onKeydown(e) {
  if (e.key === 'Escape' && props.open) close()
}

import { onMounted, onBeforeUnmount } from 'vue'
onMounted(() => window.addEventListener('keydown', onKeydown))
onBeforeUnmount(() => window.removeEventListener('keydown', onKeydown))
</script>

<template>
  <Teleport to="body">
    <div v-if="open" class="modal-mask warning-mask" @click.self="close">
      <div class="warning-dialog" role="alertdialog" aria-modal="true" :aria-label="title">
        <div class="warning-icon" aria-hidden="true">
          <svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
            <path d="M10.29 3.86L1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0z"></path>
            <line x1="12" y1="9" x2="12" y2="13"></line>
            <line x1="12" y1="17" x2="12.01" y2="17"></line>
          </svg>
        </div>
        <div class="warning-content">
          <div class="warning-title">{{ title }}</div>
          <div v-if="message" class="warning-text">{{ message }}</div>
        </div>
        <div class="warning-actions">
          <button v-if="cancelable" type="button" class="confirm-btn ghost" @click="close">取消</button>
          <button type="button" class="confirm-btn primary" @click="onConfirm">{{ confirmText }}</button>
        </div>
      </div>
    </div>
  </Teleport>
</template>

<style scoped>
.modal-mask {
  position: fixed;
  inset: 0;
  background: var(--mask);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 4000;
}

.warning-dialog {
  width: 360px;
  max-width: calc(100vw - 32px);
  background: var(--bg-card);
  border-radius: 10px;
  box-shadow: var(--shadow-modal);
  padding: 22px 20px 18px;
  display: flex;
  gap: 14px;
  align-items: flex-start;
  animation: dialogPop 0.18s ease-out;
}

.warning-icon {
  flex-shrink: 0;
  width: 38px;
  height: 38px;
  border-radius: 50%;
  background: var(--warning-soft);
  color: var(--warning-text);
  display: flex;
  align-items: center;
  justify-content: center;
}

.warning-content {
  flex: 1;
  min-width: 0;
}

.warning-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
  margin-bottom: 6px;
}

.warning-text {
  font-size: 13px;
  color: var(--text-muted);
  line-height: 1.6;
}

.warning-actions {
  flex-shrink: 0;
  align-self: center;
  display: flex;
  gap: 8px;
}

.confirm-btn.ghost {
  padding: 7px 18px;
  font-size: 13px;
  border-radius: 6px;
  border: 1px solid var(--border-strong);
  background: transparent;
  color: var(--text-secondary);
  cursor: pointer;
  transition: background 0.15s, color 0.15s;
}

.confirm-btn.ghost:hover {
  color: var(--text-primary);
  background: var(--bg-subtle);
}

.confirm-btn.primary {
  padding: 7px 18px;
  font-size: 13px;
  border-radius: 6px;
  border: none;
  background: var(--accent);
  color: var(--on-accent);
  cursor: pointer;
  transition: background 0.15s;
}

.confirm-btn.primary:hover {
  background: var(--accent-strong);
}

@keyframes dialogPop {
  0% { transform: scale(0.92); opacity: 0; }
  100% { transform: scale(1); opacity: 1; }
}
</style>
