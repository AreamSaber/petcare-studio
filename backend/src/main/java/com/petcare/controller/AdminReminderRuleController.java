package com.petcare.controller;

import com.petcare.aspect.AuditLog;
import com.petcare.common.api.Result;
import com.petcare.dto.health.HealthDtos.ReminderRuleRequest;
import com.petcare.entity.HealthReminderRule;
import com.petcare.service.HealthRecordService;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "管理员-健康提醒周期模板", description = "疫苗与驱虫标准提醒周期规则模板 CRUD")
@RestController
@RequestMapping("/api/v1/admin/reminder-rules")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminReminderRuleController {

    private final HealthRecordService healthRecordService;

    @Operation(summary = "查询全部提醒周期模板")
    @GetMapping
    public Result<List<HealthReminderRule>> listAllReminderRules() {
        return Result.ok(healthRecordService.listAllReminderRules());
    }

    @Operation(summary = "新增提醒周期模板")
    @AuditLog(module = "REMINDER_RULE", action = "CREATE_RULE")
    @PostMapping
    public Result<HealthReminderRule> createReminderRule(@Valid @RequestBody ReminderRuleRequest request) {
        return Result.ok(healthRecordService.createReminderRule(request));
    }

    @Operation(summary = "更新提醒周期模板")
    @AuditLog(module = "REMINDER_RULE", action = "UPDATE_RULE")
    @PutMapping("/{id}")
    public Result<HealthReminderRule> updateReminderRule(
            @PathVariable Long id,
            @Valid @RequestBody ReminderRuleRequest request) {
        return Result.ok(healthRecordService.updateReminderRule(id, request));
    }

    @Operation(summary = "删除提醒周期模板")
    @AuditLog(module = "REMINDER_RULE", action = "DELETE_RULE")
    @DeleteMapping("/{id}")
    public Result<Void> deleteReminderRule(@PathVariable Long id) {
        healthRecordService.deleteReminderRule(id);
        return Result.ok();
    }
}
