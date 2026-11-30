package com.petcare.controller;

import com.petcare.aspect.AuditLog;
import com.petcare.common.api.PageResult;
import com.petcare.common.api.Result;
import com.petcare.dto.ops.ReviewAndAdminDtos.AdminUserVO;
import com.petcare.dto.ops.ReviewAndAdminDtos.ResetPasswordRequest;
import com.petcare.dto.ops.ReviewAndAdminDtos.UserStatusRequest;
import com.petcare.service.ReviewAndAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "管理员-用户账号管理", description = "全平台用户检索、账号启停与密码重置")
@RestController
@RequestMapping("/api/v1/admin/users")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminUserController {

    private final ReviewAndAdminService reviewAndAdminService;

    @Operation(summary = "分页检索全平台用户列表")
    @GetMapping
    public Result<PageResult<AdminUserVO>> pageUsers(
            @RequestParam(required = false) String role,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size) {
        return Result.ok(reviewAndAdminService.pageUsers(role, status, keyword, page, size));
    }

    @Operation(summary = "启用或禁用用户账号（禁止禁用当前管理员自身）")
    @AuditLog(module = "USER", action = "UPDATE_USER_STATUS")
    @PutMapping("/{id}/status")
    public Result<AdminUserVO> updateUserStatus(
            @PathVariable Long id,
            @Valid @RequestBody UserStatusRequest request) {
        return Result.ok(reviewAndAdminService.updateUserStatus(id, request));
    }

    @Operation(summary = "管理员重置用户登录密码")
    @AuditLog(module = "USER", action = "RESET_USER_PASSWORD")
    @PutMapping("/{id}/reset-password")
    public Result<Void> resetUserPassword(
            @PathVariable Long id,
            @Valid @RequestBody ResetPasswordRequest request) {
        reviewAndAdminService.resetUserPassword(id, request);
        return Result.ok();
    }
}
