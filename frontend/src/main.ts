import { createApp } from 'vue'
import { createPinia } from 'pinia'
import naive from 'naive-ui'
import App from './App.vue'
import router from './router'
import { registerAuthHandlers } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import './style.css'

const app = createApp(App)
const pinia = createPinia()

app.use(pinia)
app.use(router)
app.use(naive)

const authStore = useAuthStore(pinia)

registerAuthHandlers({
  onTokenRefreshed(token) {
    authStore.setSession(token)
  },
  onAuthFailure() {
    authStore.logout()
    const current = router.currentRoute.value
    if (
      current.meta.requiresAuth &&
      current.path !== '/login' &&
      current.path !== '/register'
    ) {
      router.replace({
        path: '/login',
        query: { redirect: current.fullPath }
      })
    }
  }
})

app.mount('#app')
