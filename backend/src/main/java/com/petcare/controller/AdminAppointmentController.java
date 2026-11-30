package com.petcare.controller;

import com.petcare.aspect.AuditLog;
import com.petcare.common.api.PageResult;
import com.petcare.common.api.Result;
import com.petcare.dto.appointment.AppointmentDtos.AppointmentDetailVO;
import com.petcare.dto.appointment.AppointmentDtos.AppointmentListVO;
import com.petcare.dto.appointment.AppointmentDtos.CancelAuditRequest;
import com.petcare.dto.appointment.AppointmentDtos.ForceCancelRequest;
import com.petcare.dto.appointment.AppointmentDtos.ReassignRequest;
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

@Tag(name = "管理后台-预约订单调度", description = "全店订单多条件检索、改派洗护师及人工退单/中止审批")
@RestController
@RequestMapping("/api/v1/admin/appointments")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminAppointmentController {

    private final AppointmentService appointmentService;

    @Operation(summary = "多条件分页检索全店预约订单")
    @GetMapping
    public Result<PageResult<AppointmentListVO>> pageAdminAppointments(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String cancelRequestStatus,
            @RequestParam(required = false) String payStatus,
            @RequestParam(required = false) String orderNo,
            @RequestParam(required = false) Long groomerId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size) {
        return Result.ok(appointmentService.pageAdminAppointments(
                keyword, status, cancelRequestStatus, payStatus, orderNo, groomerId, startDate, endDate, page, size));
    }

    @Operation(summary = "查看预约订单详情")
    @GetMapping("/{id}")
    public Result<AppointmentDetailVO> getAppointmentDetail(@PathVariable Long id) {
        return Result.ok(appointmentService.getAppointmentDetail(id));
    }

    @Operation(summary = "改派洗护师（双排班行锁防并发冲突并通知三方）")
    @AuditLog(module = "APPOINTMENT", action = "改派洗护师")
    @PutMapping("/{id}/reassign")
    public Result<AppointmentDetailVO> reassignGroomer(
            @PathVariable Long id,
            @Valid @RequestBody ReassignRequest request) {
        return Result.ok(appointmentService.reassignGroomer(id, request));
    }

    @Operation(summary = "审批临期退单或初检中止申请")
    @AuditLog(module = "APPOINTMENT", action = "审批退单申请")
    @PostMapping("/{id}/cancel-audit")
    public Result<AppointmentDetailVO> auditCancelRequest(
            @PathVariable Long id,
            @Valid @RequestBody CancelAuditRequest request) {
        return Result.ok(appointmentService.auditCancelRequest(id, request));
    }

    @Operation(summary = "管理员兜底强制取消预约（支持待支付/已确认/服务中订单）")
    @AuditLog(module = "APPOINTMENT", action = "强制取消预约")
    @PostMapping("/{id}/force-cancel")
    public Result<AppointmentDetailVO> forceCancelByAdmin(
            @PathVariable Long id,
            @Valid @RequestBody ForceCancelRequest request) {
        return Result.ok(appointmentService.forceCancelByAdmin(id, request));
    }
}
