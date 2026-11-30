package com.petcare.controller;

import com.petcare.common.api.PageResult;
import com.petcare.common.api.Result;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.CheckInRequest;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.CheckupSubmitRequest;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.CheckupSubmitVO;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.GroomerDashboardVO;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.GroomerQueueItemVO;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.StageAdvanceRequest;
import com.petcare.service.GroomingCheckupService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@Tag(name = "洗护师端-工作台与健康初检", description = "洗护师当日待洗队列、到店核销、健康初检联动与洗护阶段推进")
@RestController
@RequestMapping("/api/v1/groomer")
@RequiredArgsConstructor
public class GroomerWorkbenchController {

    private final GroomingCheckupService groomingCheckupService;

    @Operation(summary = "获取洗护师当日工作台统计与待洗护队列")
    @PreAuthorize("hasRole('GROOMER')")
    @GetMapping("/dashboard")
    public Result<GroomerDashboardVO> getDashboard() {
        return Result.ok(groomingCheckupService.getGroomerDashboard());
    }

    @Operation(summary = "分页查询指派给本人的预约订单列表")
    @PreAuthorize("hasRole('GROOMER')")
    @GetMapping("/appointments")
    public Result<PageResult<GroomerQueueItemVO>> listAppointments(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size) {
        return Result.ok(groomingCheckupService.listGroomerAppointments(status, startDate, endDate, page, size));
    }

    @Operation(summary = "核销到店（CONFIRMED -> IN_SERVICE / CHECKED_IN）")
    @PreAuthorize("hasRole('GROOMER')")
    @PostMapping("/appointments/{id}/check-in")
    public Result<GroomerQueueItemVO> checkIn(
            @PathVariable Long id,
            @Valid @RequestBody CheckInRequest request) {
        return Result.ok(groomingCheckupService.checkIn(id, request));
    }

    @Operation(summary = "进入健康初检阶段（CHECKED_IN -> PRE_CHECK）")
    @PreAuthorize("hasRole('GROOMER')")
    @PostMapping("/appointments/{id}/start-checkup")
    public Result<GroomerQueueItemVO> startCheckup(@PathVariable Long id) {
        return Result.ok(groomingCheckupService.startCheckup(id));
    }

    @Operation(summary = "提交洗护前健康初检（强校验禁忌确认并原子同步健康档案与体重）")
    @PreAuthorize("hasRole('GROOMER')")
    @PostMapping("/appointments/{id}/checkup")
    public Result<CheckupSubmitVO> submitCheckup(
            @PathVariable Long id,
            @Valid @RequestBody CheckupSubmitRequest request) {
        return Result.ok(groomingCheckupService.submitCheckup(id, request));
    }

    @Operation(summary = "推进洗护后续阶段（WASHING -> GROOMING -> READY_PICKUP -> FINISHED）")
    @PreAuthorize("hasRole('GROOMER')")
    @PostMapping("/appointments/{id}/stage")
    public Result<GroomerQueueItemVO> advanceStage(
            @PathVariable Long id,
            @Valid @RequestBody StageAdvanceRequest request) {
        return Result.ok(groomingCheckupService.advanceStage(id, request));
    }

    @Operation(summary = "标记超 30 分钟未到店爽约（CONFIRMED -> NO_SHOW）")
    @PreAuthorize("hasAnyRole('GROOMER','ADMIN')")
    @PostMapping("/appointments/{id}/no-show")
    public Result<GroomerQueueItemVO> markNoShow(@PathVariable Long id) {
        return Result.ok(groomingCheckupService.markNoShow(id));
    }
}
