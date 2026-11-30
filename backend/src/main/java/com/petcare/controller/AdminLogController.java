package com.petcare.controller;

import com.petcare.common.api.PageResult;
import com.petcare.common.api.Result;
import com.petcare.entity.SysOperationLog;
import com.petcare.service.ReviewAndAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@Tag(name = "管理员-操作审计日志", description = "系统关键写操作审计日志分页检索")
@RestController
@RequestMapping("/api/v1/admin/operation-logs")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminLogController {

    private final ReviewAndAdminService reviewAndAdminService;

    @Operation(summary = "分页检索系统操作审计日志")
    @GetMapping
    public Result<PageResult<SysOperationLog>> pageOperationLogs(
            @RequestParam(required = false) String module,
            @RequestParam(required = false) String operatorName,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "20") long size) {
        return Result.ok(reviewAndAdminService.pageOperationLogs(module, operatorName, startDate, endDate, page, size));
    }
}
