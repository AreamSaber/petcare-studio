import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { ACCESS_TOKEN_KEY, REFRESH_TOKEN_KEY } from '@/api/http'
import { getMeApi, loginApi, logoutApi, registerApi } from '@/api/auth'
import type { UserRole } from '@/types/enums'
import type { AuthToken, LoginPayload, RegisterPayload, UserProfile } from '@/types/models'
import { useNotificationStore } from './notification'
import { useBookingStore } from './booking'

export const useAuthStore = defineStore('auth', () => {
  const accessToken = ref<string>(localStorage.getItem(ACCESS_TOKEN_KEY) || '')
  const refreshToken = ref<string>(localStorage.getItem(REFRESH_TOKEN_KEY) || '')
  const user = ref<UserProfile | null>(null)
  const initialized = ref<boolean>(false)

  let inFlightFetchMe: Promise<UserProfile | null> | null = null
  let isLoggingOut = false

  const isLoggedIn = computed<boolean>(() => Boolean(accessToken.value && user.value))
  const role = computed<UserRole | null>(() => user.value?.role ?? null)
  const isOwner = computed<boolean>(() => role.value === 'OWNER')

  const homeRoute = computed<string>(() => {
    if (role.value === 'GROOMER') return '/groomer/workbench'
    if (role.value === 'ADMIN') return '/admin/dashboard'
    return '/home'
  })

  function hasRole(...roles: UserRole[]): boolean {
    return role.value !== null && roles.includes(role.value)
  }

  function setSession(token: AuthToken): void {
    accessToken.value = token.accessToken
    refreshToken.value = token.refreshToken
    if (token.user) {
      user.value = token.user
    }
    initialized.value = true
    localStorage.setItem(ACCESS_TOKEN_KEY, token.accessToken)
    localStorage.setItem(REFRESH_TOKEN_KEY, token.refreshToken)
  }

  function setUser(profile: UserProfile): void {
    user.value = profile
    initialized.value = true
  }

  function clearSession(): void {
    accessToken.value = ''
    refreshToken.value = ''
    user.value = null
    initialized.value = true
    localStorage.removeItem(ACCESS_TOKEN_KEY)
    localStorage.removeItem(REFRESH_TOKEN_KEY)
  }

  async function fetchMe(): Promise<UserProfile | null> {
    const storedToken = localStorage.getItem(ACCESS_TOKEN_KEY) || accessToken.value
    if (!storedToken) {
      clearSession()
      return null
    }
    accessToken.value = storedToken

    if (inFlightFetchMe) {
      return inFlightFetchMe
    }

    inFlightFetchMe = (async () => {
      try {
        const profile = await getMeApi({ silentError: true })
        user.value = profile
        accessToken.value = localStorage.getItem(ACCESS_TOKEN_KEY) || accessToken.value
        refreshToken.value = localStorage.getItem(REFRESH_TOKEN_KEY) || refreshToken.value
        initialized.value = true
        return profile
      } catch (err) {
        clearSession()
        throw err
      } finally {
        inFlightFetchMe = null
      }
    })()

    return inFlightFetchMe
  }

  async function login(payload: LoginPayload): Promise<AuthToken> {
    const token = await loginApi(payload)
    setSession(token)
    return token
  }

  async function register(payload: RegisterPayload): Promise<AuthToken> {
    const token = await registerApi(payload)
    setSession(token)
    return token
  }

  async function logout(): Promise<void> {
    if (isLoggingOut) return
    isLoggingOut = true
    try {
      const hasStoredToken = Boolean(localStorage.getItem(ACCESS_TOKEN_KEY))
      if (accessToken.value && hasStoredToken) {
        try {
          await logoutApi()
        } catch {
          // Ignore logout API errors so local session cleanup always completes
        }
      }
    } finally {
      clearSession()
      useNotificationStore().reset()
      useBookingStore().reset()
      isLoggingOut = false
    }
  }

  return {
    accessToken,
    refreshToken,
    user,
    initialized,
    isLoggedIn,
    role,
    isOwner,
    homeRoute,
    hasRole,
    setSession,
    setUser,
    clearSession,
    fetchMe,
    login,
    register,
    logout
  }
})
