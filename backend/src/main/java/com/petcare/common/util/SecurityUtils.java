package com.petcare.common.util;

import com.petcare.common.api.ErrorCode;
import com.petcare.common.enums.UserRole;
import com.petcare.common.exception.BusinessException;
import com.petcare.security.LoginUser;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static LoginUser getCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof LoginUser loginUser)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        return loginUser;
    }

    public static LoginUser getCurrentUserOrNull() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof LoginUser loginUser) {
            return loginUser;
        }
        return null;
    }

    public static Long getCurrentUserId() {
        return getCurrentUser().getUserId();
    }

    public static String getCurrentRole() {
        return getCurrentUser().getRole();
    }

    public static boolean isAdmin() {
        LoginUser user = getCurrentUserOrNull();
        return user != null && UserRole.ADMIN.name().equals(user.getRole());
    }

    public static boolean isGroomer() {
        LoginUser user = getCurrentUserOrNull();
        return user != null && UserRole.GROOMER.name().equals(user.getRole());
    }

    public static boolean isOwner() {
        LoginUser user = getCurrentUserOrNull();
        return user != null && UserRole.OWNER.name().equals(user.getRole());
    }

    public static void assertOwnerOrAdmin(Long ownerId) {
        LoginUser current = getCurrentUser();
        if (UserRole.ADMIN.name().equals(current.getRole())) {
            return;
        }
        if (!current.getUserId().equals(ownerId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
    }

    public static void assertGroomerOrAdmin(Long groomerId) {
        LoginUser current = getCurrentUser();
        if (UserRole.ADMIN.name().equals(current.getRole())) {
            return;
        }
        if (current.getGroomerId() == null || !current.getGroomerId().equals(groomerId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
    }
}
