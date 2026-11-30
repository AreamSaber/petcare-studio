package com.petcare.service;

import com.petcare.common.api.PageResult;
import com.petcare.dto.appointment.AppointmentDtos.AppointmentDetailVO;
import com.petcare.dto.appointment.AppointmentDtos.AppointmentListVO;
import com.petcare.dto.appointment.AppointmentDtos.AvailableSlotsVO;
import com.petcare.dto.appointment.AppointmentDtos.CancelAuditRequest;
import com.petcare.dto.appointment.AppointmentDtos.CancelRequest;
import com.petcare.dto.appointment.AppointmentDtos.CreateAppointmentRequest;
import com.petcare.dto.appointment.AppointmentDtos.ForceCancelRequest;
import com.petcare.dto.appointment.AppointmentDtos.QuoteRequest;
import com.petcare.dto.appointment.AppointmentDtos.QuoteVO;
import com.petcare.dto.appointment.AppointmentDtos.ReassignRequest;
import com.petcare.dto.appointment.AppointmentDtos.RescheduleRequest;

import java.time.LocalDate;

public interface AppointmentService {

    QuoteVO quote(QuoteRequest request);

    default AvailableSlotsVO getAvailableSlots(LocalDate date, Long petId, Integer durationMinutes) {
        return getAvailableSlots(date, petId, durationMinutes, null);
    }

    AvailableSlotsVO getAvailableSlots(LocalDate date, Long petId, Integer durationMinutes, Long excludeAppointmentId);

    AppointmentDetailVO createAppointment(CreateAppointmentRequest request);

    AppointmentDetailVO mockPay(Long id);

    AppointmentDetailVO reschedule(Long id, RescheduleRequest request);

    AppointmentDetailVO cancelMyAppointment(Long id, CancelRequest request);

    AppointmentDetailVO submitCancelRequest(Long id, CancelRequest request);

    AppointmentDetailVO reassignGroomer(Long id, ReassignRequest request);

    AppointmentDetailVO auditCancelRequest(Long id, CancelAuditRequest request);

    AppointmentDetailVO forceCancelByAdmin(Long id, ForceCancelRequest request);

    PageResult<AppointmentListVO> listMyAppointments(String status, long page, long size);

    AppointmentDetailVO getAppointmentDetail(Long id);

    default PageResult<AppointmentListVO> pageAdminAppointments(String keyword,
                                                                String status,
                                                                String cancelRequestStatus,
                                                                Long groomerId,
                                                                LocalDate startDate,
                                                                LocalDate endDate,
                                                                long page,
                                                                long size) {
        return pageAdminAppointments(
                keyword, status, cancelRequestStatus, null, null, groomerId, startDate, endDate, page, size);
    }

    PageResult<AppointmentListVO> pageAdminAppointments(String keyword,
                                                        String status,
                                                        String cancelRequestStatus,
                                                        String payStatus,
                                                        String orderNo,
                                                        Long groomerId,
                                                        LocalDate startDate,
                                                        LocalDate endDate,
                                                        long page,
                                                        long size);

    int releaseExpiredPendingOrders();
}
