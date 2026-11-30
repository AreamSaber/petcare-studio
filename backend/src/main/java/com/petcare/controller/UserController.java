package com.petcare.controller;

import com.petcare.common.api.Result;
import com.petcare.dto.auth.ChangePasswordRequest;
import com.petcare.dto.auth.UpdateProfileRequest;
import com.petcare.service.AuthService;
import com.petcare.vo.auth.AuthTokenVO;
import com.petcare.vo.auth.UserProfileVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "当前用户资料", description = "个人信息读取、修改与改密")
@RestController
@RequestMapping("/api/v1/users/me")
@RequiredArgsConstructor
public class UserController {

    private final AuthService authService;

    @Operation(summary = "获取当前登录用户信息")
    @GetMapping
    public Result<UserProfileVO> getMe() {
        return Result.ok(authService.getCurrentProfile());
    }

    @Operation(summary = "修改个人昵称与头像")
    @PutMapping
    public Result<UserProfileVO> updateMe(@Valid @RequestBody UpdateProfileRequest request) {
        return Result.ok(authService.updateCurrentProfile(request));
    }

    @Operation(summary = "修改登录密码")
    @PutMapping("/password")
    public Result<AuthTokenVO> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        return Result.ok(authService.changePassword(request));
    }
}
