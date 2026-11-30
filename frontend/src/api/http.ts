import axios, { AxiosError, AxiosHeaders, type AxiosRequestConfig } from 'axios'
import { createDiscreteApi } from 'naive-ui'
import { petCareThemeOverrides } from '@/theme/themeOverrides'
import { ApiError, ERROR_CODES, type ApiResult } from '@/types/api'
import type { AuthToken } from '@/types/models'

declare module 'axios' {
  export interface AxiosRequestConfig {
    silentError?: boolean
    _retry?: boolean
    skipAuthRefresh?: boolean
  }
}

export const ACCESS_TOKEN_KEY = 'petcare_access_token'
export const REFRESH_TOKEN_KEY = 'petcare_refresh_token'

const { message: discreteMessage } = createDiscreteApi(['message'], {
  configProviderProps: {
    themeOverrides: petCareThemeOverrides
  }
})

export { discreteMessage }

export interface HttpAuthHandlers {
  onTokenRefreshed?: (token: AuthToken) => void
  onAuthFailure?: () => void
}

let authHandlers: HttpAuthHandlers = {}

export function registerAuthHandlers(handlers: HttpAuthHandlers): void {
  authHandlers = handlers
}

interface PendingQueueEntry {
  resolve: (newAccessToken: string) => void
  reject: (reason: unknown) => void
}

let isRefreshing = false
let pendingQueue: PendingQueueEntry[] = []

function setAuthorizationHeader(config: AxiosRequestConfig, token: string): void {
  const bearer = `Bearer ${token}`
  if (!config.headers) {
    config.headers = new AxiosHeaders({ Authorization: bearer })
    return
  }
  const hdrs = config.headers as unknown as AxiosHeaders
  if (config.headers instanceof AxiosHeaders || typeof hdrs.set === 'function') {
    hdrs.set('Authorization', bearer)
  } else {
    ;(config.headers as Record<string, unknown>).Authorization = bearer
  }
}

function flushPendingQueue(error: unknown, newAccessToken: string | null): void {
  const queue = pendingQueue
  pendingQueue = []
  for (const entry of queue) {
    if (error || !newAccessToken) {
      entry.reject(error)
    } else {
      entry.resolve(newAccessToken)
    }
  }
}

function clearTokensAndNotifyFailure(): void {
  localStorage.removeItem(ACCESS_TOKEN_KEY)
  localStorage.removeItem(REFRESH_TOKEN_KEY)
  if (authHandlers.onAuthFailure) {
    authHandlers.onAuthFailure()
  } else if (typeof window !== 'undefined' && !window.location.pathname.startsWith('/login')) {
    const redirect = encodeURIComponent(window.location.pathname + window.location.search)
    window.location.assign(`/login?redirect=${redirect}`)
  }
}

export const http = axios.create({
  baseURL: '/api/v1',
  timeout: 20000
})

http.interceptors.request.use(
  (config) => {
    const token = localStorage.getItem(ACCESS_TOKEN_KEY)
    if (token) {
      setAuthorizationHeader(config, token)
    }
    return config
  },
  (error) => Promise.reject(error)
)

