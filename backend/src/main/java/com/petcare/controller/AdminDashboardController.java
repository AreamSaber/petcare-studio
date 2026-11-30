package com.petcare.controller;

import com.petcare.common.api.Result;
import com.petcare.dto.ops.ReviewAndAdminDtos.DashboardOverviewVO;
import com.petcare.service.ReviewAndAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "管理员-经营与健康预警看板", description = "今日KPI、14日趋势、热门服务、洗护师负荷与健康异常待跟进")
@RestController
@RequestMapping("/api/v1/admin/dashboard")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminDashboardController {

    private final ReviewAndAdminService reviewAndAdminService;

    @Operation(summary = "获取经营与健康预警总览看板数据")
    @GetMapping("/overview")
    public Result<DashboardOverviewVO> getOverview() {
        return Result.ok(reviewAndAdminService.getDashboardOverview());
    }
}
