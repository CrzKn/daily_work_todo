import { createApp } from 'vue'
import App from './App.vue'
import { initTheme } from './theme/theme'

// 挂载前先应用已保存的主题，避免深色用户首帧闪白
initTheme()

createApp(App).mount('#app')
