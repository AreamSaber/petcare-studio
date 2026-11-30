package com.petcare.controller;

import com.petcare.common.api.PageResult;
import com.petcare.common.api.Result;
import com.petcare.dto.appointment.AppointmentDtos.AppointmentDetailVO;
import com.petcare.dto.appointment.AppointmentDtos.AppointmentListVO;
import com.petcare.dto.appointment.AppointmentDtos.AvailableSlotsVO;
import com.petcare.dto.appointment.AppointmentDtos.CancelRequest;
import com.petcare.dto.appointment.AppointmentDtos.CreateAppointmentRequest;
import com.petcare.dto.appointment.AppointmentDtos.QuoteRequest;
import com.petcare.dto.appointment.AppointmentDtos.QuoteVO;
import com.petcare.dto.appointment.AppointmentDtos.RescheduleRequest;
import com.petcare.service.AppointmentService;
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

@Tag(name = "在线洗护预约", description = "动态算价、30分钟时段网格查询、下单、模拟支付及自助退改")
@RestController
@RequestMapping("/api/v1/appointments")
@RequiredArgsConstructor
public class AppointmentController {

    private final AppointmentService appointmentService;

    @Operation(summary = "实时动态算价与总耗时评估")
    @PreAuthorize("hasRole('OWNER')")
    @PostMapping("/quote")
    public Result<QuoteVO> quote(@Valid @RequestBody QuoteRequest request) {
        return Result.ok(appointmentService.quote(request));
    }

    @Operation(summary = "查询指定日期各洗护师可用 30 分钟时间槽")
    @PreAuthorize("hasAnyRole('OWNER','ADMIN')")
    @GetMapping("/available-slots")
    public Result<AvailableSlotsVO> getAvailableSlots(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam Long petId,
            @RequestParam Integer durationMinutes,
            @RequestParam(required = false) Long excludeAppointmentId) {
        return Result.ok(appointmentService.getAvailableSlots(date, petId, durationMinutes, excludeAppointmentId));
    }

    @Operation(summary = "提交洗护预约单")
    @PreAuthorize("hasRole('OWNER')")
    @PostMapping
    public Result<AppointmentDetailVO> createAppointment(@Valid @RequestBody CreateAppointmentRequest request) {
        return Result.ok(appointmentService.createAppointment(request));
    }

    @Operation(summary = "分页查询本人预约订单列表")
    @PreAuthorize("hasRole('OWNER')")
    @GetMapping
    public Result<PageResult<AppointmentListVO>> listMyAppointments(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size) {
        return Result.ok(appointmentService.listMyAppointments(status, page, size));
    }

    @Operation(summary = "查询预约订单详情")
    @PreAuthorize("hasAnyRole('OWNER','GROOMER','ADMIN')")
    @GetMapping("/{id}")
    public Result<AppointmentDetailVO> getAppointmentDetail(@PathVariable Long id) {
        return Result.ok(appointmentService.getAppointmentDetail(id));
    }

    @Operation(summary = "模拟在线支付成功并签发到店核销码")
    @PreAuthorize("hasRole('OWNER')")
    @PostMapping("/{id}/mock-pay")
    public Result<AppointmentDetailVO> mockPay(@PathVariable Long id) {
        return Result.ok(appointmentService.mockPay(id));
    }

    @Operation(summary = "自助改期（距开场 ≥ 2 小时且次数 < 2）")
    @PreAuthorize("hasRole('OWNER')")
    @PutMapping("/{id}/reschedule")
    public Result<AppointmentDetailVO> reschedule(
            @PathVariable Long id,
            @Valid @RequestBody RescheduleRequest request) {
        return Result.ok(appointmentService.reschedule(id, request));
    }

    @Operation(summary = "自助取消预约（已支付且距开场 ≥ 2 小时自动模拟退款）")
    @PreAuthorize("hasRole('OWNER')")
    @PostMapping("/{id}/cancel")
    public Result<AppointmentDetailVO> cancelMyAppointment(
            @PathVariable Long id,
            @RequestBody(required = false) @Valid CancelRequest request) {
        return Result.ok(appointmentService.cancelMyAppointment(id, request));
    }

    @Operation(summary = "临期提交门店人工退单申请")
    @PreAuthorize("hasRole('OWNER')")
    @PostMapping("/{id}/cancel-request")
    public Result<AppointmentDetailVO> submitCancelRequest(
            @PathVariable Long id,
            @RequestBody(required = false) @Valid CancelRequest request) {
        return Result.ok(appointmentService.submitCancelRequest(id, request));
    }
}
