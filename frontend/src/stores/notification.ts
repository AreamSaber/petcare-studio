import { ref } from 'vue'
import { defineStore } from 'pinia'
import {
  listNotificationsApi,
  markAllNotificationsReadApi,
  markNotificationReadApi,
  type NotificationListQuery
} from '@/api/notification'
import type { SysNotification } from '@/types/models'

export const useNotificationStore = defineStore('notification', () => {
  const unreadCount = ref<number>(0)
  const items = ref<SysNotification[]>([])
  const total = ref<number>(0)
  const page = ref<number>(1)
  const size = ref<number>(20)
  const unreadOnly = ref<boolean>(false)
  const loading = ref<boolean>(false)
  const drawerOpen = ref<boolean>(false)

  async function fetchList(params?: NotificationListQuery): Promise<void> {
    if (params?.unreadOnly !== undefined) {
      unreadOnly.value = params.unreadOnly
    }
    if (params?.page !== undefined) {
      page.value = params.page
    }
    if (params?.size !== undefined) {
      size.value = params.size
    }

    loading.value = true
    try {
      const res = await listNotificationsApi({
        unreadOnly: unreadOnly.value || undefined,
        page: page.value,
        size: size.value
      })
      items.value = res.pageData.records
      total.value = res.pageData.total
      unreadCount.value = res.unreadCount
    } finally {
      loading.value = false
    }
  }

  async function refreshUnread(): Promise<void> {
    try {
      const res = await listNotificationsApi({ page: 1, size: 1 }, { silentError: true })
      unreadCount.value = res.unreadCount
    } catch {
      // Ignore silent background unread polling errors
    }
  }

  async function markRead(id: number): Promise<void> {
    const target = items.value.find((item) => item.id === id)
    if (target && target.isRead === 1) {
      return
    }
    await markNotificationReadApi(id)
    if (target) {
      target.isRead = 1
      target.readAt = new Date().toISOString()
    }
    unreadCount.value = Math.max(0, unreadCount.value - 1)
    if (unreadOnly.value) {
      items.value = items.value.filter((item) => item.id !== id)
      total.value = Math.max(0, total.value - 1)
    }
  }

  async function markAllRead(): Promise<void> {
    await markAllNotificationsReadApi()
    const now = new Date().toISOString()
    items.value = items.value.map((item) => ({
      ...item,
      isRead: 1,
      readAt: item.readAt ?? now
    }))
    unreadCount.value = 0
    if (unreadOnly.value) {
      items.value = []
      total.value = 0
    }
  }

  function reset(): void {
    unreadCount.value = 0
    items.value = []
    total.value = 0
    page.value = 1
    unreadOnly.value = false
    loading.value = false
    drawerOpen.value = false
  }

  return {
    unreadCount,
    items,
    total,
    page,
    size,
    unreadOnly,
    loading,
    drawerOpen,
    fetchList,
    refreshUnread,
    markRead,
    markAllRead,
    reset
  }
})
