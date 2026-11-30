package com.petcare.controller;

import com.petcare.common.api.Result;
import com.petcare.dto.health.HealthDtos.HealthReminderVO;
import com.petcare.dto.health.HealthDtos.ReminderStatusRequest;
import com.petcare.entity.HealthReminderRule;
import com.petcare.service.HealthRecordService;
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

import java.util.List;

@Tag(name = "健康到期提醒", description = "疫苗/驱虫参考周期模板及宠物主健康到期提醒管理")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ReminderController {

    private final HealthRecordService healthRecordService;

    @Operation(summary = "获取启用的疫苗与驱虫周期参考模板")
    @GetMapping("/reminder-rules/active")
    public Result<List<HealthReminderRule>> listActiveReminderRules(
            @RequestParam(required = false) String species) {
        return Result.ok(healthRecordService.listActiveReminderRules(species));
    }

    @Operation(summary = "查询本人名下宠物的健康到期提醒列表")
    @PreAuthorize("hasRole('OWNER')")
    @GetMapping("/reminders")
    public Result<List<HealthReminderVO>> listMyReminders(
            @RequestParam(required = false) Long petId,
            @RequestParam(required = false) String status) {
        return Result.ok(healthRecordService.listMyReminders(petId, status));
    }

    @Operation(summary = "手动将健康提醒置为 DONE 或 IGNORED")
    @PreAuthorize("hasRole('OWNER')")
    @PutMapping("/reminders/{id}/status")
    public Result<HealthReminderVO> updateReminderStatus(
            @PathVariable Long id,
            @Valid @RequestBody ReminderStatusRequest request) {
        return Result.ok(healthRecordService.updateReminderStatus(id, request));
    }
}
