package com.petcare.controller;

import com.petcare.common.api.Result;
import com.petcare.dto.schedule.GroomerScheduleDtos.ScheduleVO;
import com.petcare.service.ScheduleService;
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
import java.util.List;

@Tag(name = "洗护师端-排班日历", description = "洗护师本人排班查询")
@RestController
@RequestMapping("/api/v1/groomer/schedules")
@PreAuthorize("hasRole('GROOMER')")
@RequiredArgsConstructor
public class GroomerScheduleController {

    private final ScheduleService scheduleService;

    @Operation(summary = "查询本人排班列表")
    @GetMapping
    public Result<List<ScheduleVO>> listMySchedules(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return Result.ok(scheduleService.listMySchedules(startDate, endDate));
    }
}
