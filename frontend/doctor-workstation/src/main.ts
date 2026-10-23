import { createApp } from 'vue'
import { createPinia } from 'pinia'
import App from './App.vue'
import router from './router'
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
import './assets/styles/design-tokens.css'
import './assets/styles/element-overrides.scss'
import { consumeLandingSessionHandoff } from './api/sessionHandoff'

// Must run before createRouter's auth guard evaluates the initial URL.
consumeLandingSessionHandoff()

const app = createApp(App)
app.use(createPinia())
app.use(router)
app.use(ElementPlus)
app.mount('#app')
