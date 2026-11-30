package com.petcare.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.petcare.common.api.ErrorCode;
import com.petcare.common.api.PageResult;
import com.petcare.common.enums.AlertSeverity;
import com.petcare.common.enums.AppointmentStatus;
import com.petcare.common.enums.CancelRequestStatus;
import com.petcare.common.enums.CheckupCoatStatus;
import com.petcare.common.enums.CheckupEarStatus;
import com.petcare.common.enums.CheckupMoodStatus;
import com.petcare.common.enums.CheckupSkinStatus;
import com.petcare.common.enums.FollowUpStatus;
import com.petcare.common.enums.HealthRecordType;
import com.petcare.common.enums.NotificationCategory;
import com.petcare.common.enums.ServiceStage;
import com.petcare.common.enums.UserRole;
import com.petcare.common.exception.BusinessException;
import com.petcare.common.typehandler.AlertTagSnapshot;
import com.petcare.common.util.SecurityUtils;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.AbnormalCheckupVO;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.CheckInRequest;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.CheckupSubmitRequest;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.CheckupSubmitVO;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.FollowUpRequest;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.GroomerDashboardVO;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.GroomerQueueItemVO;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.StageAdvanceRequest;
import com.petcare.entity.Appointment;
import com.petcare.entity.AppointmentItem;
import com.petcare.entity.AppointmentStageLog;
import com.petcare.entity.GroomerProfile;
import com.petcare.entity.GroomingCheckup;
import com.petcare.entity.HealthRecord;
import com.petcare.entity.Pet;
import com.petcare.entity.PetAlertTag;
import com.petcare.entity.SysUser;
import com.petcare.mapper.AppointmentItemMapper;
import com.petcare.mapper.AppointmentMapper;
import com.petcare.mapper.AppointmentStageLogMapper;
import com.petcare.mapper.GroomerProfileMapper;
import com.petcare.mapper.GroomingCheckupMapper;
import com.petcare.mapper.HealthRecordMapper;
import com.petcare.mapper.PetAlertTagMapper;
import com.petcare.mapper.PetMapper;
import com.petcare.mapper.SysUserMapper;
import com.petcare.security.LoginUser;
import com.petcare.service.GroomingCheckupService;
import com.petcare.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class GroomingCheckupServiceImpl implements GroomingCheckupService {

    private static final String STUDIO_INSTITUTION = "宠悦家 PetCare Studio";
    private static final long NO_SHOW_GRACE_MINUTES = 30L;

    private final AppointmentMapper appointmentMapper;
    private final AppointmentItemMapper appointmentItemMapper;
    private final AppointmentStageLogMapper appointmentStageLogMapper;
    private final GroomingCheckupMapper groomingCheckupMapper;
    private final HealthRecordMapper healthRecordMapper;
    private final PetMapper petMapper;
    private final PetAlertTagMapper petAlertTagMapper;
    private final GroomerProfileMapper groomerProfileMapper;
    private final SysUserMapper sysUserMapper;
    private final NotificationService notificationService;

    @Override
    public GroomerDashboardVO getGroomerDashboard() {
        Long groomerId = requireCurrentGroomerId();
        GroomerProfile profile = groomerProfileMapper.selectById(groomerId);
        BigDecimal avgRating = profile != null && profile.getAvgRating() != null
                ? profile.getAvgRating() : BigDecimal.ZERO;
        Integer totalCompletedOrders = profile != null && profile.getCompletedOrders() != null
                ? profile.getCompletedOrders() : 0;

        LocalDate today = LocalDate.now();
        List<Appointment> todayAppointments = appointmentMapper.selectList(
                new LambdaQueryWrapper<Appointment>()
                        .eq(Appointment::getGroomerId, groomerId)
                        .eq(Appointment::getAppointmentDate, today)
                        .in(Appointment::getStatus, List.of(
                                AppointmentStatus.CONFIRMED.name(),
                                AppointmentStatus.IN_SERVICE.name(),
                                AppointmentStatus.COMPLETED.name()
                        ))
                        .orderByAsc(Appointment::getStartTime, Appointment::getId)
        );

        long todayPendingCount = todayAppointments.stream()
                .filter(a -> AppointmentStatus.CONFIRMED.name().equals(a.getStatus()))
                .count();
        long todayInServiceCount = todayAppointments.stream()
                .filter(a -> AppointmentStatus.IN_SERVICE.name().equals(a.getStatus()))
                .count();
        long todayCompletedCount = todayAppointments.stream()
                .filter(a -> AppointmentStatus.COMPLETED.name().equals(a.getStatus()))
                .count();

        List<GroomerQueueItemVO> todayQueue = assembleQueueItems(todayAppointments);
        return new GroomerDashboardVO(
                todayPendingCount,
                todayInServiceCount,
                todayCompletedCount,
                avgRating,
                totalCompletedOrders,
                todayQueue
        );
    }

    @Override
    public PageResult<GroomerQueueItemVO> listGroomerAppointments(String status, LocalDate startDate, LocalDate endDate,
                                                                  long page, long size) {
        Long groomerId = requireCurrentGroomerId();
        long safePage = Math.max(page, 1);
        long safeSize = Math.min(Math.max(size, 1), 100);

        if (startDate != null && endDate != null && endDate.isBefore(startDate)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "结束日期不能早于开始日期");
        }

        LambdaQueryWrapper<Appointment> wrapper = new LambdaQueryWrapper<Appointment>()
                .eq(Appointment::getGroomerId, groomerId)
                .orderByDesc(Appointment::getAppointmentDate)
                .orderByAsc(Appointment::getStartTime)
                .orderByDesc(Appointment::getId);

        if (StringUtils.hasText(status) && !"ALL".equalsIgnoreCase(status.trim())) {
            wrapper.eq(Appointment::getStatus, status.trim().toUpperCase());
        }
        if (startDate != null) {
            wrapper.ge(Appointment::getAppointmentDate, startDate);
        }
        if (endDate != null) {
            wrapper.le(Appointment::getAppointmentDate, endDate);
        }

        Page<Appointment> mpPage = appointmentMapper.selectPage(new Page<>(safePage, safeSize), wrapper);
        List<GroomerQueueItemVO> records = assembleQueueItems(mpPage.getRecords());
        return PageResult.of(records, mpPage.getTotal(), mpPage.getCurrent(), mpPage.getSize());
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public GroomerQueueItemVO checkIn(Long appointmentId, CheckInRequest request) {
        Appointment appointment = requireAssignedAppointment(appointmentId);
        if (!AppointmentStatus.CONFIRMED.name().equals(appointment.getStatus())) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "仅已确认待到店的预约单可执行核销到店");
        }
        if (CancelRequestStatus.PENDING.name().equals(appointment.getCancelRequestStatus())) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "该订单存在待审核退单申请，请先联系管理员处理后再核销");
        }

        String expectedCode = appointment.getVerifyCode();
        String inputCode = request.verifyCode() == null ? "" : request.verifyCode().trim();
        if (!StringUtils.hasText(expectedCode) || !expectedCode.equals(inputCode)) {
            throw new BusinessException(ErrorCode.VERIFY_CODE_MISMATCH);
        }

        String fromStatus = appointment.getStatus();
        String fromStage = appointment.getServiceStage();

        int updated = appointmentMapper.update(null, new LambdaUpdateWrapper<Appointment>()
                .eq(Appointment::getId, appointmentId)
                .eq(Appointment::getStatus, AppointmentStatus.CONFIRMED.name())
                .ne(Appointment::getCancelRequestStatus, CancelRequestStatus.PENDING.name())
                .set(Appointment::getStatus, AppointmentStatus.IN_SERVICE.name())
                .set(Appointment::getServiceStage, ServiceStage.CHECKED_IN.name()));
        if (updated != 1) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "订单状态已变更或存在待审核退单申请，请刷新后重试");
        }

        appointment.setStatus(AppointmentStatus.IN_SERVICE.name());
        appointment.setServiceStage(ServiceStage.CHECKED_IN.name());

        saveStageLog(
                appointmentId,
                fromStatus,
                AppointmentStatus.IN_SERVICE.name(),
                fromStage,
                ServiceStage.CHECKED_IN.name(),
                SecurityUtils.getCurrentUserId(),
                UserRole.GROOMER.name(),
                "核销码验证通过，宠物已到店"
        );

        String petName = resolvePetName(appointment.getPetId());
        notificationService.send(
                appointment.getOwnerId(),
                NotificationCategory.APPOINTMENT,
                truncate("爱宠已核销到店：" + petName, 120),
                truncate(String.format("订单 %s（%s）已完成到店核销，洗护师即将开展洗护前健康初检。",
                        appointment.getOrderNo(), petName), 500),
                "APPOINTMENT",
                appointmentId,
                "APPT:" + appointmentId + ":CHECKED_IN"
        );

        return assembleQueueItems(List.of(appointment)).get(0);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public GroomerQueueItemVO startCheckup(Long appointmentId) {
        Appointment appointment = requireAssignedAppointment(appointmentId);
        if (!AppointmentStatus.IN_SERVICE.name().equals(appointment.getStatus())
                || !ServiceStage.CHECKED_IN.name().equals(appointment.getServiceStage())) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "当前订单未处于已到店状态，无法开始健康初检");
        }

        int updated = appointmentMapper.update(null, new LambdaUpdateWrapper<Appointment>()
                .eq(Appointment::getId, appointmentId)
                .eq(Appointment::getStatus, AppointmentStatus.IN_SERVICE.name())
                .eq(Appointment::getServiceStage, ServiceStage.CHECKED_IN.name())
                .set(Appointment::getServiceStage, ServiceStage.PRE_CHECK.name()));
        if (updated != 1) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "订单状态已变更，请刷新后重试");
        }

        appointment.setServiceStage(ServiceStage.PRE_CHECK.name());

        saveStageLog(
                appointmentId,
                AppointmentStatus.IN_SERVICE.name(),
                AppointmentStatus.IN_SERVICE.name(),
                ServiceStage.CHECKED_IN.name(),
                ServiceStage.PRE_CHECK.name(),
                SecurityUtils.getCurrentUserId(),
                UserRole.GROOMER.name(),
                "开始洗护前健康初检"
        );

        return assembleQueueItems(List.of(appointment)).get(0);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public CheckupSubmitVO submitCheckup(Long appointmentId, CheckupSubmitRequest request) {
        Appointment appointment = requireAssignedAppointment(appointmentId);
        if (!AppointmentStatus.IN_SERVICE.name().equals(appointment.getStatus())
                || !ServiceStage.PRE_CHECK.name().equals(appointment.getServiceStage())) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "当前订单未处于健康初检阶段，无法提交初检单");
        }

        Long existingCheckupCount = groomingCheckupMapper.selectCount(
                new LambdaQueryWrapper<GroomingCheckup>()
                        .eq(GroomingCheckup::getAppointmentId, appointmentId)
        );
        GroomingCheckup existingCheckup = null;
        boolean isRevision = false;
        if (existingCheckupCount != null && existingCheckupCount > 0) {
            existingCheckup = groomingCheckupMapper.selectOne(
                    new LambdaQueryWrapper<GroomingCheckup>()
                            .eq(GroomingCheckup::getAppointmentId, appointmentId)
                            .last("LIMIT 1")
            );
            boolean canRevise = existingCheckup != null
                    && Integer.valueOf(0).equals(existingCheckup.getSuitableForGrooming())
                    && CancelRequestStatus.REJECTED.name().equals(appointment.getCancelRequestStatus());
            if (!canRevise) {
                throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "该订单已完成健康初检，请勿重复提交");
            }
            isRevision = true;
        }

        // 强制安全护栏：必须明确勾选确认宠物禁忌标签
        if (!Boolean.TRUE.equals(request.alertConfirmed())) {
            throw new BusinessException(ErrorCode.CHECKUP_ALERT_UNCONFIRMED);
        }

        boolean hasAbnormality = request.skinStatus() != CheckupSkinStatus.NORMAL
                || request.earStatus() != CheckupEarStatus.NORMAL
                || request.coatStatus() != CheckupCoatStatus.NORMAL
                || request.moodStatus() != CheckupMoodStatus.CALM;

        String findings = trimToNull(request.findings());
        if (hasAbnormality && findings == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "初检发现异常时请填写具体检查描述");
        }

        boolean suitable = Boolean.TRUE.equals(request.suitableForGrooming());
        boolean needFollowUp = hasAbnormality || !suitable;
        String followUpStatus = needFollowUp ? FollowUpStatus.PENDING.name() : FollowUpStatus.NONE.name();
        List<String> photoUrls = request.photoUrls() == null
                ? Collections.emptyList()
                : request.photoUrls().stream()
                .filter(StringUtils::hasText)
                .map(String::trim)
                .toList();

        LocalDateTime now = LocalDateTime.now();
        LocalDate today = LocalDate.now();
        Long currentUserId = SecurityUtils.getCurrentUserId();

        // 1. 持久化或修订洗护前健康初检记录（保留 uk_checkup_appt 唯一约束，修订直接覆盖原记录）
        GroomingCheckup checkup;
        BigDecimal previousWeightKg = null;
        if (isRevision) {
            checkup = existingCheckup;
            previousWeightKg = existingCheckup.getWeightKg();
            checkup.setAlertConfirmed(1);
            checkup.setAlertConfirmedAt(now);
            checkup.setSkinStatus(request.skinStatus().name());
            checkup.setEarStatus(request.earStatus().name());
            checkup.setCoatStatus(request.coatStatus().name());
            checkup.setMoodStatus(request.moodStatus().name());
            checkup.setWeightKg(request.weightKg());
            checkup.setHasAbnormality(hasAbnormality ? 1 : 0);
            checkup.setSuitableForGrooming(suitable ? 1 : 0);
            checkup.setFindings(findings);
            checkup.setPhotoUrls(photoUrls);
            checkup.setFollowUpStatus(followUpStatus);
            checkup.setFollowUpNote(null);
            checkup.setFollowedBy(null);
            checkup.setFollowedAt(null);
            groomingCheckupMapper.updateById(checkup);

            // 修订重检时 followUpStatus 已重置（PENDING/NONE），统一清空历史跟进三字段及可置空标量字段
            LambdaUpdateWrapper<GroomingCheckup> clearWrapper = new LambdaUpdateWrapper<GroomingCheckup>()
                    .eq(GroomingCheckup::getId, checkup.getId())
                    .set(GroomingCheckup::getFollowUpNote, null)
                    .set(GroomingCheckup::getFollowedBy, null)
                    .set(GroomingCheckup::getFollowedAt, null);
            if (findings == null) {
                clearWrapper.set(GroomingCheckup::getFindings, null);
            }
            if (request.weightKg() == null) {
                clearWrapper.set(GroomingCheckup::getWeightKg, null);
            }
            groomingCheckupMapper.update(null, clearWrapper);
        } else {
            checkup = new GroomingCheckup();
            checkup.setAppointmentId(appointmentId);
            checkup.setPetId(appointment.getPetId());
            checkup.setGroomerId(appointment.getGroomerId());
            checkup.setAlertConfirmed(1);
            checkup.setAlertConfirmedAt(now);
            checkup.setSkinStatus(request.skinStatus().name());
            checkup.setEarStatus(request.earStatus().name());
            checkup.setCoatStatus(request.coatStatus().name());
            checkup.setMoodStatus(request.moodStatus().name());
            checkup.setWeightKg(request.weightKg());
            checkup.setHasAbnormality(hasAbnormality ? 1 : 0);
            checkup.setSuitableForGrooming(suitable ? 1 : 0);
            checkup.setFindings(findings);
            checkup.setPhotoUrls(photoUrls);
            checkup.setFollowUpStatus(followUpStatus);
            groomingCheckupMapper.insert(checkup);
        }

        // 2. 原子同步写入或覆盖更新宠物健康档案（洗护初检记录）
        String summaryDetails = buildCheckupSummary(
                request.skinStatus(),
                request.earStatus(),
                request.coatStatus(),
                request.moodStatus(),
                suitable,
                findings
        );
        HealthRecord checkupHealthRecord = null;
        if (isRevision) {
            checkupHealthRecord = healthRecordMapper.selectOne(
                    new LambdaQueryWrapper<HealthRecord>()
                            .eq(HealthRecord::getSourceCheckupId, checkup.getId())
                            .eq(HealthRecord::getRecordType, HealthRecordType.GROOMING_CHECK.name())
                            .last("LIMIT 1")
            );
            if (checkupHealthRecord != null) {
                checkupHealthRecord.setRecordDate(today);
                checkupHealthRecord.setWeightKg(request.weightKg());
                checkupHealthRecord.setIsAbnormal(needFollowUp ? 1 : 0);
                checkupHealthRecord.setDetails(summaryDetails);
                checkupHealthRecord.setAttachmentUrls(photoUrls);
                healthRecordMapper.updateById(checkupHealthRecord);
                if (request.weightKg() == null) {
                    healthRecordMapper.update(null, new LambdaUpdateWrapper<HealthRecord>()
                            .eq(HealthRecord::getId, checkupHealthRecord.getId())
                            .set(HealthRecord::getWeightKg, null));
                }
            }
        }
        if (checkupHealthRecord == null) {
            checkupHealthRecord = new HealthRecord();
            checkupHealthRecord.setPetId(appointment.getPetId());
            checkupHealthRecord.setRecordType(HealthRecordType.GROOMING_CHECK.name());
            checkupHealthRecord.setTitle("门店洗护健康初检");
            checkupHealthRecord.setRecordDate(today);
            checkupHealthRecord.setInstitution(STUDIO_INSTITUTION);
            checkupHealthRecord.setWeightKg(request.weightKg());
            checkupHealthRecord.setIsAbnormal(needFollowUp ? 1 : 0);
            checkupHealthRecord.setDetails(summaryDetails);
            checkupHealthRecord.setAttachmentUrls(photoUrls);
            checkupHealthRecord.setSourceCheckupId(checkup.getId());
            checkupHealthRecord.setCreatedBy(currentUserId);
            checkupHealthRecord.setCreatedRole(UserRole.GROOMER.name());
            healthRecordMapper.insert(checkupHealthRecord);
        }

        // 3. 条件同步写入或更新体重记录并刷新宠物最新体重（修订时避免重复插入同日初检体重记录）
        Long syncedWeightRecordId = null;
        if (isRevision) {
            HealthRecord existingWeightRecord = healthRecordMapper.selectOne(
                    new LambdaQueryWrapper<HealthRecord>()
                            .eq(HealthRecord::getSourceCheckupId, checkup.getId())
                            .eq(HealthRecord::getRecordType, HealthRecordType.WEIGHT.name())
                            .last("LIMIT 1")
            );
            if (request.weightKg() != null) {
                boolean weightChanged = previousWeightKg == null
                        || previousWeightKg.compareTo(request.weightKg()) != 0;
                if (existingWeightRecord != null) {
                    syncedWeightRecordId = existingWeightRecord.getId();
                    boolean recordWeightChanged = existingWeightRecord.getWeightKg() == null
                            || existingWeightRecord.getWeightKg().compareTo(request.weightKg()) != 0;
                    if (weightChanged || recordWeightChanged) {
                        healthRecordMapper.update(null, new LambdaUpdateWrapper<HealthRecord>()
                                .eq(HealthRecord::getId, existingWeightRecord.getId())
                                .set(HealthRecord::getRecordDate, today)
                                .set(HealthRecord::getWeightKg, request.weightKg()));
                        petMapper.update(null, new LambdaUpdateWrapper<Pet>()
                                .eq(Pet::getId, appointment.getPetId())
                                .set(Pet::getWeightKg, request.weightKg()));
                    }
                } else {
                    HealthRecord weightRecord = new HealthRecord();
                    weightRecord.setPetId(appointment.getPetId());
                    weightRecord.setRecordType(HealthRecordType.WEIGHT.name());
                    weightRecord.setTitle("门店洗护称重同步");
                    weightRecord.setRecordDate(today);
                    weightRecord.setInstitution(STUDIO_INSTITUTION);
                    weightRecord.setWeightKg(request.weightKg());
                    weightRecord.setIsAbnormal(0);
                    weightRecord.setDetails("洗护前健康初检自动同步体重。");
                    weightRecord.setAttachmentUrls(Collections.emptyList());
                    weightRecord.setSourceCheckupId(checkup.getId());
                    weightRecord.setCreatedBy(currentUserId);
                    weightRecord.setCreatedRole(UserRole.GROOMER.name());
                    healthRecordMapper.insert(weightRecord);
                    syncedWeightRecordId = weightRecord.getId();

                    petMapper.update(null, new LambdaUpdateWrapper<Pet>()
                            .eq(Pet::getId, appointment.getPetId())
                            .set(Pet::getWeightKg, request.weightKg()));
                }
            } else if (existingWeightRecord != null) {
                healthRecordMapper.deleteById(existingWeightRecord.getId());
                HealthRecord latestWeight = healthRecordMapper.selectOne(
                        new LambdaQueryWrapper<HealthRecord>()
                                .eq(HealthRecord::getPetId, appointment.getPetId())
                                .eq(HealthRecord::getRecordType, HealthRecordType.WEIGHT.name())
                                .isNotNull(HealthRecord::getWeightKg)
                                .ne(HealthRecord::getId, existingWeightRecord.getId())
                                .orderByDesc(HealthRecord::getRecordDate, HealthRecord::getId)
                                .last("LIMIT 1")
                );
                if (latestWeight != null) {
                    petMapper.update(null, new LambdaUpdateWrapper<Pet>()
                            .eq(Pet::getId, appointment.getPetId())
                            .set(Pet::getWeightKg, latestWeight.getWeightKg()));
                }
                syncedWeightRecordId = null;
            }
        } else if (request.weightKg() != null) {
            HealthRecord weightRecord = new HealthRecord();
            weightRecord.setPetId(appointment.getPetId());
            weightRecord.setRecordType(HealthRecordType.WEIGHT.name());
            weightRecord.setTitle("门店洗护称重同步");
            weightRecord.setRecordDate(today);
            weightRecord.setInstitution(STUDIO_INSTITUTION);
            weightRecord.setWeightKg(request.weightKg());
            weightRecord.setIsAbnormal(0);
            weightRecord.setDetails("洗护前健康初检自动同步体重。");
            weightRecord.setAttachmentUrls(Collections.emptyList());
            weightRecord.setSourceCheckupId(checkup.getId());
            weightRecord.setCreatedBy(currentUserId);
            weightRecord.setCreatedRole(UserRole.GROOMER.name());
            healthRecordMapper.insert(weightRecord);
            syncedWeightRecordId = weightRecord.getId();

            petMapper.update(null, new LambdaUpdateWrapper<Pet>()
                    .eq(Pet::getId, appointment.getPetId())
                    .set(Pet::getWeightKg, request.weightKg()));
        }

        // 4. 驱动订单阶段流转或挂起中止申请（CAS 防并发竞态）
        String nextServiceStage;
        if (isRevision) {
            if (suitable) {
                nextServiceStage = ServiceStage.WASHING.name();
                int updated = appointmentMapper.update(null, new LambdaUpdateWrapper<Appointment>()
                        .eq(Appointment::getId, appointmentId)
                        .eq(Appointment::getStatus, AppointmentStatus.IN_SERVICE.name())
                        .eq(Appointment::getServiceStage, ServiceStage.PRE_CHECK.name())
                        .eq(Appointment::getCancelRequestStatus, CancelRequestStatus.REJECTED.name())
                        .set(Appointment::getServiceStage, nextServiceStage)
                        .set(Appointment::getCancelRequestStatus, CancelRequestStatus.NONE.name())
                        .set(Appointment::getCancelReason, null));
                if (updated != 1) {
                    throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "订单状态已变更，请刷新后重试");
                }
                saveStageLog(
                        appointmentId,
                        AppointmentStatus.IN_SERVICE.name(),
                        AppointmentStatus.IN_SERVICE.name(),
                        ServiceStage.PRE_CHECK.name(),
                        nextServiceStage,
                        currentUserId,
                        UserRole.GROOMER.name(),
                        "洗护师修订初检单并确认适宜洗护，已重置中止状态并进入洗浴阶段"
                );
            } else {
                nextServiceStage = ServiceStage.PRE_CHECK.name();
                String abortDetail = findings != null ? findings : "洗护师评估暂不适宜洗护";
                String cancelReason = truncate("健康初检不适宜洗护：" + abortDetail, 255);
                int updated = appointmentMapper.update(null, new LambdaUpdateWrapper<Appointment>()
                        .eq(Appointment::getId, appointmentId)
                        .eq(Appointment::getStatus, AppointmentStatus.IN_SERVICE.name())
                        .eq(Appointment::getServiceStage, ServiceStage.PRE_CHECK.name())
                        .eq(Appointment::getCancelRequestStatus, CancelRequestStatus.REJECTED.name())
                        .set(Appointment::getCancelRequestStatus, CancelRequestStatus.PENDING.name())
                        .set(Appointment::getCancelReason, cancelReason));
                if (updated != 1) {
                    throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "订单状态已变更，请刷新后重试");
                }
                saveStageLog(
                        appointmentId,
                        AppointmentStatus.IN_SERVICE.name(),
                        AppointmentStatus.IN_SERVICE.name(),
                        ServiceStage.PRE_CHECK.name(),
                        nextServiceStage,
                        currentUserId,
                        UserRole.GROOMER.name(),
                        truncate("洗护师修订初检单后仍判定不适宜洗护，已重新发起中止服务申请待管理员复审：" + abortDetail, 255)
                );
            }
        } else if (suitable) {
            nextServiceStage = ServiceStage.WASHING.name();
            int updated = appointmentMapper.update(null, new LambdaUpdateWrapper<Appointment>()
                    .eq(Appointment::getId, appointmentId)
                    .eq(Appointment::getStatus, AppointmentStatus.IN_SERVICE.name())
                    .eq(Appointment::getServiceStage, ServiceStage.PRE_CHECK.name())
                    .set(Appointment::getServiceStage, nextServiceStage));
            if (updated != 1) {
                Appointment latest = appointmentMapper.selectById(appointmentId);
                if (latest == null
                        || !AppointmentStatus.IN_SERVICE.name().equals(latest.getStatus())
                        || !ServiceStage.PRE_CHECK.name().equals(latest.getServiceStage())) {
                    throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "订单状态已变更，请刷新后重试");
                }
            }
            saveStageLog(
                    appointmentId,
                    AppointmentStatus.IN_SERVICE.name(),
                    AppointmentStatus.IN_SERVICE.name(),
                    ServiceStage.PRE_CHECK.name(),
                    nextServiceStage,
                    currentUserId,
                    UserRole.GROOMER.name(),
                    "已确认禁忌标签并提交初检单，进入洗浴阶段"
            );
        } else {
            nextServiceStage = ServiceStage.PRE_CHECK.name();
            String abortDetail = findings != null ? findings : "洗护师评估暂不适宜洗护";
            String cancelReason = truncate("健康初检不适宜洗护：" + abortDetail, 255);
            int updated = appointmentMapper.update(null, new LambdaUpdateWrapper<Appointment>()
                    .eq(Appointment::getId, appointmentId)
                    .eq(Appointment::getStatus, AppointmentStatus.IN_SERVICE.name())
                    .eq(Appointment::getServiceStage, ServiceStage.PRE_CHECK.name())
                    .set(Appointment::getCancelRequestStatus, CancelRequestStatus.PENDING.name())
                    .set(Appointment::getCancelReason, cancelReason));
            if (updated != 1) {
                Appointment latest = appointmentMapper.selectById(appointmentId);
                if (latest == null
                        || !AppointmentStatus.IN_SERVICE.name().equals(latest.getStatus())
                        || !ServiceStage.PRE_CHECK.name().equals(latest.getServiceStage())) {
                    throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "订单状态已变更，请刷新后重试");
                }
            }
            saveStageLog(
                    appointmentId,
                    AppointmentStatus.IN_SERVICE.name(),
                    AppointmentStatus.IN_SERVICE.name(),
                    ServiceStage.PRE_CHECK.name(),
                    nextServiceStage,
                    currentUserId,
                    UserRole.GROOMER.name(),
                    truncate("健康初检不适宜洗护，已发起中止服务申请待管理员退款审核：" + abortDetail, 255)
            );
        }

        // 5. 异常或不宜洗护预警通知（宠物主 + 全体启用管理员）
        boolean alertDispatched = false;
        if (needFollowUp) {
            String petName = resolvePetName(appointment.getPetId());
            LoginUser currentUser = SecurityUtils.getCurrentUser();
            String groomerName = StringUtils.hasText(currentUser.getNickname())
                    ? currentUser.getNickname() : "洗护师";
            String alertDetail = findings != null ? findings : summaryDetails;
            String ownerDedupeKey = isRevision ? null : ("CHECKUP:" + checkup.getId() + ":OWNER");
            String adminDedupePrefix = isRevision ? null : ("CHECKUP:" + checkup.getId());

            String ownerTitle = truncate(
                    suitable ? ("洗护初检发现健康提醒：" + petName) : ("洗护初检建议中止洗护：" + petName),
                    120
            );
            String ownerContent = truncate(
                    String.format("洗护师%s在订单 %s 的洗护前初检中发现%s存在健康异常或暂不适宜洗护情况（%s），已同步记录至健康档案，请及时关注。",
                            groomerName, appointment.getOrderNo(), petName, alertDetail),
                    500
            );
            notificationService.send(
                    appointment.getOwnerId(),
                    NotificationCategory.HEALTH_ALERT,
                    ownerTitle,
                    ownerContent,
                    "CHECKUP",
                    checkup.getId(),
                    ownerDedupeKey
            );

            String adminTitle = truncate(
                    suitable ? ("待跟进初检异常：" + petName)
                            : (isRevision ? ("初检修订后仍不宜洗护待复审：" + petName)
                            : ("初检不适宜洗护待退款审核：" + petName)),
                    120
            );
            String adminContent = truncate(
                    String.format("订单 %s（%s）洗护前初检%s（%s），请在健康异常台账或订单调度中及时跟进处理。",
                            appointment.getOrderNo(),
                            petName,
                            suitable ? "发现健康异常"
                                    : (isRevision ? "修订后仍判定不适宜洗护并再次申请中止退款复审"
                                    : "判定不适宜洗护并申请中止退款"),
                            alertDetail),
                    500
            );
            notificationService.sendToAllAdmins(
                    NotificationCategory.HEALTH_ALERT,
                    adminTitle,
                    adminContent,
                    "CHECKUP",
                    checkup.getId(),
                    adminDedupePrefix
            );
            alertDispatched = true;
        }

        return new CheckupSubmitVO(
                checkup.getId(),
                appointmentId,
                hasAbnormality,
                checkupHealthRecord.getId(),
                syncedWeightRecordId,
                nextServiceStage,
                alertDispatched
        );
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public GroomerQueueItemVO advanceStage(Long appointmentId, StageAdvanceRequest request) {
        Appointment appointment = requireAssignedAppointment(appointmentId);
        if (!AppointmentStatus.IN_SERVICE.name().equals(appointment.getStatus())) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "当前订单未处于服务中状态，无法推进洗护阶段");
        }

        ServiceStage currentStage = parseServiceStage(appointment.getServiceStage());
        ServiceStage targetStage = request.targetStage();

        // 针对 PRE_CHECK -> WASHING 给出精确安全拦截错误码；若初检已通过则执行原子 CAS 推进
        if (currentStage == ServiceStage.PRE_CHECK && targetStage == ServiceStage.WASHING) {
            GroomingCheckup checkup = groomingCheckupMapper.selectOne(
                    new LambdaQueryWrapper<GroomingCheckup>()
                            .eq(GroomingCheckup::getAppointmentId, appointmentId)
                            .last("LIMIT 1")
            );
            if (checkup == null || !Integer.valueOf(1).equals(checkup.getAlertConfirmed())) {
                throw new BusinessException(ErrorCode.CHECKUP_ALERT_UNCONFIRMED);
            }
            if (!Integer.valueOf(1).equals(checkup.getSuitableForGrooming())) {
                throw new BusinessException(ErrorCode.CHECKUP_UNSUITABLE_FOR_WASH);
            }
            if (CancelRequestStatus.PENDING.name().equals(appointment.getCancelRequestStatus())) {
                throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "该订单存在待审核中止申请，无法推进至洗浴阶段");
            }
            int updated = appointmentMapper.update(null, new LambdaUpdateWrapper<Appointment>()
                    .eq(Appointment::getId, appointmentId)
                    .eq(Appointment::getStatus, AppointmentStatus.IN_SERVICE.name())
                    .eq(Appointment::getServiceStage, currentStage.name())
                    .ne(Appointment::getCancelRequestStatus, CancelRequestStatus.PENDING.name())
                    .set(Appointment::getServiceStage, ServiceStage.WASHING.name()));
            if (updated != 1) {
                throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "订单状态已变更，请刷新后重试");
            }
            appointment.setServiceStage(ServiceStage.WASHING.name());
            String preCheckNote = trimToNull(request.note());
            saveStageLog(
                    appointmentId,
                    AppointmentStatus.IN_SERVICE.name(),
                    AppointmentStatus.IN_SERVICE.name(),
                    currentStage.name(),
                    ServiceStage.WASHING.name(),
                    SecurityUtils.getCurrentUserId(),
                    UserRole.GROOMER.name(),
                    truncate(preCheckNote != null ? preCheckNote : "初检已确认适宜洗护，进入洗浴阶段", 255)
            );
            return assembleQueueItems(List.of(appointment)).get(0);
        }

        boolean validTransition = (currentStage == ServiceStage.WASHING && targetStage == ServiceStage.GROOMING)
                || (currentStage == ServiceStage.GROOMING && targetStage == ServiceStage.READY_PICKUP)
                || (currentStage == ServiceStage.READY_PICKUP && targetStage == ServiceStage.FINISHED);
        if (!validTransition) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION);
        }

        Long currentUserId = SecurityUtils.getCurrentUserId();
        String careAdvice = trimToNull(request.careAdvice());
        String note = trimToNull(request.note());
        String petName = resolvePetName(appointment.getPetId());

        if (targetStage == ServiceStage.GROOMING) {
            int updated = appointmentMapper.update(null, new LambdaUpdateWrapper<Appointment>()
                    .eq(Appointment::getId, appointmentId)
                    .eq(Appointment::getStatus, AppointmentStatus.IN_SERVICE.name())
                    .eq(Appointment::getServiceStage, currentStage.name())
                    .set(Appointment::getServiceStage, ServiceStage.GROOMING.name()));
            if (updated != 1) {
                throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "订单状态已变更，请刷新后重试");
            }
            appointment.setServiceStage(ServiceStage.GROOMING.name());

            saveStageLog(
                    appointmentId,
                    AppointmentStatus.IN_SERVICE.name(),
                    AppointmentStatus.IN_SERVICE.name(),
                    currentStage.name(),
                    ServiceStage.GROOMING.name(),
                    currentUserId,
                    UserRole.GROOMER.name(),
                    truncate(note != null ? note : "洗浴完成，进入吹干造型阶段", 255)
            );
        } else if (targetStage == ServiceStage.READY_PICKUP) {
            int updated = appointmentMapper.update(null, new LambdaUpdateWrapper<Appointment>()
                    .eq(Appointment::getId, appointmentId)
                    .eq(Appointment::getStatus, AppointmentStatus.IN_SERVICE.name())
                    .eq(Appointment::getServiceStage, currentStage.name())
                    .set(Appointment::getServiceStage, ServiceStage.READY_PICKUP.name()));
            if (updated != 1) {
                throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "订单状态已变更，请刷新后重试");
            }
            appointment.setServiceStage(ServiceStage.READY_PICKUP.name());

            if (careAdvice != null) {
                GroomingCheckup checkup = groomingCheckupMapper.selectOne(
                        new LambdaQueryWrapper<GroomingCheckup>()
                                .eq(GroomingCheckup::getAppointmentId, appointmentId)
                                .last("LIMIT 1")
                );
                if (checkup != null) {
                    groomingCheckupMapper.update(null, new LambdaUpdateWrapper<GroomingCheckup>()
                            .eq(GroomingCheckup::getId, checkup.getId())
                            .set(GroomingCheckup::getCareAdvice, careAdvice));

                    HealthRecord linkedRecord = healthRecordMapper.selectOne(
                            new LambdaQueryWrapper<HealthRecord>()
                                    .eq(HealthRecord::getSourceCheckupId, checkup.getId())
                                    .eq(HealthRecord::getRecordType, HealthRecordType.GROOMING_CHECK.name())
                                    .last("LIMIT 1")
                    );
                    if (linkedRecord != null) {
                        String mergedDetails = appendCareAdvice(linkedRecord.getDetails(), careAdvice);
                        healthRecordMapper.update(null, new LambdaUpdateWrapper<HealthRecord>()
                                .eq(HealthRecord::getId, linkedRecord.getId())
                                .set(HealthRecord::getDetails, mergedDetails));
                    }
                }
            }

            saveStageLog(
                    appointmentId,
                    AppointmentStatus.IN_SERVICE.name(),
                    AppointmentStatus.IN_SERVICE.name(),
                    currentStage.name(),
                    ServiceStage.READY_PICKUP.name(),
                    currentUserId,
                    UserRole.GROOMER.name(),
                    truncate(note != null ? note : "洗护完成，已发送待接回通知", 255)
            );

            String pickupContent = careAdvice != null
                    ? String.format("订单 %s（%s）已完成全部洗护造型，现等待您到店接回。居家护理建议：%s",
                    appointment.getOrderNo(), petName, careAdvice)
                    : String.format("订单 %s（%s）已完成全部洗护造型，现等待您到店接回。",
                    appointment.getOrderNo(), petName);
            notificationService.send(
                    appointment.getOwnerId(),
                    NotificationCategory.APPOINTMENT,
                    truncate("爱宠洗护完成，请到店接回：" + petName, 120),
                    truncate(pickupContent, 500),
                    "APPOINTMENT",
                    appointmentId,
                    "APPT:" + appointmentId + ":READY_PICKUP"
            );
        } else {
            LocalDateTime now = LocalDateTime.now();
            int updated = appointmentMapper.update(null, new LambdaUpdateWrapper<Appointment>()
                    .eq(Appointment::getId, appointmentId)
                    .eq(Appointment::getStatus, AppointmentStatus.IN_SERVICE.name())
                    .eq(Appointment::getServiceStage, currentStage.name())
                    .set(Appointment::getStatus, AppointmentStatus.COMPLETED.name())
                    .set(Appointment::getServiceStage, ServiceStage.FINISHED.name())
                    .set(Appointment::getCompletedAt, now));
            if (updated != 1) {
                throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "订单状态已变更，请刷新后重试");
            }
            appointment.setStatus(AppointmentStatus.COMPLETED.name());
            appointment.setServiceStage(ServiceStage.FINISHED.name());
            appointment.setCompletedAt(now);

            // 仅在订单 CAS 更新为 COMPLETED 成功后执行完单数自增，杜绝并发双击双倍累加
            groomerProfileMapper.update(null, new LambdaUpdateWrapper<GroomerProfile>()
                    .eq(GroomerProfile::getId, appointment.getGroomerId())
                    .setSql("completed_orders = completed_orders + 1"));

            saveStageLog(
                    appointmentId,
                    AppointmentStatus.IN_SERVICE.name(),
                    AppointmentStatus.COMPLETED.name(),
                    currentStage.name(),
                    ServiceStage.FINISHED.name(),
                    currentUserId,
                    UserRole.GROOMER.name(),
                    truncate(note != null ? note : "宠物主核对满意并安全接回，服务完成", 255)
            );

            notificationService.send(
                    appointment.getOwnerId(),
                    NotificationCategory.APPOINTMENT,
                    truncate("本次洗护服务已完成：" + petName, 120),
                    truncate(String.format("订单 %s（%s）已圆满完成交接，健康初检记录已归档。欢迎为本次洗护服务留下评价！",
                            appointment.getOrderNo(), petName), 500),
                    "APPOINTMENT",
                    appointmentId,
                    "APPT:" + appointmentId + ":FINISHED"
            );
        }

        return assembleQueueItems(List.of(appointment)).get(0);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public GroomerQueueItemVO markNoShow(Long appointmentId) {
        Appointment appointment = appointmentMapper.selectById(appointmentId);
        if (appointment == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "预约订单不存在");
        }
        if (!SecurityUtils.isAdmin()) {
            Long groomerId = requireCurrentGroomerId();
            if (!groomerId.equals(appointment.getGroomerId())) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "无权操作其他洗护师的预约订单");
            }
        }

        if (!AppointmentStatus.CONFIRMED.name().equals(appointment.getStatus())) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "仅已确认待到店的预约单可标记爽约");
        }
        if (CancelRequestStatus.PENDING.name().equals(appointment.getCancelRequestStatus())) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "该订单存在待审核退单申请，请先等待门店管理员审批");
        }

        LocalDateTime noShowThreshold = LocalDateTime.of(
                appointment.getAppointmentDate(),
                appointment.getStartTime()
        ).plusMinutes(NO_SHOW_GRACE_MINUTES);
        if (!LocalDateTime.now().isAfter(noShowThreshold)) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "预约开始未超过 30 分钟，暂不可标记爽约");
        }

        String currentStage = StringUtils.hasText(appointment.getServiceStage())
                ? appointment.getServiceStage() : ServiceStage.NONE.name();

        int updated = appointmentMapper.update(null, new LambdaUpdateWrapper<Appointment>()
                .eq(Appointment::getId, appointmentId)
                .eq(Appointment::getStatus, AppointmentStatus.CONFIRMED.name())
                .ne(Appointment::getCancelRequestStatus, CancelRequestStatus.PENDING.name())
                .set(Appointment::getStatus, AppointmentStatus.NO_SHOW.name()));
        if (updated != 1) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "订单状态已变更或存在待审核退单申请，请刷新后重试");
        }
        appointment.setStatus(AppointmentStatus.NO_SHOW.name());

        saveStageLog(
                appointmentId,
                AppointmentStatus.CONFIRMED.name(),
                AppointmentStatus.NO_SHOW.name(),
                currentStage,
                currentStage,
                SecurityUtils.getCurrentUserId(),
                SecurityUtils.getCurrentRole(),
                "超过预约开始时间 30 分钟未到店，已标记爽约"
        );

        String petName = resolvePetName(appointment.getPetId());
        notificationService.send(
                appointment.getOwnerId(),
                NotificationCategory.APPOINTMENT,
                truncate("预约超时未到店通知：" + petName, 120),
                truncate(String.format("订单 %s（%s）超过预约开始时间 30 分钟未到店核销，已标记为爽约。如有疑问请联系门店协助处理。",
                        appointment.getOrderNo(), petName), 500),
                "APPOINTMENT",
                appointmentId,
                "APPT:" + appointmentId + ":NO_SHOW"
        );

        return assembleQueueItems(List.of(appointment)).get(0);
    }

    @Override
    public PageResult<AbnormalCheckupVO> pageAbnormalCheckups(String followUpStatus, long page, long size) {
        long safePage = Math.max(page, 1);
        long safeSize = Math.min(Math.max(size, 1), 100);

        String normalizedFollowUpStatus = (StringUtils.hasText(followUpStatus)
                && !"ALL".equalsIgnoreCase(followUpStatus.trim()))
                ? followUpStatus.trim().toUpperCase()
                : null;

        IPage<GroomingCheckup> mpPage = groomingCheckupMapper.selectAbnormalCheckupPage(
                new Page<>(safePage, safeSize),
                normalizedFollowUpStatus
        );
        List<AbnormalCheckupVO> records = assembleAbnormalCheckups(mpPage.getRecords());
        return PageResult.of(records, mpPage.getTotal(), mpPage.getCurrent(), mpPage.getSize());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AbnormalCheckupVO recordFollowUp(Long checkupId, FollowUpRequest request) {
        GroomingCheckup checkup = groomingCheckupMapper.selectById(checkupId);
        if (checkup == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "初检记录不存在");
        }
        if (!Integer.valueOf(1).equals(checkup.getHasAbnormality())
                && Integer.valueOf(1).equals(checkup.getSuitableForGrooming())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "该初检记录无健康异常，无需登记回访跟进");
        }

        LocalDateTime now = LocalDateTime.now();
        Long adminUserId = SecurityUtils.getCurrentUserId();
        String followUpNote = request.followUpNote().trim();

        groomingCheckupMapper.update(null, new LambdaUpdateWrapper<GroomingCheckup>()
                .eq(GroomingCheckup::getId, checkupId)
                .set(GroomingCheckup::getFollowUpStatus, FollowUpStatus.FOLLOWED.name())
                .set(GroomingCheckup::getFollowUpNote, followUpNote)
                .set(GroomingCheckup::getFollowedBy, adminUserId)
                .set(GroomingCheckup::getFollowedAt, now));

        checkup.setFollowUpStatus(FollowUpStatus.FOLLOWED.name());
        checkup.setFollowUpNote(followUpNote);
        checkup.setFollowedBy(adminUserId);
        checkup.setFollowedAt(now);

        return assembleAbnormalCheckups(List.of(checkup)).get(0);
    }

    private Long requireCurrentGroomerId() {
        LoginUser current = SecurityUtils.getCurrentUser();
        if (current.getGroomerId() != null) {
            return current.getGroomerId();
        }
        GroomerProfile profile = groomerProfileMapper.selectOne(
                new LambdaQueryWrapper<GroomerProfile>()
                        .eq(GroomerProfile::getUserId, current.getUserId())
                        .last("LIMIT 1")
        );
        if (profile != null) {
            return profile.getId();
        }
        throw new BusinessException(ErrorCode.FORBIDDEN, "当前账号未绑定洗护师档案");
    }

    private Appointment requireAssignedAppointment(Long appointmentId) {
        Appointment appointment = appointmentMapper.selectById(appointmentId);
        if (appointment == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "预约订单不存在");
        }
        Long groomerId = requireCurrentGroomerId();
        if (!groomerId.equals(appointment.getGroomerId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "无权操作其他洗护师的预约订单");
        }
        return appointment;
    }

    private List<GroomerQueueItemVO> assembleQueueItems(List<Appointment> appointments) {
        if (appointments == null || appointments.isEmpty()) {
            return Collections.emptyList();
        }

        Set<Long> appointmentIds = appointments.stream()
                .map(Appointment::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<Long> ownerIds = appointments.stream()
                .map(Appointment::getOwnerId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<Long> petIds = appointments.stream()
                .map(Appointment::getPetId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        Map<Long, SysUser> ownerMap = ownerIds.isEmpty() ? Collections.emptyMap()
                : sysUserMapper.selectBatchIds(ownerIds).stream()
                .collect(Collectors.toMap(SysUser::getId, Function.identity(), (a, b) -> a));

        List<Pet> pets = petIds.isEmpty() ? Collections.emptyList()
                : petMapper.selectBatchIdsIncludeDeleted(petIds);
        if ((pets == null || pets.isEmpty()) && !petIds.isEmpty()) {
            pets = petMapper.selectBatchIds(petIds);
        }
        Map<Long, Pet> petMap = pets == null ? Collections.emptyMap()
                : pets.stream()
                .collect(Collectors.toMap(Pet::getId, Function.identity(), (a, b) -> a));

        Map<Long, List<PetAlertTag>> liveAlertTagsByPet = petIds.isEmpty() ? Collections.emptyMap()
                : petAlertTagMapper.selectList(new LambdaQueryWrapper<PetAlertTag>()
                        .in(PetAlertTag::getPetId, petIds))
                .stream()
                .collect(Collectors.groupingBy(PetAlertTag::getPetId));

        Map<Long, List<AppointmentItem>> itemsByAppt = appointmentIds.isEmpty() ? Collections.emptyMap()
                : appointmentItemMapper.selectList(new LambdaQueryWrapper<AppointmentItem>()
                        .in(AppointmentItem::getAppointmentId, appointmentIds)
                        .orderByAsc(AppointmentItem::getId))
                .stream()
                .collect(Collectors.groupingBy(AppointmentItem::getAppointmentId));

        Map<Long, GroomingCheckup> checkupByAppt = appointmentIds.isEmpty() ? Collections.emptyMap()
                : groomingCheckupMapper.selectList(new LambdaQueryWrapper<GroomingCheckup>()
                        .in(GroomingCheckup::getAppointmentId, appointmentIds))
                .stream()
                .collect(Collectors.toMap(GroomingCheckup::getAppointmentId, Function.identity(), (a, b) -> a));

        return appointments.stream().map(appt -> {
            SysUser owner = ownerMap.get(appt.getOwnerId());
            Pet pet = petMap.get(appt.getPetId());
            List<PetAlertTag> alertTags = resolveAlertTags(appt, liveAlertTagsByPet.get(appt.getPetId()));
            List<String> itemNames = itemsByAppt.getOrDefault(appt.getId(), Collections.emptyList()).stream()
                    .map(AppointmentItem::getServiceName)
                    .toList();

            boolean petDeleted = pet == null || Integer.valueOf(1).equals(pet.getDeleted());
            return new GroomerQueueItemVO(
                    appt.getId(),
                    appt.getOrderNo(),
                    appt.getAppointmentDate(),
                    appt.getStartTime(),
                    appt.getEndTime(),
                    appt.getTotalDurationMinutes(),
                    appt.getStatus(),
                    appt.getServiceStage(),
                    appt.getCancelRequestStatus(),
                    owner != null ? owner.getNickname() : null,
                    owner != null ? maskPhone(owner.getPhone()) : null,
                    appt.getPetId(),
                    pet != null && StringUtils.hasText(pet.getName()) ? pet.getName() : "已删除宠物",
                    pet != null ? pet.getSpecies() : null,
                    pet != null ? pet.getBreed() : null,
                    pet != null ? pet.getSizeLevel() : null,
                    pet != null ? pet.getCoatType() : null,
                    pet != null ? pet.getAvatarUrl() : null,
                    petDeleted,
                    alertTags,
                    itemNames,
                    appt.getOwnerRemark(),
                    checkupByAppt.get(appt.getId())
            );
        }).toList();
    }

    private List<AbnormalCheckupVO> assembleAbnormalCheckups(List<GroomingCheckup> checkups) {
        if (checkups == null || checkups.isEmpty()) {
            return Collections.emptyList();
        }

        Set<Long> appointmentIds = checkups.stream()
                .map(GroomingCheckup::getAppointmentId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<Long> petIds = checkups.stream()
                .map(GroomingCheckup::getPetId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<Long> groomerIds = checkups.stream()
                .map(GroomingCheckup::getGroomerId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        Map<Long, Appointment> apptMap = appointmentIds.isEmpty() ? Collections.emptyMap()
                : appointmentMapper.selectBatchIds(appointmentIds).stream()
                .collect(Collectors.toMap(Appointment::getId, Function.identity(), (a, b) -> a));
        List<Pet> pets = petIds.isEmpty() ? Collections.emptyList()
                : petMapper.selectBatchIdsIncludeDeleted(petIds);
        if ((pets == null || pets.isEmpty()) && !petIds.isEmpty()) {
            pets = petMapper.selectBatchIds(petIds);
        }
        Map<Long, Pet> petMap = pets == null ? Collections.emptyMap()
                : pets.stream()
                .collect(Collectors.toMap(Pet::getId, Function.identity(), (a, b) -> a));
        Map<Long, GroomerProfile> groomerMap = groomerIds.isEmpty() ? Collections.emptyMap()
                : groomerProfileMapper.selectBatchIds(groomerIds).stream()
                .collect(Collectors.toMap(GroomerProfile::getId, Function.identity(), (a, b) -> a));

        Set<Long> userIds = new HashSet<>();
        apptMap.values().stream().map(Appointment::getOwnerId).filter(Objects::nonNull).forEach(userIds::add);
        petMap.values().stream().map(Pet::getOwnerId).filter(Objects::nonNull).forEach(userIds::add);
        groomerMap.values().stream().map(GroomerProfile::getUserId).filter(Objects::nonNull).forEach(userIds::add);

        Map<Long, SysUser> userMap = userIds.isEmpty() ? Collections.emptyMap()
                : sysUserMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(SysUser::getId, Function.identity(), (a, b) -> a));

        return checkups.stream().map(checkup -> {
            Appointment appt = apptMap.get(checkup.getAppointmentId());
            Pet pet = petMap.get(checkup.getPetId());
            Long ownerId = appt != null ? appt.getOwnerId() : (pet != null ? pet.getOwnerId() : null);
            SysUser owner = ownerId != null ? userMap.get(ownerId) : null;
            GroomerProfile groomer = groomerMap.get(checkup.getGroomerId());
            SysUser groomerUser = groomer != null ? userMap.get(groomer.getUserId()) : null;

            return new AbnormalCheckupVO(
                    checkup.getId(),
                    checkup.getAppointmentId(),
                    appt != null ? appt.getOrderNo() : null,
                    appt != null ? appt.getAppointmentDate() : null,
                    checkup.getPetId(),
                    pet != null ? pet.getName() : null,
                    pet != null ? pet.getSpecies() : null,
                    pet != null ? pet.getBreed() : null,
                    owner != null ? owner.getNickname() : null,
                    owner != null ? owner.getPhone() : null,
                    checkup.getGroomerId(),
                    groomerUser != null ? groomerUser.getNickname() : null,
                    checkup.getAlertConfirmed(),
                    checkup.getAlertConfirmedAt(),
                    checkup.getSkinStatus(),
                    checkup.getEarStatus(),
                    checkup.getCoatStatus(),
                    checkup.getMoodStatus(),
                    checkup.getWeightKg(),
                    checkup.getHasAbnormality(),
                    checkup.getSuitableForGrooming(),
                    checkup.getFindings(),
                    checkup.getPhotoUrls() != null ? checkup.getPhotoUrls() : Collections.emptyList(),
                    checkup.getCareAdvice(),
                    checkup.getFollowUpStatus(),
                    checkup.getFollowUpNote(),
                    checkup.getFollowedBy(),
                    checkup.getFollowedAt(),
                    checkup.getCreatedAt()
            );
        }).toList();
    }

    private List<PetAlertTag> resolveAlertTags(Appointment appointment, List<PetAlertTag> liveTags) {
        Comparator<PetAlertTag> severityOrder = Comparator
                .comparingInt((PetAlertTag tag) -> severityRank(tag.getSeverity()))
                .thenComparing(PetAlertTag::getId, Comparator.nullsLast(Comparator.naturalOrder()));

        if (liveTags != null && !liveTags.isEmpty()) {
            return liveTags.stream().sorted(severityOrder).toList();
        }
        List<AlertTagSnapshot> snapshots = appointment.getAlertTagsSnapshot();
        if (snapshots == null || snapshots.isEmpty()) {
            return Collections.emptyList();
        }
        return snapshots.stream()
                .map(snapshot -> {
                    PetAlertTag tag = new PetAlertTag();
                    tag.setPetId(appointment.getPetId());
                    tag.setTagName(snapshot.getTagName());
                    tag.setSeverity(snapshot.getSeverity());
                    tag.setDescription(snapshot.getDescription());
                    return tag;
                })
                .sorted(severityOrder)
                .toList();
    }

    private void saveStageLog(Long appointmentId, String fromStatus, String toStatus,
                              String fromStage, String toStage,
                              Long operatorId, String operatorRole, String note) {
        AppointmentStageLog log = new AppointmentStageLog();
        log.setAppointmentId(appointmentId);
        log.setFromStatus(fromStatus);
        log.setToStatus(toStatus);
        log.setFromStage(fromStage);
        log.setToStage(toStage);
        log.setOperatorId(operatorId);
        log.setOperatorRole(operatorRole);
        log.setNote(truncate(note, 255));
        appointmentStageLogMapper.insert(log);
    }

    private String resolvePetName(Long petId) {
        if (petId == null) {
            return "爱宠";
        }
        Pet pet = petMapper.selectById(petId);
        return pet != null && StringUtils.hasText(pet.getName()) ? pet.getName() : "爱宠";
    }

    private ServiceStage parseServiceStage(String stage) {
        if (!StringUtils.hasText(stage)) {
            return ServiceStage.NONE;
        }
        try {
            return ServiceStage.valueOf(stage);
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION);
        }
    }

    private String buildCheckupSummary(CheckupSkinStatus skinStatus, CheckupEarStatus earStatus,
                                       CheckupCoatStatus coatStatus, CheckupMoodStatus moodStatus,
                                       boolean suitableForGrooming, String findings) {
        StringBuilder sb = new StringBuilder();
        sb.append("皮肤：").append(skinLabel(skinStatus))
                .append("；耳道：").append(earLabel(earStatus))
                .append("；毛发：").append(coatLabel(coatStatus))
                .append("；情绪：").append(moodLabel(moodStatus))
                .append("。");
        if (!suitableForGrooming) {
            sb.append("洗护评估：暂不适宜洗护。");
        }
        if (findings != null) {
            sb.append("备注：").append(findings);
        }
        return sb.toString();
    }

    private String appendCareAdvice(String existingDetails, String careAdvice) {
        if (!StringUtils.hasText(existingDetails)) {
            return "护理建议：" + careAdvice;
        }
        String trimmed = existingDetails.trim();
        boolean endsWithPunctuation = trimmed.endsWith("。")
                || trimmed.endsWith(".")
                || trimmed.endsWith("！")
                || trimmed.endsWith("!");
        return trimmed + (endsWithPunctuation ? "" : "。") + "护理建议：" + careAdvice;
    }

    private String skinLabel(CheckupSkinStatus status) {
        return switch (status) {
            case NORMAL -> "正常";
            case REDNESS -> "泛红";
            case DANDRUFF -> "皮屑";
            case PARASITE -> "疑似寄生虫";
            case WOUND -> "破损外伤";
        };
    }

    private String earLabel(CheckupEarStatus status) {
        return switch (status) {
            case NORMAL -> "正常";
            case DIRTY -> "污垢偏多";
            case INFLAMED -> "红肿发炎";
        };
    }

    private String coatLabel(CheckupCoatStatus status) {
        return switch (status) {
            case NORMAL -> "正常";
            case SLIGHT_MAT -> "轻微打结";
            case SEVERE_MAT -> "重度打结";
        };
    }

    private String moodLabel(CheckupMoodStatus status) {
        return switch (status) {
            case CALM -> "平稳";
            case NERVOUS -> "紧张";
            case STRESSED -> "明显应激";
        };
    }

    private int severityRank(String severity) {
        if (!StringUtils.hasText(severity)) {
            return 99;
        }
        try {
            return AlertSeverity.valueOf(severity.trim().toUpperCase()).getPriority();
        } catch (IllegalArgumentException ex) {
            return 99;
        }
    }

    private String maskPhone(String phone) {
        if (!StringUtils.hasText(phone)) {
            return null;
        }
        String trimmed = phone.trim();
        if (trimmed.length() >= 7) {
            return trimmed.substring(0, 3) + "****" + trimmed.substring(trimmed.length() - 4);
        }
        if (trimmed.length() >= 4) {
            return trimmed.substring(0, 1) + "****" + trimmed.substring(trimmed.length() - 2);
        }
        return "****";
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private String truncate(String value, int maxLen) {
        if (value == null || value.length() <= maxLen) {
            return value;
        }
        return value.substring(0, maxLen);
    }
}
