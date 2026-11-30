package com.petcare.service;

import com.petcare.dto.schedule.GroomerScheduleDtos.ScheduleBatchRequest;
import com.petcare.dto.schedule.GroomerScheduleDtos.ScheduleSaveRequest;
import com.petcare.dto.schedule.GroomerScheduleDtos.ScheduleUpdateRequest;
import com.petcare.dto.schedule.GroomerScheduleDtos.ScheduleVO;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public interface ScheduleService {

    List<ScheduleVO> listAdminSchedules(LocalDate startDate, LocalDate endDate, Long groomerId);

    List<ScheduleVO> listMySchedules(LocalDate startDate, LocalDate endDate);

    ScheduleVO saveSchedule(ScheduleSaveRequest request);

    ScheduleVO updateSchedule(Long id, ScheduleUpdateRequest request);

    Map<String, Integer> batchGenerateSchedules(ScheduleBatchRequest request);
}
