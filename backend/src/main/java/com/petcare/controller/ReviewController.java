package com.petcare.controller;

import com.petcare.aspect.AuditLog;
import com.petcare.common.api.PageResult;
import com.petcare.common.api.Result;
import com.petcare.dto.ops.ReviewAndAdminDtos.AdminReviewVO;
import com.petcare.dto.ops.ReviewAndAdminDtos.CreateReviewRequest;
import com.petcare.dto.ops.ReviewAndAdminDtos.ReviewReplyRequest;
import com.petcare.dto.ops.ReviewAndAdminDtos.ReviewVisibilityRequest;
import com.petcare.service.ReviewAndAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "服务评价与评价管理", description = "宠物主提交服务评价及管理员评价检索、回复与显隐控制")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ReviewController {

    private final ReviewAndAdminService reviewAndAdminService;

    @Operation(summary = "宠物主对已完成订单提交服务评分与图文评价")
    @PreAuthorize("hasRole('OWNER')")
    @PostMapping("/appointments/{id}/review")
    public Result<AdminReviewVO> submitReview(
            @PathVariable Long id,
            @Valid @RequestBody CreateReviewRequest request) {
        return Result.ok(reviewAndAdminService.submitReview(id, request));
    }

    @Operation(summary = "管理员分页检索全店服务评价")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/admin/reviews")
    public Result<PageResult<AdminReviewVO>> pageAdminReviews(
            @RequestParam(required = false) Long groomerId,
            @RequestParam(required = false) Integer visible,
            @RequestParam(required = false) Integer minRating,
            @RequestParam(required = false) Boolean replied,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size) {
        return Result.ok(reviewAndAdminService.pageAdminReviews(
                groomerId, visible, minRating, replied, keyword, page, size));
    }

    @Operation(summary = "管理员以门店身份回复评价")
    @PreAuthorize("hasRole('ADMIN')")
    @AuditLog(module = "REVIEW", action = "REPLY_REVIEW")
    @PutMapping("/admin/reviews/{id}/reply")
    public Result<AdminReviewVO> replyReview(
            @PathVariable Long id,
            @Valid @RequestBody ReviewReplyRequest request) {
        return Result.ok(reviewAndAdminService.replyReview(id, request));
    }

    @Operation(summary = "管理员切换评价前台可见状态（同步重算洗护师均分）")
    @PreAuthorize("hasRole('ADMIN')")
    @AuditLog(module = "REVIEW", action = "TOGGLE_REVIEW_VISIBILITY")
    @PutMapping("/admin/reviews/{id}/visibility")
    public Result<AdminReviewVO> toggleReviewVisibility(
            @PathVariable Long id,
            @Valid @RequestBody ReviewVisibilityRequest request) {
        return Result.ok(reviewAndAdminService.toggleReviewVisibility(id, request));
    }
}
