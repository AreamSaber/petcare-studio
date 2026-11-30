import type { AxiosRequestConfig } from 'axios'
import { httpGet, httpPut } from './http'
import type { NotificationListData } from '@/types/models'

export interface NotificationListQuery {
  unreadOnly?: boolean
  page?: number
  size?: number
}

export function listNotificationsApi(
  params?: NotificationListQuery,
  config?: AxiosRequestConfig
): Promise<NotificationListData> {
  return httpGet<NotificationListData>('/notifications', { ...config, params })
}

export function markNotificationReadApi(id: number): Promise<void> {
  return httpPut<void>(`/notifications/${id}/read`)
}

export function markAllNotificationsReadApi(): Promise<void> {
  return httpPut<void>('/notifications/read-all')
}
