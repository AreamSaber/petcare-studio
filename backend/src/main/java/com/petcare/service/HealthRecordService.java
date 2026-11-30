package com.petcare.service;

import com.petcare.common.api.PageResult;
import com.petcare.dto.health.HealthDtos.HealthRecordSaveRequest;
import com.petcare.dto.health.HealthDtos.HealthRecordVO;
import com.petcare.dto.health.HealthDtos.HealthReminderVO;
import com.petcare.dto.health.HealthDtos.ReminderRuleRequest;
import com.petcare.dto.health.HealthDtos.ReminderStatusRequest;
import com.petcare.dto.health.HealthDtos.WeightTrendVO;
import com.petcare.entity.HealthReminderRule;

import java.util.List;

public interface HealthRecordService {

    PageResult<HealthRecordVO> getHealthTimeline(Long petId, String recordType, long page, long size);

    WeightTrendVO getWeightTrend(Long petId);

    HealthRecordVO createHealthRecord(Long petId, HealthRecordSaveRequest request);

    HealthRecordVO updateHealthRecord(Long petId, Long recordId, HealthRecordSaveRequest request);

    void deleteHealthRecord(Long petId, Long recordId);

    List<HealthReminderRule> listActiveReminderRules(String species);

    List<HealthReminderRule> listAllReminderRules();

    HealthReminderRule createReminderRule(ReminderRuleRequest request);

    HealthReminderRule updateReminderRule(Long id, ReminderRuleRequest request);

    void deleteReminderRule(Long id);

    List<HealthReminderVO> listMyReminders(Long petId, String status);

    HealthReminderVO updateReminderStatus(Long id, ReminderStatusRequest request);

    int scanAndDispatchReminders();
}
