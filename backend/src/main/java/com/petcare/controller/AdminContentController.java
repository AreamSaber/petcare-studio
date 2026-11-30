package com.petcare.controller;

import com.petcare.aspect.AuditLog;
import com.petcare.common.api.Result;
import com.petcare.dto.ops.ReviewAndAdminDtos.BannerNoticeRequest;
import com.petcare.entity.SysBannerNotice;
import com.petcare.service.ReviewAndAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "管理员-轮播图与门店公告管理", description = "首页轮播图与门店公告增删改查")
@RestController
@RequestMapping("/api/v1/admin/banners-notices")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminContentController {

    private final ReviewAndAdminService reviewAndAdminService;

    @Operation(summary = "查询轮播图与门店公告列表")
    @GetMapping
    public Result<List<SysBannerNotice>> list(
            @RequestParam(required = false) String contentType,
            @RequestParam(required = false) Integer status) {
        return Result.ok(reviewAndAdminService.listBannersNotices(contentType, status));
    }

    @Operation(summary = "新增轮播图或门店公告")
    @AuditLog(module = "CONTENT", action = "CREATE_BANNER_NOTICE")
    @PostMapping
    public Result<SysBannerNotice> create(@Valid @RequestBody BannerNoticeRequest request) {
        return Result.ok(reviewAndAdminService.createBannerNotice(request));
    }

    @Operation(summary = "更新轮播图或门店公告")
    @AuditLog(module = "CONTENT", action = "UPDATE_BANNER_NOTICE")
    @PutMapping("/{id}")
    public Result<SysBannerNotice> update(
            @PathVariable Long id,
            @Valid @RequestBody BannerNoticeRequest request) {
        return Result.ok(reviewAndAdminService.updateBannerNotice(id, request));
    }

    @Operation(summary = "删除轮播图或门店公告")
    @AuditLog(module = "CONTENT", action = "DELETE_BANNER_NOTICE")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        reviewAndAdminService.deleteBannerNotice(id);
        return Result.ok();
    }
}
