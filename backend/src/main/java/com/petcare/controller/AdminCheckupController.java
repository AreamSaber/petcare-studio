package com.petcare.controller;

import com.petcare.aspect.AuditLog;
import com.petcare.common.api.PageResult;
import com.petcare.common.api.Result;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.AbnormalCheckupVO;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.FollowUpRequest;
import com.petcare.service.GroomingCheckupService;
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

@Tag(name = "管理后台-初检健康异常跟进", description = "洗护前健康初检异常预警台账与回访跟进登记")
@RestController
@RequestMapping("/api/v1/admin/checkups")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminCheckupController {

    private final GroomingCheckupService groomingCheckupService;

    @Operation(summary = "分页查询洗护初检健康异常预警台账")
    @GetMapping("/abnormal")
    public Result<PageResult<AbnormalCheckupVO>> pageAbnormalCheckups(
            @RequestParam(required = false) String followUpStatus,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size) {
        return Result.ok(groomingCheckupService.pageAbnormalCheckups(followUpStatus, page, size));
    }

    @Operation(summary = "登记健康异常回访跟进结果")
    @AuditLog(module = "HEALTH", action = "登记初检异常跟进")
    @PutMapping("/{id}/follow-up")
    public Result<AbnormalCheckupVO> recordFollowUp(
            @PathVariable Long id,
            @Valid @RequestBody FollowUpRequest request) {
        return Result.ok(groomingCheckupService.recordFollowUp(id, request));
    }
}
