import type { AxiosRequestConfig } from 'axios'
import { httpGet, httpPost, httpPut } from './http'
import type {
  AuthToken,
  ChangePasswordPayload,
  LoginPayload,
  RegisterPayload,
  UpdateProfilePayload,
  UserProfile
} from '@/types/models'

export function loginApi(payload: LoginPayload): Promise<AuthToken> {
  return httpPost<AuthToken>('/auth/login', payload, { skipAuthRefresh: true })
}

export function registerApi(payload: RegisterPayload): Promise<AuthToken> {
  return httpPost<AuthToken>('/auth/register', payload, { skipAuthRefresh: true })
}

export function refreshTokenApi(refreshToken: string): Promise<AuthToken> {
  return httpPost<AuthToken>(
    '/auth/refresh',
    { refreshToken },
    { skipAuthRefresh: true, silentError: true }
  )
}

export function logoutApi(): Promise<void> {
  return httpPost<void>('/auth/logout', undefined, {
    skipAuthRefresh: true,
    silentError: true
  })
}

export function getMeApi(config?: AxiosRequestConfig): Promise<UserProfile> {
  return httpGet<UserProfile>('/users/me', config)
}

export function updateMeApi(payload: UpdateProfilePayload): Promise<UserProfile> {
  return httpPut<UserProfile>('/users/me', payload)
}

export function changePasswordApi(payload: ChangePasswordPayload): Promise<AuthToken> {
  return httpPut<AuthToken>('/users/me/password', payload)
}
