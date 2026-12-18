<script setup>
import Home from './views/Home.vue'
</script>

<template>
  <Home />
</template>

<style>
/* 全局主题变量：根节点 data-theme 在 light（纯白）/ dark（墨黑）间切换，
   变量定义在 :root 上，保证 Teleport 到 body 的弹窗、浮层同样继承 */
:root {
  color-scheme: light;

  /* 背景 */
  --bg-page: #f3f4f6;
  --bg-card: #ffffff;
  --bg-subtle: #f9fafb;
  --bg-muted: #f3f4f6;

  /* 文字 */
  --text-primary: #111827;
  --text-secondary: #374151;
  --text-regular: #4b5563;
  --text-muted: #6b7280;
  --text-faint: #9ca3af;

  /* 边框 */
  --border: #e5e7eb;
  --border-weak: #f3f4f6;
  --border-strong: #d1d5db;
  --border-stronger: #9ca3af;

  /* 侧边栏 */
  --sidebar-bg: #1f2937;
  --sidebar-text: #e5e7eb;
  --sidebar-hover: #374151;
  --sidebar-border: #374151;

  /* 主题色（两套配色共用） */
  --accent: #3b82f6;
  --accent-strong: #2563eb;
  --on-accent: #ffffff;
  --accent-soft: #eff6ff;
  --accent-soft-strong: #dbeafe;
  --accent-soft-border: #bfdbfe;
  --accent-border-strong: #93c5fd;
  --accent-text: #1d4ed8;

  /* 状态色 */
  --danger: #ef4444;
  --error-text: #dc2626;
  --error-text-strong: #b91c1c;
  --error-soft: #fef2f2;
  --error-soft-strong: #fee2e2;
  --error-soft-border: #fecaca;
  --error-border-strong: #fca5a5;
  --success-text: #16a34a;
  --warning-text: #d97706;
  --warning-soft: #fef3c7;

  /* 浮层与弹窗 */
  --mask: rgba(15, 23, 42, 0.45);
  --tooltip-bg: #1f2937;
  --tooltip-text: #ffffff;
  --sel-strong-bg: #111827;
  --sel-strong-text: #ffffff;

  /* 阴影 */
  --ring-accent: 0 0 0 3px rgba(59, 130, 246, 0.15);
  --shadow-card: 0 1px 2px rgba(0, 0, 0, 0.04);
  --shadow-card-hover: 0 2px 6px rgba(0, 0, 0, 0.08);
  --shadow-panel: 0 1px 3px rgba(0, 0, 0, 0.08);
  --shadow-pop: 0 12px 28px rgba(0, 0, 0, 0.16);
  --shadow-modal: 0 12px 32px rgba(0, 0, 0, 0.2);
  --shadow-tooltip: 0 6px 18px rgba(0, 0, 0, 0.2);
  --shadow-switch-knob: 0 1px 2px rgba(0, 0, 0, 0.2);

  /* 滚动条 */
  --scrollbar-thumb: #cbd5e1;
  --scrollbar-thumb-hover: #94a3b8;
}

:root[data-theme='dark'] {
  color-scheme: dark;

  --bg-page: #111827;
  --bg-card: #1f2937;
  --bg-subtle: #273244;
  --bg-muted: #273244;

  --text-primary: #f3f4f6;
  --text-secondary: #e5e7eb;
  --text-regular: #d1d5db;
  --text-muted: #9ca3af;
  --text-faint: #6b7280;

  --border: #374151;
  --border-weak: #2b3648;
  --border-strong: #4b5563;
  --border-stronger: #6b7280;

  --sidebar-bg: #0b1220;
  --sidebar-text: #e5e7eb;
  --sidebar-hover: #1f2937;
  --sidebar-border: #1f2937;

  --accent-soft: rgba(59, 130, 246, 0.16);
  --accent-soft-strong: rgba(59, 130, 246, 0.28);
  --accent-soft-border: rgba(59, 130, 246, 0.45);
  --accent-border-strong: rgba(147, 197, 253, 0.55);
  --accent-text: #93c5fd;

  --error-text: #f87171;
  --error-text-strong: #fca5a5;
  --error-soft: rgba(239, 68, 68, 0.14);
  --error-soft-strong: rgba(239, 68, 68, 0.26);
  --error-soft-border: rgba(239, 68, 68, 0.4);
  --error-border-strong: rgba(248, 113, 113, 0.55);
  --success-text: #4ade80;
  --warning-text: #fbbf24;
  --warning-soft: rgba(245, 158, 11, 0.14);

  --mask: rgba(0, 0, 0, 0.6);
  --tooltip-bg: #e5e7eb;
  --tooltip-text: #111827;
  --sel-strong-bg: #e5e7eb;
  --sel-strong-text: #111827;

  --ring-accent: 0 0 0 3px rgba(59, 130, 246, 0.25);
  --shadow-card: 0 1px 2px rgba(0, 0, 0, 0.4);
  --shadow-card-hover: 0 2px 6px rgba(0, 0, 0, 0.5);
  --shadow-panel: 0 1px 3px rgba(0, 0, 0, 0.5);
  --shadow-pop: 0 12px 28px rgba(0, 0, 0, 0.6);
  --shadow-modal: 0 12px 32px rgba(0, 0, 0, 0.65);
  --shadow-tooltip: 0 6px 18px rgba(0, 0, 0, 0.5);

  /* 滚动条 */
  --scrollbar-thumb: #4b5563;
  --scrollbar-thumb-hover: #6b7280;
}

body {
  margin: 0;
  font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', 'PingFang SC', 'Microsoft YaHei',
    sans-serif;
  background: var(--bg-page);
  color: var(--text-primary);
}

/* 全局滚动条：10px 细胶囊、透明槽、无箭头按钮，浅色/深色随主题变量切换。
   仅使用 ::-webkit-scrollbar，不叠加 scrollbar-width/scrollbar-color（Chrome 121+ 会让 webkit 规则失效） */
::-webkit-scrollbar {
  width: 10px;
  height: 10px;
}

::-webkit-scrollbar-track {
  background: transparent;
}

::-webkit-scrollbar-thumb {
  background: var(--scrollbar-thumb);
  background-clip: content-box;
  border: 2px solid transparent;
  border-radius: 999px;
}

::-webkit-scrollbar-thumb:hover {
  background: var(--scrollbar-thumb-hover);
  background-clip: content-box;
}

::-webkit-scrollbar-corner {
  background: transparent;
}

::-webkit-scrollbar-button {
  display: none;
}
</style>
