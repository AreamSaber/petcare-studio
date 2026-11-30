package com.petcare.controller;

import com.petcare.aspect.AuditLog;
import com.petcare.common.api.Result;
import com.petcare.dto.schedule.GroomerScheduleDtos.ScheduleBatchRequest;
import com.petcare.dto.schedule.GroomerScheduleDtos.ScheduleSaveRequest;
import com.petcare.dto.schedule.GroomerScheduleDtos.ScheduleUpdateRequest;
import com.petcare.dto.schedule.GroomerScheduleDtos.ScheduleVO;
import com.petcare.service.ScheduleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Tag(name = "管理后台-排班管理", description = "洗护师排班查询、单日保存修改与批量排班生成")
@RestController
@RequestMapping("/api/v1/admin/schedules")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminScheduleController {

    private final ScheduleService scheduleService;

    @Operation(summary = "查询排班列表")
    @GetMapping
    public Result<List<ScheduleVO>> listSchedules(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) Long groomerId) {
        return Result.ok(scheduleService.listAdminSchedules(startDate, endDate, groomerId));
    }

    @Operation(summary = "保存单日排班")
    @AuditLog(module = "SCHEDULE", action = "保存单日排班")
    @PostMapping
    public Result<ScheduleVO> saveSchedule(@Valid @RequestBody ScheduleSaveRequest request) {
        return Result.ok(scheduleService.saveSchedule(request));
    }

    @Operation(summary = "更新排班")
    @AuditLog(module = "SCHEDULE", action = "更新排班")
    @PutMapping("/{id}")
    public Result<ScheduleVO> updateSchedule(
            @PathVariable Long id,
            @Valid @RequestBody ScheduleUpdateRequest request) {
        return Result.ok(scheduleService.updateSchedule(id, request));
    }

    @Operation(summary = "批量生成排班")
    @AuditLog(module = "SCHEDULE", action = "批量生成排班")
    @PostMapping("/batch")
    public Result<Map<String, Integer>> batchGenerateSchedules(@Valid @RequestBody ScheduleBatchRequest request) {
        return Result.ok(scheduleService.batchGenerateSchedules(request));
    }
}
