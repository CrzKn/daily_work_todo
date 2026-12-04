<script setup>
import { computed } from 'vue'
import { THEMES, setTheme, theme } from '../theme/theme'

const lightThemes = computed(() => THEMES.filter((t) => t.mode === 'light'))
const darkThemes = computed(() => THEMES.filter((t) => t.mode === 'dark'))
</script>

<template>
  <div class="theme-page">
    <section class="panel">
      <h2 class="panel-title">配色主题</h2>
      <p class="panel-desc">在纯白、墨黑两套配色之间切换，选择后立即生效并自动保存。</p>

      <div class="theme-divider"></div>

      <div class="theme-group">
        <div class="group-label">浅色模式下使用</div>
        <div class="group-cards">
          <button
            v-for="t in lightThemes"
            :key="t.id"
            type="button"
            class="theme-card"
            :class="{ selected: theme === t.id }"
            :aria-pressed="theme === t.id"
            @click="setTheme(t.id)"
          >
            <span class="card-preview" :class="`preview-${t.mode}`">
              <span class="pv-side">
                <span class="pv-line pv-w50"></span>
                <span class="pv-line pv-w30"></span>
                <span class="pv-line pv-w40"></span>
              </span>
              <span class="pv-main">
                <span class="pv-line pv-strong pv-w60"></span>
                <span class="pv-line pv-w80"></span>
                <span class="pv-line pv-w70"></span>
              </span>
              <span class="pv-dot"></span>
            </span>
            <span class="card-name">{{ t.name }}</span>
          </button>
        </div>
      </div>

      <div class="theme-group">
        <div class="group-label">深色模式下使用</div>
        <div class="group-cards">
          <button
            v-for="t in darkThemes"
            :key="t.id"
            type="button"
            class="theme-card"
            :class="{ selected: theme === t.id }"
            :aria-pressed="theme === t.id"
            @click="setTheme(t.id)"
          >
            <span class="card-preview" :class="`preview-${t.mode}`">
              <span class="pv-side">
                <span class="pv-line pv-w50"></span>
                <span class="pv-line pv-w30"></span>
                <span class="pv-line pv-w40"></span>
              </span>
              <span class="pv-main">
                <span class="pv-line pv-strong pv-w60"></span>
                <span class="pv-line pv-w80"></span>
                <span class="pv-line pv-w70"></span>
              </span>
              <span class="pv-dot"></span>
            </span>
            <span class="card-name">{{ t.name }}</span>
          </button>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.theme-page {
  padding: 24px;
  height: 100%;
  box-sizing: border-box;
  overflow-y: auto;
}

.panel {
  background: var(--bg-card);
  border-radius: 8px;
  padding: 20px;
  box-shadow: var(--shadow-panel);
}

.panel-title {
  margin: 0;
  font-size: 20px;
  color: var(--text-primary);
}

.panel-desc {
  margin: 8px 0 0;
  font-size: 13px;
  color: var(--text-muted);
}

.theme-divider {
  height: 1px;
  margin: 16px -20px;
  background: var(--border-weak);
}

.theme-group + .theme-group {
  margin-top: 20px;
}

.group-label {
  margin-bottom: 10px;
  font-size: 13px;
  color: var(--text-regular);
}

.group-cards {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
}

.theme-card {
  width: 200px;
  padding: 0;
  font-family: inherit;
  background: none;
  border: none;
  cursor: pointer;
  text-align: center;
}

.card-preview {
  display: block;
  position: relative;
  height: 108px;
  border-radius: 10px;
  border: 2px solid var(--border);
  overflow: hidden;
  transition: border-color 0.15s, box-shadow 0.15s;
}

.theme-card:hover .card-preview {
  border-color: var(--border-strong);
}

.theme-card.selected .card-preview {
  border-color: var(--accent);
  box-shadow: var(--ring-accent);
}

.card-name {
  display: block;
  margin-top: 8px;
  font-size: 14px;
  color: var(--text-primary);
}

.theme-card.selected .card-name {
  font-weight: 600;
}

/* 卡片内迷你页面预览使用固定颜色，分别代表浅色/深色主题的实际外观 */
.pv-side {
  position: absolute;
  left: 0;
  top: 0;
  bottom: 0;
  width: 30%;
  padding: 12px 8px;
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.pv-main {
  position: absolute;
  left: 30%;
  right: 0;
  top: 0;
  bottom: 0;
  padding: 14px 12px;
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.pv-line {
  height: 6px;
  border-radius: 3px;
}

.pv-strong {
  height: 8px;
}

.pv-w30 { width: 30%; }
.pv-w40 { width: 40%; }
.pv-w50 { width: 50%; }
.pv-w60 { width: 60%; }
.pv-w70 { width: 70%; }
.pv-w80 { width: 80%; }

.pv-dot {
  position: absolute;
  right: 10px;
  bottom: 10px;
  width: 10px;
  height: 10px;
  border-radius: 50%;
}

.preview-light { background: #ffffff; }
.preview-light .pv-side { background: #f3f4f6; }
.preview-light .pv-side .pv-line { background: #d1d5db; }
.preview-light .pv-main .pv-line { background: #e5e7eb; }
.preview-light .pv-main .pv-strong { background: #9ca3af; }
.preview-light .pv-dot { background: #b45309; }

.preview-dark { background: #1f2937; }
.preview-dark .pv-side { background: #111827; }
.preview-dark .pv-side .pv-line { background: #4b5563; }
.preview-dark .pv-main .pv-line { background: #374151; }
.preview-dark .pv-main .pv-strong { background: #9ca3af; }
.preview-dark .pv-dot { background: #60a5fa; }
</style>
