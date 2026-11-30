package com.petcare.service;

import com.petcare.common.enums.NotificationCategory;

import java.util.Map;

public interface NotificationService {

    boolean send(Long userId, NotificationCategory category, String title, String content,
                 String bizType, Long bizId, String dedupeKey);

    void sendToAllAdmins(NotificationCategory category, String title, String content,
                         String bizType, Long bizId, String dedupeKeyPrefix);

    Map<String, Object> listMyNotifications(Boolean unreadOnly, long page, long size);

    void markRead(Long id);

    void markAllRead();
}
