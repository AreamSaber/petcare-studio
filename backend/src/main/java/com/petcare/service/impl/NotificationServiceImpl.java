package com.petcare.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.petcare.common.api.ErrorCode;
import com.petcare.common.api.PageResult;
import com.petcare.common.enums.NotificationCategory;
import com.petcare.common.enums.UserRole;
import com.petcare.common.exception.BusinessException;
import com.petcare.common.util.SecurityUtils;
import com.petcare.entity.SysNotification;
import com.petcare.entity.SysUser;
import com.petcare.mapper.SysNotificationMapper;
import com.petcare.mapper.SysUserMapper;
import com.petcare.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {

    private final SysNotificationMapper notificationMapper;
    private final SysUserMapper sysUserMapper;

    @Override
    public boolean send(Long userId, NotificationCategory category, String title, String content,
                        String bizType, Long bizId, String dedupeKey) {
        if (userId == null) {
            return false;
        }
        SysNotification entity = new SysNotification();
        entity.setUserId(userId);
        entity.setCategory(category.name());
        entity.setTitle(title);
        entity.setContent(content);
        entity.setBizType(bizType);
        entity.setBizId(bizId);
        entity.setIsRead(0);
        entity.setDedupeKey(dedupeKey);
        return notificationMapper.insertIgnore(entity) > 0;
    }

    @Override
    public void sendToAllAdmins(NotificationCategory category, String title, String content,
                                String bizType, Long bizId, String dedupeKeyPrefix) {
        List<SysUser> admins = sysUserMapper.selectList(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getRole, UserRole.ADMIN.name())
                .eq(SysUser::getStatus, 1));
        for (SysUser admin : admins) {
            String key = dedupeKeyPrefix == null ? null : dedupeKeyPrefix + ":ADMIN:" + admin.getId();
            send(admin.getId(), category, title, content, bizType, bizId, key);
        }
    }

    @Override
    public Map<String, Object> listMyNotifications(Boolean unreadOnly, long page, long size) {
        Long userId = SecurityUtils.getCurrentUserId();
        long safePage = Math.max(page, 1);
        long safeSize = Math.min(Math.max(size, 1), 100);

        LambdaQueryWrapper<SysNotification> wrapper = new LambdaQueryWrapper<SysNotification>()
                .eq(SysNotification::getUserId, userId)
                .orderByDesc(SysNotification::getCreatedAt, SysNotification::getId);
        if (Boolean.TRUE.equals(unreadOnly)) {
            wrapper.eq(SysNotification::getIsRead, 0);
        }

        Page<SysNotification> mpPage = notificationMapper.selectPage(new Page<>(safePage, safeSize), wrapper);
        long unreadCount = notificationMapper.selectCount(new LambdaQueryWrapper<SysNotification>()
                .eq(SysNotification::getUserId, userId)
                .eq(SysNotification::getIsRead, 0));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("pageData", PageResult.from(mpPage));
        result.put("unreadCount", unreadCount);
        return result;
    }

    @Override
    public void markRead(Long id) {
        Long userId = SecurityUtils.getCurrentUserId();
        SysNotification existing = notificationMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "通知不存在");
        }
        if (!userId.equals(existing.getUserId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        if (!Integer.valueOf(1).equals(existing.getIsRead())) {
            notificationMapper.update(null, new LambdaUpdateWrapper<SysNotification>()
                    .eq(SysNotification::getId, id)
                    .set(SysNotification::getIsRead, 1)
                    .set(SysNotification::getReadAt, LocalDateTime.now()));
        }
    }

    @Override
    public void markAllRead() {
        Long userId = SecurityUtils.getCurrentUserId();
        notificationMapper.update(null, new LambdaUpdateWrapper<SysNotification>()
                .eq(SysNotification::getUserId, userId)
                .eq(SysNotification::getIsRead, 0)
                .set(SysNotification::getIsRead, 1)
                .set(SysNotification::getReadAt, LocalDateTime.now()));
    }
}
