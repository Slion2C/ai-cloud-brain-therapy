import { createApp } from 'vue'
import App from './App.vue'
import router from './router'
import animate from './directives/animate.js'
import './assets/styles/design-tokens.css'
import './assets/styles/base.css'
import './assets/styles/components.css'
import './assets/styles/transitions.css'

const app = createApp(App)
app.directive('animate', animate)
app.use(router)
app.mount('#app')
