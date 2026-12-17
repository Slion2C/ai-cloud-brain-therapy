import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { consumeLandingSessionHandoff } from './api/client'
import App from './App.vue'
import router from './router'
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
import animate from './directives/animate'
import '@cloud-brain/tokens'
import '@cloud-brain/tokens/themes/patient.css'
import '@cloud-brain/tokens/element-overrides.scss'
import './assets/styles/base.css'
import './assets/styles/components.css'
import './assets/styles/transitions.css'
import './assets/styles/patient-portal.css'

// Run before mounting so the router guard sees a transferred patient token.
consumeLandingSessionHandoff()

const app = createApp(App)
app.use(createPinia())
app.directive('animate', animate)
app.use(router)
app.use(ElementPlus)
app.mount('#app')