http.interceptors.response.use(
  (response) => {
    const payload = response.data as Partial<ApiResult<unknown>> | undefined
    if (payload && typeof payload === 'object' && typeof payload.code === 'number') {
      if (payload.code === ERROR_CODES.SUCCESS) {
        return payload.data as never
      }
      const apiErr = new ApiError(
        payload.code,
        payload.message || '请求处理失败',
        response.status
      )
      if (!response.config.silentError) {
        discreteMessage.error(apiErr.message)
      }
      return Promise.reject(apiErr)
    }
    return response.data
  },
  async (error: unknown) => {
    if (error instanceof ApiError) {
      return Promise.reject(error)
    }

    const axiosError = error as AxiosError<Partial<ApiResult<unknown>>>
    const originalConfig = axiosError.config
    const httpStatus = axiosError.response?.status ?? 0
    const reqUrl = originalConfig?.url ?? ''

    const isAuthBypassUrl =
      reqUrl.includes('/auth/refresh') ||
      reqUrl.includes('/auth/login') ||
      reqUrl.includes('/auth/register') ||
      reqUrl.includes('/auth/logout') ||
      Boolean(originalConfig?.skipAuthRefresh)

    // HTTP 401 single-flight refresh lock (never queues /auth/refresh itself)
    if (httpStatus === 401 && originalConfig && !originalConfig._retry && !isAuthBypassUrl) {
      const refreshToken = localStorage.getItem(REFRESH_TOKEN_KEY)
      if (!refreshToken) {
        clearTokensAndNotifyFailure()
        const unauthErr = new ApiError(
          ERROR_CODES.UNAUTHORIZED,
          axiosError.response?.data?.message || '请先登录后再继续操作',
          401
        )
        return Promise.reject(unauthErr)
      }

      if (isRefreshing) {
        return new Promise((resolve, reject) => {
          pendingQueue.push({
            resolve: (newAccessToken: string) => {
              originalConfig._retry = true
              setAuthorizationHeader(originalConfig, newAccessToken)
              resolve(http(originalConfig))
            },
            reject
          })
        })
      }

      isRefreshing = true
      originalConfig._retry = true

      try {
        const refreshRes = await axios.post<ApiResult<AuthToken>>(
          '/api/v1/auth/refresh',
          { refreshToken },
          { timeout: 15000 }
        )

        const body = refreshRes.data
        if (!body || body.code !== ERROR_CODES.SUCCESS || !body.data?.accessToken) {
          throw new ApiError(
            body?.code ?? ERROR_CODES.REFRESH_TOKEN_INVALID,
            body?.message || '登录状态已过期，请重新登录',
            401
          )
        }

        const newTokenData = body.data
        localStorage.setItem(ACCESS_TOKEN_KEY, newTokenData.accessToken)
        localStorage.setItem(REFRESH_TOKEN_KEY, newTokenData.refreshToken)
        authHandlers.onTokenRefreshed?.(newTokenData)

        flushPendingQueue(null, newTokenData.accessToken)

        setAuthorizationHeader(originalConfig, newTokenData.accessToken)
        return http(originalConfig)
      } catch (refreshError) {
        const failErr =
          refreshError instanceof ApiError
            ? refreshError
            : new ApiError(ERROR_CODES.REFRESH_TOKEN_INVALID, '登录状态已过期，请重新登录', 401)
        flushPendingQueue(failErr, null)
        clearTokensAndNotifyFailure()
        if (!originalConfig.silentError) {
          discreteMessage.warning(failErr.message)
        }
        return Promise.reject(failErr)
      } finally {
        isRefreshing = false
      }
    }

    const resData = axiosError.response?.data
    const errCode =
      typeof resData?.code === 'number'
        ? resData.code
        : httpStatus || ERROR_CODES.INTERNAL_ERROR
    const errMsg =
      resData?.message ||
      (axiosError.code === 'ECONNABORTED'
        ? '请求超时，请稍后重试'
        : httpStatus === 0
          ? '网络连接失败，请稍后重试'
          : '服务处理异常，请稍后重试')

    const apiErr = new ApiError(errCode, errMsg, httpStatus)
    if (!originalConfig?.silentError) {
      discreteMessage.error(errMsg)
    }
    return Promise.reject(apiErr)
  }
)

export function httpGet<T>(url: string, config?: AxiosRequestConfig): Promise<T> {
  return http.get(url, config) as unknown as Promise<T>
}

export function httpPost<T>(
  url: string,
  data?: unknown,
  config?: AxiosRequestConfig
): Promise<T> {
  return http.post(url, data, config) as unknown as Promise<T>
}

export function httpPut<T>(
  url: string,
  data?: unknown,
  config?: AxiosRequestConfig
): Promise<T> {
  return http.put(url, data, config) as unknown as Promise<T>
}

export function httpDelete<T>(url: string, config?: AxiosRequestConfig): Promise<T> {
  return http.delete(url, config) as unknown as Promise<T>
}

export default http
