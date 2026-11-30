package com.petcare.controller;

import com.petcare.common.api.PageResult;
import com.petcare.common.api.Result;
import com.petcare.dto.health.HealthDtos.HealthRecordSaveRequest;
import com.petcare.dto.health.HealthDtos.HealthRecordVO;
import com.petcare.dto.health.HealthDtos.WeightTrendVO;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "宠物健康档案与体重趋势", description = "宠物全生命周期健康时间轴、体重折线图及健康记录维护")
@RestController
@RequestMapping("/api/v1/pets/{petId}")
@RequiredArgsConstructor
public class HealthRecordController {

    private final HealthRecordService healthRecordService;

    @Operation(summary = "分页/按类型查询宠物健康记录时间轴")
    @PreAuthorize("hasAnyRole('OWNER','GROOMER','ADMIN')")
    @GetMapping("/health-timeline")
    public Result<PageResult<HealthRecordVO>> getHealthTimeline(
            @PathVariable Long petId,
            @RequestParam(required = false) String recordType,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size) {
        return Result.ok(healthRecordService.getHealthTimeline(petId, recordType, page, size));
    }

    @Operation(summary = "查询宠物历史体重折线图趋势数据")
    @PreAuthorize("hasAnyRole('OWNER','GROOMER','ADMIN')")
    @GetMapping("/weight-trend")
    public Result<WeightTrendVO> getWeightTrend(@PathVariable Long petId) {
        return Result.ok(healthRecordService.getWeightTrend(petId));
    }

    @Operation(summary = "新增宠物健康记录（自动联动提醒与最新体重）")
    @PreAuthorize("hasAnyRole('OWNER','ADMIN')")
    @PostMapping("/health-records")
    public Result<HealthRecordVO> createHealthRecord(
            @PathVariable Long petId,
            @Valid @RequestBody HealthRecordSaveRequest request) {
        return Result.ok(healthRecordService.createHealthRecord(petId, request));
    }

    @Operation(summary = "修改宠物健康记录（门店初检记录禁止宠物主修改）")
    @PreAuthorize("hasAnyRole('OWNER','ADMIN')")
    @PutMapping("/health-records/{recordId}")
    public Result<HealthRecordVO> updateHealthRecord(
            @PathVariable Long petId,
            @PathVariable Long recordId,
            @Valid @RequestBody HealthRecordSaveRequest request) {
        return Result.ok(healthRecordService.updateHealthRecord(petId, recordId, request));
    }

    @Operation(summary = "删除宠物健康记录（门店初检记录禁止宠物主删除）")
    @PreAuthorize("hasAnyRole('OWNER','ADMIN')")
    @DeleteMapping("/health-records/{recordId}")
    public Result<Void> deleteHealthRecord(
            @PathVariable Long petId,
            @PathVariable Long recordId) {
        healthRecordService.deleteHealthRecord(petId, recordId);
        return Result.ok();
    }
}
