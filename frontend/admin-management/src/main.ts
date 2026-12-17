import { createApp } from 'vue'
import { createPinia } from 'pinia'
import App from './App.vue'
import router from './router'
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
import '@cloud-brain/tokens'
import '@cloud-brain/tokens/element-overrides.scss'
import './assets/styles/layout.css'
import './assets/styles/management-ai.css'

const app = createApp(App)
app.use(createPinia())
app.use(router)
app.use(ElementPlus)
app.mount('#app')
