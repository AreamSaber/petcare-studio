package com.petcare.service;

import com.petcare.common.api.PageResult;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.AbnormalCheckupVO;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.CheckInRequest;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.CheckupSubmitRequest;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.CheckupSubmitVO;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.FollowUpRequest;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.GroomerDashboardVO;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.GroomerQueueItemVO;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.StageAdvanceRequest;

import java.time.LocalDate;

public interface GroomingCheckupService {

    GroomerDashboardVO getGroomerDashboard();

    PageResult<GroomerQueueItemVO> listGroomerAppointments(String status, LocalDate startDate, LocalDate endDate,
                                                           long page, long size);

    GroomerQueueItemVO checkIn(Long appointmentId, CheckInRequest request);

    GroomerQueueItemVO startCheckup(Long appointmentId);

    CheckupSubmitVO submitCheckup(Long appointmentId, CheckupSubmitRequest request);

    GroomerQueueItemVO advanceStage(Long appointmentId, StageAdvanceRequest request);

    GroomerQueueItemVO markNoShow(Long appointmentId);

    PageResult<AbnormalCheckupVO> pageAbnormalCheckups(String followUpStatus, long page, long size);

    AbnormalCheckupVO recordFollowUp(Long checkupId, FollowUpRequest request);
}
