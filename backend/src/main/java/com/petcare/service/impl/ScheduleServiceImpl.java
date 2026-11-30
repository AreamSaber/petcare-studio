package com.petcare.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.petcare.common.api.ErrorCode;
import com.petcare.common.enums.ScheduleStatus;
import com.petcare.common.exception.BusinessException;
import com.petcare.common.util.SecurityUtils;
import com.petcare.dto.schedule.GroomerScheduleDtos.ScheduleBatchRequest;
import com.petcare.dto.schedule.GroomerScheduleDtos.ScheduleSaveRequest;
import com.petcare.dto.schedule.GroomerScheduleDtos.ScheduleUpdateRequest;
import com.petcare.dto.schedule.GroomerScheduleDtos.ScheduleVO;
import com.petcare.entity.Appointment;
import com.petcare.entity.GroomerProfile;
import com.petcare.entity.GroomerSchedule;
import com.petcare.entity.SysUser;
import com.petcare.mapper.AppointmentMapper;
import com.petcare.mapper.GroomerProfileMapper;
import com.petcare.mapper.GroomerScheduleMapper;
import com.petcare.mapper.SysUserMapper;
import com.petcare.service.ScheduleService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ScheduleServiceImpl implements ScheduleService {

    private static final long MAX_BATCH_SPAN_DAYS = 60L;

    private final GroomerScheduleMapper groomerScheduleMapper;
    private final GroomerProfileMapper groomerProfileMapper;
    private final SysUserMapper sysUserMapper;
    private final AppointmentMapper appointmentMapper;

    @Override
    public List<ScheduleVO> listAdminSchedules(LocalDate startDate, LocalDate endDate, Long groomerId) {
        LocalDate effectiveStart;
        LocalDate effectiveEnd;
        if (startDate == null && endDate == null) {
            effectiveStart = LocalDate.now();
            effectiveEnd = effectiveStart.plusDays(6);
        } else if (startDate != null && endDate == null) {
            effectiveStart = startDate;
            effectiveEnd = startDate.plusDays(6);
        } else if (startDate == null) {
            effectiveEnd = endDate;
            effectiveStart = endDate.minusDays(6);
        } else {
            effectiveStart = startDate;
            effectiveEnd = endDate;
        }
        if (effectiveEnd.isBefore(effectiveStart)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "结束日期不能早于开始日期");
        }

        LambdaQueryWrapper<GroomerSchedule> wrapper = new LambdaQueryWrapper<GroomerSchedule>()
                .ge(GroomerSchedule::getWorkDate, effectiveStart)
                .le(GroomerSchedule::getWorkDate, effectiveEnd)
                .orderByAsc(GroomerSchedule::getWorkDate, GroomerSchedule::getGroomerId);
        if (groomerId != null) {
            wrapper.eq(GroomerSchedule::getGroomerId, groomerId);
        }

        List<GroomerSchedule> schedules = groomerScheduleMapper.selectList(wrapper);
        if (schedules.isEmpty()) {
            return Collections.emptyList();
        }

        Set<Long> groomerIds = schedules.stream().map(GroomerSchedule::getGroomerId).collect(Collectors.toSet());
        Map<Long, GroomerProfile> groomerMap = groomerProfileMapper.selectBatchIds(groomerIds).stream()
                .collect(Collectors.toMap(GroomerProfile::getId, Function.identity()));

        Set<Long> userIds = groomerMap.values().stream().map(GroomerProfile::getUserId).collect(Collectors.toSet());
        Map<Long, SysUser> userMap = userIds.isEmpty() ? Collections.emptyMap()
                : sysUserMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(SysUser::getId, Function.identity()));

        List<AppointmentMapper.GroomerDateOrderCount> orderCounts = appointmentMapper
                .countActiveGroupedByGroomerAndDate(effectiveStart, effectiveEnd, groomerIds);
        Map<ScheduleKey, Integer> activeCountMap = new HashMap<>();
        if (orderCounts != null) {
            for (AppointmentMapper.GroomerDateOrderCount row : orderCounts) {
                if (row != null && row.getGroomerId() != null && row.getAppointmentDate() != null) {
                    activeCountMap.put(
                            new ScheduleKey(row.getGroomerId(), row.getAppointmentDate()),
                            row.getOrderCount() != null ? row.getOrderCount() : 0
                    );
                }
            }
        }

        return schedules.stream().map(schedule -> {
            GroomerProfile groomer = groomerMap.get(schedule.getGroomerId());
            SysUser user = groomer != null ? userMap.get(groomer.getUserId()) : null;
            int activeOrderCount = activeCountMap.getOrDefault(
                    new ScheduleKey(schedule.getGroomerId(), schedule.getWorkDate()), 0);
            return toVO(schedule, groomer, user, activeOrderCount);
        }).toList();
    }

    @Override
    public List<ScheduleVO> listMySchedules(LocalDate startDate, LocalDate endDate) {
        Long groomerId = SecurityUtils.getCurrentUser().getGroomerId();
        if (groomerId == null) {
            return Collections.emptyList();
        }
        return listAdminSchedules(startDate, endDate, groomerId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public ScheduleVO saveSchedule(ScheduleSaveRequest request) {
        validateTimeBounds(request.startTime(), request.endTime(), request.breakStartTime(), request.breakEndTime());

        GroomerProfile groomer = groomerProfileMapper.selectById(request.groomerId());
        if (groomer == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "洗护师不存在");
        }
        SysUser user = sysUserMapper.selectById(groomer.getUserId());
        String remark = trimToNull(request.remark());

        // 对目标排班行先加 FOR UPDATE 行锁，与下单引擎完全互斥
        GroomerSchedule existing = groomerScheduleMapper.selectRawByGroomerAndDateForUpdate(
                request.groomerId(), request.workDate());
        GroomerSchedule saved;
        int activeOrderCount;

        if (existing != null && Integer.valueOf(0).equals(existing.getDeleted())) {
            activeOrderCount = validateScheduleProtection(
                    existing.getGroomerId(), existing.getWorkDate(),
                    request.startTime(), request.endTime(),
                    request.breakStartTime(), request.breakEndTime(),
                    request.maxOrders(), request.status());
            updateScheduleFields(existing,
                    request.startTime(), request.endTime(),
                    request.breakStartTime(), request.breakEndTime(),
                    request.maxOrders(), request.status(), remark);
            saved = existing;
        } else if (existing != null) {
            activeOrderCount = validateScheduleProtection(
                    existing.getGroomerId(), existing.getWorkDate(),
                    request.startTime(), request.endTime(),
                    request.breakStartTime(), request.breakEndTime(),
                    request.maxOrders(), request.status());
            restoreDeletedSchedule(existing,
                    request.startTime(), request.endTime(),
                    request.breakStartTime(), request.breakEndTime(),
                    request.maxOrders(), request.status(), remark);
            saved = existing;
        } else {
            activeOrderCount = appointmentMapper
                    .selectActiveByGroomerAndDate(request.groomerId(), request.workDate())
                    .size();
            saved = insertNewSchedule(request.groomerId(), request.workDate(),
                    request.startTime(), request.endTime(),
                    request.breakStartTime(), request.breakEndTime(),
                    request.maxOrders(), request.status(), remark);
        }

        return toVO(saved, groomer, user, activeOrderCount);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public ScheduleVO updateSchedule(Long id, ScheduleUpdateRequest request) {
        validateTimeBounds(request.startTime(), request.endTime(), request.breakStartTime(), request.breakEndTime());

        // 先对排班记录加 FOR UPDATE 行锁，与下单/改期/改派完全互斥
        GroomerSchedule locked = groomerScheduleMapper.selectByIdForUpdate(id);
        GroomerSchedule schedule = locked != null ? locked : groomerScheduleMapper.selectById(id);
        if (schedule == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "排班记录不存在");
        }

        int activeOrderCount = validateScheduleProtection(
                schedule.getGroomerId(), schedule.getWorkDate(),
                request.startTime(), request.endTime(),
                request.breakStartTime(), request.breakEndTime(),
                request.maxOrders(), request.status());

        updateScheduleFields(schedule,
                request.startTime(), request.endTime(),
                request.breakStartTime(), request.breakEndTime(),
                request.maxOrders(), request.status(), trimToNull(request.remark()));

        GroomerProfile groomer = groomerProfileMapper.selectById(schedule.getGroomerId());
        SysUser user = groomer != null ? sysUserMapper.selectById(groomer.getUserId()) : null;
        return toVO(schedule, groomer, user, activeOrderCount);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public Map<String, Integer> batchGenerateSchedules(ScheduleBatchRequest request) {
        if (request.endDate().isBefore(request.startDate())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "结束日期不能早于开始日期");
        }
        long spanDays = ChronoUnit.DAYS.between(request.startDate(), request.endDate());
        if (spanDays >= MAX_BATCH_SPAN_DAYS) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "单次批量排班日期跨度不能超过 60 天");
        }
        validateTimeBounds(request.startTime(), request.endTime(), request.breakStartTime(), request.breakEndTime());

        Set<Long> uniqueGroomerIds = new LinkedHashSet<>();
        for (Long gid : request.groomerIds()) {
            if (gid == null) {
                throw new BusinessException(ErrorCode.VALIDATION_ERROR, "洗护师 ID 不能为空");
            }
            uniqueGroomerIds.add(gid);
        }
        List<GroomerProfile> groomers = groomerProfileMapper.selectBatchIds(uniqueGroomerIds);
        if (groomers.size() != uniqueGroomerIds.size()) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "部分洗护师不存在或已删除");
        }

        boolean overwrite = Boolean.TRUE.equals(request.overwriteExisting());
        String remark = trimToNull(request.remark());

        Map<ScheduleKey, GroomerSchedule> probedMap = new LinkedHashMap<>();
        List<Long> idsToLock = new ArrayList<>();
        for (Long groomerId : uniqueGroomerIds) {
            for (LocalDate date = request.startDate(); !date.isAfter(request.endDate()); date = date.plusDays(1)) {
                GroomerSchedule existing = groomerScheduleMapper.selectRawByGroomerAndDate(groomerId, date);
                probedMap.put(new ScheduleKey(groomerId, date), existing);
                if (existing != null && existing.getId() != null
                        && (overwrite || !Integer.valueOf(0).equals(existing.getDeleted()))) {
                    idsToLock.add(existing.getId());
                }
            }
        }

        // 按 id ASC 确定性顺序批量加 FOR UPDATE 行锁，防止与并发预约/改期/改派产生死锁或竞态
        Map<Long, GroomerSchedule> lockedById = Collections.emptyMap();
        if (!idsToLock.isEmpty()) {
            List<Long> sortedIds = idsToLock.stream().distinct().sorted().toList();
            List<GroomerSchedule> lockedRows = groomerScheduleMapper.selectRawByIdsOrderedForUpdate(sortedIds);
            if (lockedRows != null && !lockedRows.isEmpty()) {
                lockedById = lockedRows.stream()
                        .collect(Collectors.toMap(GroomerSchedule::getId, Function.identity(), (a, b) -> a));
            }
        }

        int createdCount = 0;
        int updatedCount = 0;
        int skippedCount = 0;

        for (Map.Entry<ScheduleKey, GroomerSchedule> entry : probedMap.entrySet()) {
            Long groomerId = entry.getKey().groomerId();
            LocalDate date = entry.getKey().workDate();
            GroomerSchedule probed = entry.getValue();
            GroomerSchedule existing = (probed != null && probed.getId() != null)
                    ? lockedById.getOrDefault(probed.getId(), probed)
                    : probed;

            if (existing != null && Integer.valueOf(0).equals(existing.getDeleted())) {
                if (!overwrite) {
                    skippedCount++;
                    continue;
                }
                validateScheduleProtection(
                        groomerId, date,
                        request.startTime(), request.endTime(),
                        request.breakStartTime(), request.breakEndTime(),
                        request.maxOrders(), request.status());
                updateScheduleFields(existing,
                        request.startTime(), request.endTime(),
                        request.breakStartTime(), request.breakEndTime(),
                        request.maxOrders(), request.status(), remark);
                updatedCount++;
            } else if (existing != null) {
                validateScheduleProtection(
                        groomerId, date,
                        request.startTime(), request.endTime(),
                        request.breakStartTime(), request.breakEndTime(),
                        request.maxOrders(), request.status());
                restoreDeletedSchedule(existing,
                        request.startTime(), request.endTime(),
                        request.breakStartTime(), request.breakEndTime(),
                        request.maxOrders(), request.status(), remark);
                createdCount++;
            } else {
                insertNewSchedule(groomerId, date,
                        request.startTime(), request.endTime(),
                        request.breakStartTime(), request.breakEndTime(),
                        request.maxOrders(), request.status(), remark);
                createdCount++;
            }
        }

        Map<String, Integer> summary = new LinkedHashMap<>();
        summary.put("createdCount", createdCount);
        summary.put("updatedCount", updatedCount);
        summary.put("skippedCount", skippedCount);
        return summary;
    }

    private void validateTimeBounds(LocalTime startTime, LocalTime endTime,
                                    LocalTime breakStartTime, LocalTime breakEndTime) {
        if (startTime == null || endTime == null || !endTime.isAfter(startTime)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "下班结束时间必须晚于上班开始时间");
        }
        if ((breakStartTime == null) != (breakEndTime == null)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "午休开始时间与结束时间必须同时填写或同时留空");
        }
        if (breakStartTime != null) {
            if (!breakStartTime.isAfter(startTime)
                    || !breakEndTime.isAfter(breakStartTime)
                    || !endTime.isAfter(breakEndTime)) {
                throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                        "午休时段必须满足上班时间 < 午休开始 < 午休结束 < 下班时间");
            }
        }
    }

    private int validateScheduleProtection(Long groomerId, LocalDate workDate,
                                           LocalTime startTime, LocalTime endTime,
                                           LocalTime breakStartTime, LocalTime breakEndTime,
                                           Integer maxOrders, ScheduleStatus status) {
        List<Appointment> activeOrders = appointmentMapper.selectActiveByGroomerAndDate(groomerId, workDate);
        if (activeOrders.isEmpty()) {
            return 0;
        }
        if (status != ScheduleStatus.WORKING) {
            throw new BusinessException(ErrorCode.SCHEDULE_HAS_ACTIVE_ORDERS);
        }
        if (maxOrders < activeOrders.size()) {
            throw new BusinessException(ErrorCode.SCHEDULE_HAS_ACTIVE_ORDERS);
        }
        for (Appointment order : activeOrders) {
            if (order.getStartTime().isBefore(startTime) || order.getEndTime().isAfter(endTime)) {
                throw new BusinessException(ErrorCode.SCHEDULE_HAS_ACTIVE_ORDERS);
            }
            if (breakStartTime != null && breakEndTime != null
                    && order.getStartTime().isBefore(breakEndTime)
                    && order.getEndTime().isAfter(breakStartTime)) {
                throw new BusinessException(ErrorCode.SCHEDULE_HAS_ACTIVE_ORDERS);
            }
        }
        return activeOrders.size();
    }

    private GroomerSchedule insertNewSchedule(Long groomerId, LocalDate workDate,
                                              LocalTime startTime, LocalTime endTime,
                                              LocalTime breakStartTime, LocalTime breakEndTime,
                                              Integer maxOrders, ScheduleStatus status, String remark) {
        GroomerSchedule schedule = new GroomerSchedule();
        schedule.setGroomerId(groomerId);
        schedule.setWorkDate(workDate);
        schedule.setStartTime(startTime);
        schedule.setEndTime(endTime);
        schedule.setBreakStartTime(breakStartTime);
        schedule.setBreakEndTime(breakEndTime);
        schedule.setMaxOrders(maxOrders);
        schedule.setStatus(status.name());
        schedule.setRemark(remark);
        schedule.setVersion(0);
        groomerScheduleMapper.insert(schedule);

        // Explicitly clear break columns when omitted so DB default (12:00-13:00) is not applied silently
        if (breakStartTime == null && breakEndTime == null && schedule.getId() != null) {
            groomerScheduleMapper.update(null, new LambdaUpdateWrapper<GroomerSchedule>()
                    .eq(GroomerSchedule::getId, schedule.getId())
                    .set(GroomerSchedule::getBreakStartTime, null)
                    .set(GroomerSchedule::getBreakEndTime, null));
        }
        return schedule;
    }

    private void updateScheduleFields(GroomerSchedule schedule,
                                      LocalTime startTime, LocalTime endTime,
                                      LocalTime breakStartTime, LocalTime breakEndTime,
                                      Integer maxOrders, ScheduleStatus status, String remark) {
        groomerScheduleMapper.update(null, new LambdaUpdateWrapper<GroomerSchedule>()
                .eq(GroomerSchedule::getId, schedule.getId())
                .set(GroomerSchedule::getStartTime, startTime)
                .set(GroomerSchedule::getEndTime, endTime)
                .set(GroomerSchedule::getBreakStartTime, breakStartTime)
                .set(GroomerSchedule::getBreakEndTime, breakEndTime)
                .set(GroomerSchedule::getMaxOrders, maxOrders)
                .set(GroomerSchedule::getStatus, status.name())
                .set(GroomerSchedule::getRemark, remark)
                .setSql("version = version + 1"));

        schedule.setStartTime(startTime);
        schedule.setEndTime(endTime);
        schedule.setBreakStartTime(breakStartTime);
        schedule.setBreakEndTime(breakEndTime);
        schedule.setMaxOrders(maxOrders);
        schedule.setStatus(status.name());
        schedule.setRemark(remark);
    }

    private void restoreDeletedSchedule(GroomerSchedule schedule,
                                        LocalTime startTime, LocalTime endTime,
                                        LocalTime breakStartTime, LocalTime breakEndTime,
                                        Integer maxOrders, ScheduleStatus status, String remark) {
        schedule.setStartTime(startTime);
        schedule.setEndTime(endTime);
        schedule.setBreakStartTime(breakStartTime);
        schedule.setBreakEndTime(breakEndTime);
        schedule.setMaxOrders(maxOrders);
        schedule.setStatus(status.name());
        schedule.setRemark(remark);
        schedule.setDeleted(0);
        groomerScheduleMapper.restoreSchedule(schedule);
    }

    private ScheduleVO toVO(GroomerSchedule schedule, GroomerProfile groomer, SysUser user, int activeOrderCount) {
        return new ScheduleVO(
                schedule.getId(),
                schedule.getGroomerId(),
                user != null ? user.getNickname() : null,
                groomer != null ? groomer.getEmployeeNo() : null,
                schedule.getWorkDate(),
                schedule.getStartTime(),
                schedule.getEndTime(),
                schedule.getBreakStartTime(),
                schedule.getBreakEndTime(),
                schedule.getMaxOrders(),
                activeOrderCount,
                schedule.getStatus(),
                schedule.getRemark()
        );
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private record ScheduleKey(Long groomerId, LocalDate workDate) {
    }
}
