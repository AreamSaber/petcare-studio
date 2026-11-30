package com.petcare.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.petcare.common.api.ErrorCode;
import com.petcare.common.api.PageResult;
import com.petcare.common.enums.AlertSeverity;
import com.petcare.common.enums.AppointmentStatus;
import com.petcare.common.enums.CancelRequestStatus;
import com.petcare.common.enums.NotificationCategory;
import com.petcare.common.enums.PayStatus;
import com.petcare.common.enums.ScheduleStatus;
import com.petcare.common.enums.ServiceItemType;
import com.petcare.common.enums.ServiceStage;
import com.petcare.common.enums.UserRole;
import com.petcare.common.exception.BusinessException;
import com.petcare.common.typehandler.AlertTagSnapshot;
import com.petcare.common.util.OrderNoGenerator;
import com.petcare.common.util.SecurityUtils;
import com.petcare.dto.appointment.AppointmentDtos.AppointmentCheckupVO;
import com.petcare.dto.appointment.AppointmentDtos.AppointmentDetailVO;
import com.petcare.dto.appointment.AppointmentDtos.AppointmentGroomerInfoVO;
import com.petcare.dto.appointment.AppointmentDtos.AppointmentItemVO;
import com.petcare.dto.appointment.AppointmentDtos.AppointmentListVO;
import com.petcare.dto.appointment.AppointmentDtos.AppointmentPetInfoVO;
import com.petcare.dto.appointment.AppointmentDtos.AppointmentReviewVO;
import com.petcare.dto.appointment.AppointmentDtos.AppointmentStageLogVO;
import com.petcare.dto.appointment.AppointmentDtos.AvailableSlotsVO;
import com.petcare.dto.appointment.AppointmentDtos.CancelAuditRequest;
import com.petcare.dto.appointment.AppointmentDtos.CancelRequest;
import com.petcare.dto.appointment.AppointmentDtos.CreateAppointmentRequest;
import com.petcare.dto.appointment.AppointmentDtos.ForceCancelRequest;
import com.petcare.dto.appointment.AppointmentDtos.GroomerSlotsVO;
import com.petcare.dto.appointment.AppointmentDtos.QuoteItemVO;
import com.petcare.dto.appointment.AppointmentDtos.QuoteRequest;
import com.petcare.dto.appointment.AppointmentDtos.QuoteVO;
import com.petcare.dto.appointment.AppointmentDtos.ReassignRequest;
import com.petcare.dto.appointment.AppointmentDtos.RescheduleRequest;
import com.petcare.dto.appointment.AppointmentDtos.TimeSlotVO;
import com.petcare.entity.Appointment;
import com.petcare.entity.AppointmentItem;
import com.petcare.entity.AppointmentReview;
import com.petcare.entity.AppointmentStageLog;
import com.petcare.entity.GroomerProfile;
import com.petcare.entity.GroomerSchedule;
import com.petcare.entity.GroomingCheckup;
import com.petcare.entity.Pet;
import com.petcare.entity.PetAlertTag;
import com.petcare.entity.ServiceCategory;
import com.petcare.entity.ServiceItem;
import com.petcare.entity.ServicePricing;
import com.petcare.entity.SysUser;
import com.petcare.mapper.AppointmentItemMapper;
import com.petcare.mapper.AppointmentMapper;
import com.petcare.mapper.AppointmentReviewMapper;
import com.petcare.mapper.AppointmentStageLogMapper;
import com.petcare.mapper.GroomerProfileMapper;
import com.petcare.mapper.GroomerScheduleMapper;
import com.petcare.mapper.GroomingCheckupMapper;
import com.petcare.mapper.PetAlertTagMapper;
import com.petcare.mapper.PetMapper;
import com.petcare.mapper.ServiceCategoryMapper;
import com.petcare.mapper.ServiceItemMapper;
import com.petcare.mapper.ServicePricingMapper;
import com.petcare.mapper.SysUserMapper;
import com.petcare.security.LoginUser;
import com.petcare.service.AppointmentService;
import com.petcare.service.NotificationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class AppointmentServiceImpl implements AppointmentService {

    private static final int MAX_BOOKING_ADVANCE_DAYS = 14;
    private static final int MIN_TODAY_LEAD_MINUTES = 30;
    private static final int SLOT_STEP_MINUTES = 30;
    private static final int PAY_EXPIRE_MINUTES = 15;
    private static final int SELF_MODIFY_MIN_HOURS = 2;
    private static final int MAX_RESCHEDULE_COUNT = 2;
    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    private final AppointmentMapper appointmentMapper;
    private final AppointmentItemMapper appointmentItemMapper;
    private final AppointmentStageLogMapper appointmentStageLogMapper;
    private final AppointmentReviewMapper appointmentReviewMapper;
    private final GroomingCheckupMapper groomingCheckupMapper;
    private final GroomerScheduleMapper groomerScheduleMapper;
    private final GroomerProfileMapper groomerProfileMapper;
    private final PetMapper petMapper;
    private final PetAlertTagMapper petAlertTagMapper;
    private final ServiceItemMapper serviceItemMapper;
    private final ServicePricingMapper servicePricingMapper;
    private final ServiceCategoryMapper serviceCategoryMapper;
    private final SysUserMapper sysUserMapper;
    private final NotificationService notificationService;

    @Autowired
    public AppointmentServiceImpl(AppointmentMapper appointmentMapper,
                                  AppointmentItemMapper appointmentItemMapper,
                                  AppointmentStageLogMapper appointmentStageLogMapper,
                                  AppointmentReviewMapper appointmentReviewMapper,
                                  GroomingCheckupMapper groomingCheckupMapper,
                                  GroomerScheduleMapper groomerScheduleMapper,
                                  GroomerProfileMapper groomerProfileMapper,
                                  PetMapper petMapper,
                                  PetAlertTagMapper petAlertTagMapper,
                                  ServiceItemMapper serviceItemMapper,
                                  ServicePricingMapper servicePricingMapper,
                                  ServiceCategoryMapper serviceCategoryMapper,
                                  SysUserMapper sysUserMapper,
                                  NotificationService notificationService) {
        this.appointmentMapper = appointmentMapper;
        this.appointmentItemMapper = appointmentItemMapper;
        this.appointmentStageLogMapper = appointmentStageLogMapper;
        this.appointmentReviewMapper = appointmentReviewMapper;
        this.groomingCheckupMapper = groomingCheckupMapper;
        this.groomerScheduleMapper = groomerScheduleMapper;
        this.groomerProfileMapper = groomerProfileMapper;
        this.petMapper = petMapper;
        this.petAlertTagMapper = petAlertTagMapper;
        this.serviceItemMapper = serviceItemMapper;
        this.servicePricingMapper = servicePricingMapper;
        this.serviceCategoryMapper = serviceCategoryMapper;
        this.sysUserMapper = sysUserMapper;
        this.notificationService = notificationService;
    }

    public AppointmentServiceImpl(AppointmentMapper appointmentMapper,
                                  AppointmentItemMapper appointmentItemMapper,
                                  AppointmentStageLogMapper appointmentStageLogMapper,
                                  AppointmentReviewMapper appointmentReviewMapper,
                                  GroomingCheckupMapper groomingCheckupMapper,
                                  GroomerScheduleMapper groomerScheduleMapper,
                                  GroomerProfileMapper groomerProfileMapper,
                                  PetMapper petMapper,
                                  PetAlertTagMapper petAlertTagMapper,
                                  ServiceItemMapper serviceItemMapper,
                                  ServicePricingMapper servicePricingMapper,
                                  SysUserMapper sysUserMapper,
                                  NotificationService notificationService) {
        this(appointmentMapper, appointmentItemMapper, appointmentStageLogMapper, appointmentReviewMapper,
                groomingCheckupMapper, groomerScheduleMapper, groomerProfileMapper, petMapper,
                petAlertTagMapper, serviceItemMapper, servicePricingMapper, null, sysUserMapper, notificationService);
    }

    @Override
    public QuoteVO quote(QuoteRequest request) {
        Pet pet = requirePet(request.petId());
        SecurityUtils.assertOwnerOrAdmin(pet.getOwnerId());

        ServiceItem pkg = serviceItemMapper.selectById(request.packageServiceId());
        if (pkg == null
                || !Integer.valueOf(1).equals(pkg.getStatus())
                || !ServiceItemType.PACKAGE.name().equals(pkg.getItemType())
                || !isSpeciesApplicable(pkg.getApplicableSpecies(), pet.getSpecies())) {
            throw new BusinessException(ErrorCode.SERVICE_UNAVAILABLE, "所选主套餐已下架或不支持该宠物物种");
        }

        List<ServiceItem> orderedServices = new ArrayList<>();
        orderedServices.add(pkg);

        if (request.addonServiceIds() != null && !request.addonServiceIds().isEmpty()) {
            Set<Long> uniqueAddonIds = new LinkedHashSet<>();
            for (Long addonId : request.addonServiceIds()) {
                if (addonId == null) {
                    throw new BusinessException(ErrorCode.VALIDATION_ERROR, "加项服务 ID 不能为空");
                }
                uniqueAddonIds.add(addonId);
            }
            Map<Long, ServiceItem> addonMap = serviceItemMapper.selectBatchIds(uniqueAddonIds).stream()
                    .collect(Collectors.toMap(ServiceItem::getId, Function.identity()));
            for (Long addonId : uniqueAddonIds) {
                ServiceItem addon = addonMap.get(addonId);
                if (addon == null
                        || !Integer.valueOf(1).equals(addon.getStatus())
                        || !ServiceItemType.ADDON.name().equals(addon.getItemType())
                        || !isSpeciesApplicable(addon.getApplicableSpecies(), pet.getSpecies())) {
                    throw new BusinessException(ErrorCode.SERVICE_UNAVAILABLE, "所选加项服务已下架或不支持该宠物物种");
                }
                orderedServices.add(addon);
            }
        }

        // 校验服务所属分类是否存在且处于启用状态（status == 1）
        if (serviceCategoryMapper != null) {
            Set<Long> categoryIds = new LinkedHashSet<>();
            for (ServiceItem service : orderedServices) {
                if (service.getCategoryId() == null) {
                    throw new BusinessException(
                            ErrorCode.SERVICE_UNAVAILABLE,
                            "服务「" + service.getName() + "」所属分类不存在或已停用"
                    );
                }
                categoryIds.add(service.getCategoryId());
            }
            Map<Long, ServiceCategory> categoryMap = serviceCategoryMapper.selectBatchIds(categoryIds).stream()
                    .collect(Collectors.toMap(ServiceCategory::getId, Function.identity(), (a, b) -> a));
            for (ServiceItem service : orderedServices) {
                ServiceCategory category = categoryMap.get(service.getCategoryId());
                if (category == null || !Integer.valueOf(1).equals(category.getStatus())) {
                    throw new BusinessException(
                            ErrorCode.SERVICE_UNAVAILABLE,
                            "服务「" + service.getName() + "」所属分类已停用或不可用"
                    );
                }
            }
        }

        Set<Long> allServiceIds = orderedServices.stream()
                .map(ServiceItem::getId)
                .collect(Collectors.toSet());
        Map<Long, ServicePricing> pricingMap = servicePricingMapper.selectList(
                        new LambdaQueryWrapper<ServicePricing>()
                                .in(ServicePricing::getServiceId, allServiceIds)
                                .eq(ServicePricing::getSpecies, pet.getSpecies())
                                .eq(ServicePricing::getSizeLevel, pet.getSizeLevel())
                                .eq(ServicePricing::getCoatType, pet.getCoatType())
                                .eq(ServicePricing::getEnabled, 1))
                .stream()
                .collect(Collectors.toMap(ServicePricing::getServiceId, Function.identity(), (a, b) -> a));

        List<QuoteItemVO> quoteItems = new ArrayList<>(orderedServices.size());
        BigDecimal totalAmount = BigDecimal.ZERO;
        int totalDuration = 0;

        for (ServiceItem service : orderedServices) {
            ServicePricing pricing = pricingMap.get(service.getId());
            if (pricing == null
                    || pricing.getPrice() == null
                    || pricing.getDurationMinutes() == null
                    || pricing.getDurationMinutes() <= 0) {
                throw new BusinessException(
                        ErrorCode.SERVICE_UNAVAILABLE,
                        "服务「" + service.getName() + "」暂不支持该宠物体型与毛长规格"
                );
            }
            BigDecimal price = pricing.getPrice().setScale(2, RoundingMode.HALF_UP);
            quoteItems.add(new QuoteItemVO(
                    service.getId(),
                    service.getName(),
                    service.getItemType(),
                    price,
                    pricing.getDurationMinutes()
            ));
            totalAmount = totalAmount.add(price);
            totalDuration += pricing.getDurationMinutes();
        }

        int requiredSlots = calculateRequiredSlots(totalDuration);
        int occupiedMinutes = requiredSlots * SLOT_STEP_MINUTES;

        return new QuoteVO(
                pet.getId(),
                pet.getName(),
                pet.getSpecies(),
                pet.getSizeLevel(),
                pet.getCoatType(),
                quoteItems,
                totalAmount.setScale(2, RoundingMode.HALF_UP),
                totalDuration,
                requiredSlots,
                occupiedMinutes
        );
    }

    @Override
    public AvailableSlotsVO getAvailableSlots(LocalDate date, Long petId, Integer durationMinutes, Long excludeAppointmentId) {
        LocalDate today = LocalDate.now();
        LocalDateTime now = LocalDateTime.now();
        if (date == null || date.isBefore(today) || date.isAfter(today.plusDays(MAX_BOOKING_ADVANCE_DAYS))) {
            throw new BusinessException(ErrorCode.INVALID_APPOINTMENT_DATE);
        }
        if (durationMinutes == null || durationMinutes <= 0) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "预计服务时长必须大于 0 分钟");
        }

        Pet pet = requirePet(petId);
        SecurityUtils.assertOwnerOrAdmin(pet.getOwnerId());

        Long effectiveExcludeId = null;
        if (excludeAppointmentId != null) {
            Appointment excludedAppt = appointmentMapper.selectById(excludeAppointmentId);
            if (excludedAppt != null
                    && (SecurityUtils.isAdmin()
                    || Objects.equals(excludedAppt.getOwnerId(), SecurityUtils.getCurrentUserId()))) {
                effectiveExcludeId = excludedAppt.getId();
            }
        }

        int requiredSlots = calculateRequiredSlots(durationMinutes);
        int occupiedMinutes = requiredSlots * SLOT_STEP_MINUTES;

        List<GroomerSchedule> schedules = groomerScheduleMapper.selectList(
                new LambdaQueryWrapper<GroomerSchedule>()
                        .eq(GroomerSchedule::getWorkDate, date)
                        .eq(GroomerSchedule::getStatus, ScheduleStatus.WORKING.name())
                        .orderByAsc(GroomerSchedule::getGroomerId));
        if (schedules.isEmpty()) {
            return new AvailableSlotsVO(date, requiredSlots, Collections.emptyList());
        }

        Set<Long> groomerIds = schedules.stream()
                .map(GroomerSchedule::getGroomerId)
                .collect(Collectors.toSet());
        Map<Long, GroomerProfile> groomerMap = groomerProfileMapper.selectBatchIds(groomerIds).stream()
                .filter(g -> Integer.valueOf(1).equals(g.getWorkStatus()))
                .filter(g -> isSpeciesApplicable(g.getSpecialtySpecies(), pet.getSpecies()))
                .collect(Collectors.toMap(GroomerProfile::getId, Function.identity()));
        if (groomerMap.isEmpty()) {
            return new AvailableSlotsVO(date, requiredSlots, Collections.emptyList());
        }

        Set<Long> userIds = groomerMap.values().stream()
                .map(GroomerProfile::getUserId)
                .collect(Collectors.toSet());
        Map<Long, SysUser> activeUserMap = sysUserMapper.selectBatchIds(userIds).stream()
                .filter(u -> Integer.valueOf(1).equals(u.getStatus()))
                .collect(Collectors.toMap(SysUser::getId, Function.identity()));

        final Long excludeId = effectiveExcludeId;
        List<Appointment> rawPetActiveOrders = appointmentMapper.selectActiveByPetAndDate(petId, date);
        List<Appointment> petActiveOrders = rawPetActiveOrders == null
                ? Collections.emptyList()
                : rawPetActiveOrders.stream()
                .filter(a -> excludeId == null || !excludeId.equals(a.getId()))
                .toList();

        boolean isToday = date.equals(today);
        LocalDateTime earliestTodayStart = now.plusMinutes(MIN_TODAY_LEAD_MINUTES);
        List<GroomerSlotsVO> groomerSlotsList = new ArrayList<>();

        for (GroomerSchedule schedule : schedules) {
            GroomerProfile groomer = groomerMap.get(schedule.getGroomerId());
            if (groomer == null) {
                continue;
            }
            SysUser groomerUser = activeUserMap.get(groomer.getUserId());
            if (groomerUser == null) {
                continue;
            }

            List<Appointment> rawActiveOrders = appointmentMapper.selectActiveByGroomerAndDate(groomer.getId(), date);
            List<Appointment> activeOrders = rawActiveOrders == null
                    ? Collections.emptyList()
                    : rawActiveOrders.stream()
                    .filter(a -> excludeId == null || !excludeId.equals(a.getId()))
                    .toList();
            int remainingOrders = Math.max(0, schedule.getMaxOrders() - activeOrders.size());
            boolean reachedMaxOrders = activeOrders.size() >= schedule.getMaxOrders();

            int schedStartMin = toMinutes(schedule.getStartTime());
            int schedEndMin = toMinutes(schedule.getEndTime());
            LocalTime breakStart = schedule.getBreakStartTime();
            LocalTime breakEnd = schedule.getBreakEndTime();
            boolean hasBreak = breakStart != null && breakEnd != null;

            List<TimeSlotVO> slots = new ArrayList<>();
            for (int startMin = schedStartMin; startMin + occupiedMinutes <= schedEndMin; startMin += SLOT_STEP_MINUTES) {
                int endMin = startMin + occupiedMinutes;
                LocalTime slotStart = LocalTime.of(startMin / 60, startMin % 60);
                LocalTime slotEnd = LocalTime.of(endMin / 60, endMin % 60);

                boolean available;
                String reason;
                if (isToday && LocalDateTime.of(date, slotStart).isBefore(earliestTodayStart)) {
                    available = false;
                    reason = "距开场不足30分钟";
                } else if (reachedMaxOrders) {
                    available = false;
                    reason = "当日预约已满";
                } else if (hasBreak && slotStart.isBefore(breakEnd) && slotEnd.isAfter(breakStart)) {
                    available = false;
                    reason = "跨越午休时段";
                } else if (hasOverlap(activeOrders, slotStart, slotEnd)) {
                    available = false;
                    reason = "时段已预约";
                } else if (hasOverlap(petActiveOrders, slotStart, slotEnd)) {
                    available = false;
                    reason = "PET_CONFLICT";
                } else {
                    available = true;
                    reason = null;
                }

                slots.add(new TimeSlotVO(
                        slotStart.format(HH_MM),
                        slotEnd.format(HH_MM),
                        available,
                        reason
                ));
            }

            groomerSlotsList.add(new GroomerSlotsVO(
                    groomer.getId(),
                    schedule.getId(),
                    groomerUser.getNickname(),
                    groomer.getTitle(),
                    groomerUser.getAvatarUrl(),
                    groomer.getAvgRating(),
                    remainingOrders,
                    slots
            ));
        }

        return new AvailableSlotsVO(date, requiredSlots, groomerSlotsList);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public AppointmentDetailVO createAppointment(CreateAppointmentRequest request) {
        validateBookingDateTime(request.appointmentDate(), request.startTime());

        QuoteVO quote = quote(new QuoteRequest(
                request.petId(),
                request.packageServiceId(),
                request.addonServiceIds()
        ));

        LocalTime endTime = computeEndTimeOrThrow(request.startTime(), quote.occupiedMinutes());
        validateActiveGroomerForSpecies(request.groomerId(), quote.species());

        // Strict lock order: 1) groomer_schedule anchor row -> 2) pet row
        GroomerSchedule schedule = groomerScheduleMapper.selectByGroomerAndDateForUpdate(
                request.groomerId(), request.appointmentDate());
        if (schedule == null || !ScheduleStatus.WORKING.name().equals(schedule.getStatus())) {
            throw new BusinessException(ErrorCode.APPT_SLOT_CONFLICT, "该洗护师当日未排班或非接单状态");
        }

        Pet lockedPet = petMapper.selectByIdForUpdate(request.petId());
        if (lockedPet == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "宠物档案不存在");
        }

        validateWithinScheduleAndNoBreak(schedule, request.startTime(), endTime);

        List<Appointment> activeOrders = appointmentMapper.selectActiveByGroomerAndDate(
                request.groomerId(), request.appointmentDate());
        if (activeOrders.size() >= schedule.getMaxOrders()) {
            throw new BusinessException(ErrorCode.APPT_SLOT_CONFLICT, "该洗护师当日预约已满");
        }

        if (appointmentMapper.countGroomerOverlap(
                request.groomerId(), request.appointmentDate(), request.startTime(), endTime, null) > 0) {
            throw new BusinessException(ErrorCode.APPT_SLOT_CONFLICT);
        }

        if (appointmentMapper.countPetOverlap(
                request.petId(), request.appointmentDate(), request.startTime(), endTime, null) > 0) {
            throw new BusinessException(ErrorCode.PET_TIME_CONFLICT);
        }

        List<AlertTagSnapshot> snapshots = buildAlertTagSnapshots(lockedPet.getId());
        LocalDateTime now = LocalDateTime.now();

        Appointment appointment = new Appointment();
        appointment.setOrderNo(OrderNoGenerator.nextOrderNo());
        appointment.setOwnerId(lockedPet.getOwnerId());
        appointment.setPetId(lockedPet.getId());
        appointment.setGroomerId(request.groomerId());
        appointment.setScheduleId(schedule.getId());
        appointment.setAppointmentDate(request.appointmentDate());
        appointment.setStartTime(request.startTime());
        appointment.setEndTime(endTime);
        appointment.setTotalDurationMinutes(quote.totalDurationMinutes());
        appointment.setTotalAmount(quote.totalAmount());
        appointment.setStatus(AppointmentStatus.PENDING_PAY.name());
        appointment.setServiceStage(ServiceStage.NONE.name());
        appointment.setPayStatus(PayStatus.UNPAID.name());
        appointment.setExpireAt(now.plusMinutes(PAY_EXPIRE_MINUTES));
        appointment.setAlertTagsSnapshot(snapshots);
        appointment.setOwnerRemark(trimToNull(request.ownerRemark()));
        appointment.setRescheduleCount(0);
        appointment.setCancelRequestStatus(CancelRequestStatus.NONE.name());
        appointment.setReviewed(0);
        appointmentMapper.insert(appointment);

        for (QuoteItemVO item : quote.items()) {
            AppointmentItem entity = new AppointmentItem();
            entity.setAppointmentId(appointment.getId());
            entity.setServiceId(item.serviceId());
            entity.setServiceName(item.serviceName());
            entity.setItemType(item.itemType());
            entity.setUnitPrice(item.unitPrice());
            entity.setDurationMinutes(item.durationMinutes());
            appointmentItemMapper.insert(entity);
        }

        writeStageLog(
                appointment.getId(),
                null,
                AppointmentStatus.PENDING_PAY.name(),
                null,
                ServiceStage.NONE.name(),
                SecurityUtils.getCurrentUserId(),
                SecurityUtils.getCurrentRole(),
                "创建洗护预约单"
        );

        return buildAppointmentDetail(requireAppointment(appointment.getId()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public AppointmentDetailVO mockPay(Long id) {
        Appointment initialAppt = requireAppointment(id);
        SecurityUtils.assertOwnerOrAdmin(initialAppt.getOwnerId());

        if (!AppointmentStatus.PENDING_PAY.name().equals(initialAppt.getStatus())) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "当前订单状态不允许支付");
        }

        // Strict lock order matching createAppointment / reschedule:
        // 1) groomer_schedule anchor row -> 2) pet row
        GroomerSchedule schedule = initialAppt.getScheduleId() != null
                ? groomerScheduleMapper.selectByIdForUpdate(initialAppt.getScheduleId())
                : null;
        if (schedule == null) {
            schedule = groomerScheduleMapper.selectByGroomerAndDateForUpdate(
                    initialAppt.getGroomerId(), initialAppt.getAppointmentDate());
        }
        Pet lockedPet = petMapper.selectByIdForUpdate(initialAppt.getPetId());

        // Re-read latest appointment state after acquiring row locks
        Appointment appt = requireAppointment(id);
        if (!AppointmentStatus.PENDING_PAY.name().equals(appt.getStatus())) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "订单已超时取消或状态已变更，请重新预约");
        }

        LocalDateTime now = LocalDateTime.now();
        if (appt.getExpireAt() != null && !appt.getExpireAt().isAfter(now)) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "订单已超时取消，请重新预约");
        }
        if (lockedPet == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "宠物档案不存在");
        }
        if (schedule == null || !ScheduleStatus.WORKING.name().equals(schedule.getStatus())) {
            throw new BusinessException(ErrorCode.APPT_SLOT_CONFLICT, "该洗护师当日未排班或非接单状态");
        }
        validateWithinScheduleAndNoBreak(schedule, appt.getStartTime(), appt.getEndTime());

        List<Appointment> rawActiveOrders = appointmentMapper.selectActiveByGroomerAndDate(
                appt.getGroomerId(), appt.getAppointmentDate());
        long otherActiveCount = rawActiveOrders == null ? 0L : rawActiveOrders.stream()
                .filter(a -> !id.equals(a.getId()))
                .count();
        if (schedule.getMaxOrders() != null && otherActiveCount >= schedule.getMaxOrders()) {
            throw new BusinessException(ErrorCode.APPT_SLOT_CONFLICT, "该洗护师当日预约已满");
        }

        if (appointmentMapper.countGroomerOverlap(
                appt.getGroomerId(), appt.getAppointmentDate(), appt.getStartTime(), appt.getEndTime(), id) > 0) {
            throw new BusinessException(ErrorCode.APPT_SLOT_CONFLICT);
        }

        if (appointmentMapper.countPetOverlap(
                appt.getPetId(), appt.getAppointmentDate(), appt.getStartTime(), appt.getEndTime(), id) > 0) {
            throw new BusinessException(ErrorCode.PET_TIME_CONFLICT);
        }

        String verifyCode = OrderNoGenerator.nextVerifyCode();
        int updated = appointmentMapper.update(null, new LambdaUpdateWrapper<Appointment>()
                .eq(Appointment::getId, id)
                .eq(Appointment::getStatus, AppointmentStatus.PENDING_PAY.name())
                .apply("(expire_at IS NULL OR expire_at > NOW())")
                .set(Appointment::getStatus, AppointmentStatus.CONFIRMED.name())
                .set(Appointment::getPayStatus, PayStatus.PAID.name())
                .set(Appointment::getPayTime, now)
                .set(Appointment::getVerifyCode, verifyCode));
        if (updated != 1) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "订单已超时取消或状态已变更，请重新预约");
        }

        writeStageLog(
                id,
                AppointmentStatus.PENDING_PAY.name(),
                AppointmentStatus.CONFIRMED.name(),
                appt.getServiceStage(),
                appt.getServiceStage(),
                SecurityUtils.getCurrentUserId(),
                SecurityUtils.getCurrentRole(),
                "模拟在线支付成功，已签发到店核销码"
        );

        String petName = StringUtils.hasText(lockedPet.getName()) ? lockedPet.getName() : "爱宠";
        String timeDesc = formatDateTimeSlot(appt.getAppointmentDate(), appt.getStartTime(), appt.getEndTime());

        notificationService.send(
                appt.getOwnerId(),
                NotificationCategory.APPOINTMENT,
                "预约支付成功：" + petName,
                "您的预约单（" + appt.getOrderNo() + "）已确认，预约时间 " + timeDesc + "，到店核销码：" + verifyCode + "。",
                "APPOINTMENT",
                id,
                null
        );

        GroomerProfile groomer = groomerProfileMapper.selectById(appt.getGroomerId());
        if (groomer != null) {
            notificationService.send(
                    groomer.getUserId(),
                    NotificationCategory.APPOINTMENT,
                    "新洗护预约已确认：" + petName,
                    "宠物「" + petName + "」的预约单（" + appt.getOrderNo() + "）已确认，时间 " + timeDesc + "，请提前核对健康禁忌标签。",
                    "APPOINTMENT",
                    id,
                    null
            );
        }

        return buildAppointmentDetail(requireAppointment(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public AppointmentDetailVO reschedule(Long id, RescheduleRequest request) {
        Appointment initialAppt = requireAppointment(id);
        SecurityUtils.assertOwnerOrAdmin(initialAppt.getOwnerId());

        if (!AppointmentStatus.CONFIRMED.name().equals(initialAppt.getStatus())) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "仅已确认的预约支持自助改期");
        }
        if (CancelRequestStatus.PENDING.name().equals(initialAppt.getCancelRequestStatus())) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "该订单存在待审批退单申请，暂不支持改期");
        }

        LocalDateTime now = LocalDateTime.now();
        validateSelfRescheduleAllowed(initialAppt, now);
        validateBookingDateTime(request.appointmentDate(), request.startTime());

        int occupiedMinutes = calculateRequiredSlots(initialAppt.getTotalDurationMinutes()) * SLOT_STEP_MINUTES;
        LocalTime newEndTime = computeEndTimeOrThrow(request.startTime(), occupiedMinutes);

        Pet pet = requirePet(initialAppt.getPetId());
        GroomerProfile targetGroomer = validateActiveGroomerForSpecies(request.groomerId(), pet.getSpecies());

        GroomerSchedule targetScheduleProbe = groomerScheduleMapper.selectOne(
                new LambdaQueryWrapper<GroomerSchedule>()
                        .eq(GroomerSchedule::getGroomerId, request.groomerId())
                        .eq(GroomerSchedule::getWorkDate, request.appointmentDate()));
        if (targetScheduleProbe == null || !ScheduleStatus.WORKING.name().equals(targetScheduleProbe.getStatus())) {
            throw new BusinessException(ErrorCode.APPT_SLOT_CONFLICT, "目标洗护师当日未排班或非接单状态");
        }

        // Strict lock order: 1) schedules in deterministic id ASC order -> 2) pet row
        List<Long> scheduleIds = Stream.of(initialAppt.getScheduleId(), targetScheduleProbe.getId())
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .toList();
        List<GroomerSchedule> lockedSchedules = groomerScheduleMapper.selectByIdsOrderedForUpdate(scheduleIds);
        GroomerSchedule targetSchedule = lockedSchedules.stream()
                .filter(s -> s.getId().equals(targetScheduleProbe.getId()))
                .findFirst()
                .orElse(null);
        if (targetSchedule == null || !ScheduleStatus.WORKING.name().equals(targetSchedule.getStatus())) {
            throw new BusinessException(ErrorCode.APPT_SLOT_CONFLICT, "目标洗护师当日未排班或非接单状态");
        }

        Pet lockedPet = petMapper.selectByIdForUpdate(initialAppt.getPetId());
        if (lockedPet == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "宠物档案不存在");
        }

        // Re-verify appointment state after acquiring row locks
        Appointment appt = requireAppointment(id);
        if (!AppointmentStatus.CONFIRMED.name().equals(appt.getStatus())
                || !Objects.equals(initialAppt.getScheduleId(), appt.getScheduleId())) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "订单状态已变更，请刷新后重试");
        }
        if (CancelRequestStatus.PENDING.name().equals(appt.getCancelRequestStatus())) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "该订单存在待审批退单申请，暂不支持改期");
        }
        validateSelfRescheduleAllowed(appt, LocalDateTime.now());

        validateWithinScheduleAndNoBreak(targetSchedule, request.startTime(), newEndTime);

        long otherActiveCount = appointmentMapper
                .selectActiveByGroomerAndDate(request.groomerId(), request.appointmentDate())
                .stream()
                .filter(a -> !a.getId().equals(id))
                .count();
        if (otherActiveCount >= targetSchedule.getMaxOrders()) {
            throw new BusinessException(ErrorCode.APPT_SLOT_CONFLICT, "目标洗护师当日预约已满");
        }

        if (appointmentMapper.countGroomerOverlap(
                request.groomerId(), request.appointmentDate(), request.startTime(), newEndTime, id) > 0) {
            throw new BusinessException(ErrorCode.APPT_SLOT_CONFLICT);
        }

        if (appointmentMapper.countPetOverlap(
                appt.getPetId(), request.appointmentDate(), request.startTime(), newEndTime, id) > 0) {
            throw new BusinessException(ErrorCode.PET_TIME_CONFLICT);
        }

        Long oldGroomerId = appt.getGroomerId();
        String oldSlotDesc = formatDateTimeSlot(appt.getAppointmentDate(), appt.getStartTime(), appt.getEndTime());
        String newSlotDesc = formatDateTimeSlot(request.appointmentDate(), request.startTime(), newEndTime);
        int nextRescheduleCount = (appt.getRescheduleCount() == null ? 0 : appt.getRescheduleCount()) + 1;

        appointmentMapper.update(null, new LambdaUpdateWrapper<Appointment>()
                .eq(Appointment::getId, id)
                .set(Appointment::getGroomerId, request.groomerId())
                .set(Appointment::getScheduleId, targetSchedule.getId())
                .set(Appointment::getAppointmentDate, request.appointmentDate())
                .set(Appointment::getStartTime, request.startTime())
                .set(Appointment::getEndTime, newEndTime)
                .set(Appointment::getRescheduleCount, nextRescheduleCount));

        String note = "宠物主自助改期（第 " + nextRescheduleCount + " 次）：" + oldSlotDesc + " -> " + newSlotDesc;
        writeStageLog(
                id,
                AppointmentStatus.CONFIRMED.name(),
                AppointmentStatus.CONFIRMED.name(),
                appt.getServiceStage(),
                appt.getServiceStage(),
                SecurityUtils.getCurrentUserId(),
                SecurityUtils.getCurrentRole(),
                truncate(note, 255)
        );

        String petName = lockedPet.getName();
        notificationService.send(
                appt.getOwnerId(),
                NotificationCategory.APPOINTMENT,
                "预约改期成功：" + petName,
                "您的预约单（" + appt.getOrderNo() + "）已成功改期至 " + newSlotDesc + "。",
                "APPOINTMENT",
                id,
                null
        );

        if (Objects.equals(oldGroomerId, request.groomerId())) {
            notificationService.send(
                    targetGroomer.getUserId(),
                    NotificationCategory.APPOINTMENT,
                    "预约时间变更通知：" + petName,
                    "预约单（" + appt.getOrderNo() + "）已由 " + oldSlotDesc + " 改期至 " + newSlotDesc + "。",
                    "APPOINTMENT",
                    id,
                    null
            );
        } else {
            GroomerProfile oldGroomer = groomerProfileMapper.selectById(oldGroomerId);
            if (oldGroomer != null) {
                notificationService.send(
                        oldGroomer.getUserId(),
                        NotificationCategory.APPOINTMENT,
                        "预约已改期转出：" + petName,
                        "原预约单（" + appt.getOrderNo() + "，" + oldSlotDesc + "）已改期至其他洗护师，原时段已释放。",
                        "APPOINTMENT",
                        id,
                        null
                );
            }
            notificationService.send(
                    targetGroomer.getUserId(),
                    NotificationCategory.APPOINTMENT,
                    "新改期预约通知：" + petName,
                    "宠物「" + petName + "」的预约单（" + appt.getOrderNo() + "）已改期分配给您，时间 " + newSlotDesc + "。",
                    "APPOINTMENT",
                    id,
                    null
            );
        }

        return buildAppointmentDetail(requireAppointment(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public AppointmentDetailVO cancelMyAppointment(Long id, CancelRequest request) {
        Appointment appt = requireAppointment(id);
        SecurityUtils.assertOwnerOrAdmin(appt.getOwnerId());

        String reason = request != null ? trimToNull(request.reason()) : null;
        LocalDateTime now = LocalDateTime.now();

        if (AppointmentStatus.PENDING_PAY.name().equals(appt.getStatus())) {
            String finalReason = reason != null ? reason : "宠物主主动取消";
            int updated = appointmentMapper.update(null, new LambdaUpdateWrapper<Appointment>()
                    .eq(Appointment::getId, id)
                    .eq(Appointment::getStatus, AppointmentStatus.PENDING_PAY.name())
                    .set(Appointment::getStatus, AppointmentStatus.CANCELLED.name())
                    .set(Appointment::getCancelledAt, now)
                    .set(Appointment::getCancelReason, truncate(finalReason, 255))
                    .setSql("cancel_request_status = CASE WHEN cancel_request_status = 'PENDING' THEN 'NONE' ELSE cancel_request_status END"));
            if (updated == 0) {
                throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "订单状态已变更，请刷新后重试");
            }

            writeStageLog(
                    id,
                    AppointmentStatus.PENDING_PAY.name(),
                    AppointmentStatus.CANCELLED.name(),
                    appt.getServiceStage(),
                    appt.getServiceStage(),
                    SecurityUtils.getCurrentUserId(),
                    SecurityUtils.getCurrentRole(),
                    truncate("宠物主取消待支付订单：" + finalReason, 255)
            );
            return buildAppointmentDetail(requireAppointment(id));
        }

        if (AppointmentStatus.CONFIRMED.name().equals(appt.getStatus())) {
            LocalDateTime startDateTime = LocalDateTime.of(appt.getAppointmentDate(), appt.getStartTime());
            if (!startDateTime.isAfter(now.plusHours(SELF_MODIFY_MIN_HOURS))) {
                throw new BusinessException(
                        ErrorCode.APPT_SELF_MODIFY_FORBIDDEN,
                        "距预约开始不足 2 小时，无法自助取消，请提交人工退单申请"
                );
            }

            String finalReason = reason != null ? reason : "宠物主自助取消";
            String newPayStatus = PayStatus.PAID.name().equals(appt.getPayStatus())
                    ? PayStatus.REFUNDED.name()
                    : appt.getPayStatus();

            int updated = appointmentMapper.update(null, new LambdaUpdateWrapper<Appointment>()
                    .eq(Appointment::getId, id)
                    .eq(Appointment::getStatus, AppointmentStatus.CONFIRMED.name())
                    .set(Appointment::getStatus, AppointmentStatus.CANCELLED.name())
                    .set(Appointment::getPayStatus, newPayStatus)
                    .set(Appointment::getCancelledAt, now)
                    .set(Appointment::getCancelReason, truncate(finalReason, 255))
                    .setSql("cancel_request_status = CASE WHEN cancel_request_status = 'PENDING' THEN 'NONE' ELSE cancel_request_status END"));
            if (updated == 0) {
                throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "订单状态已变更，请刷新后重试");
            }

            String logNote = PayStatus.REFUNDED.name().equals(newPayStatus)
                    ? "宠物主自助取消订单并自动模拟退款：" + finalReason
                    : "宠物主自助取消订单：" + finalReason;
            writeStageLog(
                    id,
                    AppointmentStatus.CONFIRMED.name(),
                    AppointmentStatus.CANCELLED.name(),
                    appt.getServiceStage(),
                    appt.getServiceStage(),
                    SecurityUtils.getCurrentUserId(),
                    SecurityUtils.getCurrentRole(),
                    truncate(logNote, 255)
            );

            Pet pet = petMapper.selectById(appt.getPetId());
            String petName = pet != null ? pet.getName() : "爱宠";
            String timeDesc = formatDateTimeSlot(appt.getAppointmentDate(), appt.getStartTime(), appt.getEndTime());

            notificationService.send(
                    appt.getOwnerId(),
                    NotificationCategory.APPOINTMENT,
                    "预约已取消：" + petName,
                    "您的预约单（" + appt.getOrderNo() + "，" + timeDesc + "）已自助取消，费用已自动原路退回。",
                    "APPOINTMENT",
                    id,
                    null
            );

            GroomerProfile groomer = groomerProfileMapper.selectById(appt.getGroomerId());
            if (groomer != null) {
                notificationService.send(
                        groomer.getUserId(),
                        NotificationCategory.APPOINTMENT,
                        "预约取消通知：" + petName,
                        "预约单（" + appt.getOrderNo() + "，" + timeDesc + "）已被宠物主取消，该时段已释放。",
                        "APPOINTMENT",
                        id,
                        null
                );
            }

            return buildAppointmentDetail(requireAppointment(id));
        }

        throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "当前订单状态不允许自助取消");
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public AppointmentDetailVO submitCancelRequest(Long id, CancelRequest request) {
        Appointment appt = requireAppointment(id);
        SecurityUtils.assertOwnerOrAdmin(appt.getOwnerId());

        if (!AppointmentStatus.CONFIRMED.name().equals(appt.getStatus())
                || CancelRequestStatus.PENDING.name().equals(appt.getCancelRequestStatus())) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "当前订单状态不允许提交人工退单申请");
        }

        String reason = request != null ? trimToNull(request.reason()) : null;
        String finalReason = reason != null ? reason : "临期申请人工退单";

        int updated = appointmentMapper.update(null, new LambdaUpdateWrapper<Appointment>()
                .eq(Appointment::getId, id)
                .eq(Appointment::getStatus, AppointmentStatus.CONFIRMED.name())
                .ne(Appointment::getCancelRequestStatus, CancelRequestStatus.PENDING.name())
                .set(Appointment::getCancelRequestStatus, CancelRequestStatus.PENDING.name())
                .set(Appointment::getCancelReason, truncate(finalReason, 255)));
        if (updated != 1) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "订单状态已变更，请刷新后重试");
        }

        writeStageLog(
                id,
                appt.getStatus(),
                appt.getStatus(),
                appt.getServiceStage(),
                appt.getServiceStage(),
                SecurityUtils.getCurrentUserId(),
                SecurityUtils.getCurrentRole(),
                truncate("提交门店人工退单申请：" + finalReason, 255)
        );

        Pet pet = petMapper.selectById(appt.getPetId());
        String petName = pet != null ? pet.getName() : "爱宠";
        notificationService.sendToAllAdmins(
                NotificationCategory.APPOINTMENT,
                "待审批人工退单申请：" + appt.getOrderNo(),
                "宠物「" + petName + "」的预约单（" + appt.getOrderNo() + "）提交了人工退单申请，原因：" + finalReason + "，请及时审批。",
                "APPOINTMENT",
                id,
                null
        );

        return buildAppointmentDetail(requireAppointment(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public AppointmentDetailVO reassignGroomer(Long id, ReassignRequest request) {
        Appointment initialAppt = requireAppointment(id);
        if (!AppointmentStatus.CONFIRMED.name().equals(initialAppt.getStatus())) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "仅已确认的预约订单支持改派洗护师");
        }
        if (CancelRequestStatus.PENDING.name().equals(initialAppt.getCancelRequestStatus())) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "该订单存在待审核退单申请，请先完成审批后再改派洗护师");
        }
        if (request.targetGroomerId().equals(initialAppt.getGroomerId())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "目标洗护师与当前洗护师相同");
        }

        Pet pet = requirePet(initialAppt.getPetId());
        GroomerProfile targetGroomer = validateActiveGroomerForSpecies(request.targetGroomerId(), pet.getSpecies());

        GroomerSchedule targetScheduleProbe = groomerScheduleMapper.selectOne(
                new LambdaQueryWrapper<GroomerSchedule>()
                        .eq(GroomerSchedule::getGroomerId, request.targetGroomerId())
                        .eq(GroomerSchedule::getWorkDate, initialAppt.getAppointmentDate()));
        if (targetScheduleProbe == null || !ScheduleStatus.WORKING.name().equals(targetScheduleProbe.getStatus())) {
            throw new BusinessException(ErrorCode.APPT_SLOT_CONFLICT, "目标洗护师当日未排班或非接单状态");
        }

        // Lock both schedules in deterministic id ASC order to prevent deadlocks
        List<Long> scheduleIds = Stream.of(initialAppt.getScheduleId(), targetScheduleProbe.getId())
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .toList();
        List<GroomerSchedule> lockedSchedules = groomerScheduleMapper.selectByIdsOrderedForUpdate(scheduleIds);
        GroomerSchedule targetSchedule = lockedSchedules.stream()
                .filter(s -> s.getId().equals(targetScheduleProbe.getId()))
                .findFirst()
                .orElse(null);
        if (targetSchedule == null || !ScheduleStatus.WORKING.name().equals(targetSchedule.getStatus())) {
            throw new BusinessException(ErrorCode.APPT_SLOT_CONFLICT, "目标洗护师当日未排班或非接单状态");
        }

        Appointment appt = requireAppointment(id);
        if (!AppointmentStatus.CONFIRMED.name().equals(appt.getStatus())
                || !Objects.equals(initialAppt.getScheduleId(), appt.getScheduleId())) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "订单状态已变更，请刷新后重试");
        }
        if (CancelRequestStatus.PENDING.name().equals(appt.getCancelRequestStatus())) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "该订单存在待审核退单申请，请先完成审批后再改派洗护师");
        }

        validateWithinScheduleAndNoBreak(targetSchedule, appt.getStartTime(), appt.getEndTime());

        long otherActiveCount = appointmentMapper
                .selectActiveByGroomerAndDate(request.targetGroomerId(), appt.getAppointmentDate())
                .stream()
                .filter(a -> !a.getId().equals(id))
                .count();
        if (otherActiveCount >= targetSchedule.getMaxOrders()) {
            throw new BusinessException(ErrorCode.APPT_SLOT_CONFLICT, "目标洗护师当日预约已满");
        }

        if (appointmentMapper.countGroomerOverlap(
                request.targetGroomerId(), appt.getAppointmentDate(), appt.getStartTime(), appt.getEndTime(), id) > 0) {
            throw new BusinessException(ErrorCode.APPT_SLOT_CONFLICT);
        }

        GroomerProfile oldGroomer = groomerProfileMapper.selectById(appt.getGroomerId());
        SysUser oldGroomerUser = oldGroomer != null ? sysUserMapper.selectById(oldGroomer.getUserId()) : null;
        SysUser targetGroomerUser = sysUserMapper.selectById(targetGroomer.getUserId());
        String oldGroomerName = oldGroomerUser != null ? oldGroomerUser.getNickname() : ("#" + appt.getGroomerId());
        String newGroomerName = targetGroomerUser != null ? targetGroomerUser.getNickname() : ("#" + targetGroomer.getId());

        int updated = appointmentMapper.update(null, new LambdaUpdateWrapper<Appointment>()
                .eq(Appointment::getId, id)
                .eq(Appointment::getStatus, AppointmentStatus.CONFIRMED.name())
                .ne(Appointment::getCancelRequestStatus, CancelRequestStatus.PENDING.name())
                .set(Appointment::getGroomerId, request.targetGroomerId())
                .set(Appointment::getScheduleId, targetSchedule.getId()));
        if (updated != 1) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "订单状态已变更或存在待审核退单申请，请刷新后重试");
        }

        String remark = trimToNull(request.note());
        String logNote = "管理员改派洗护师：" + oldGroomerName + " -> " + newGroomerName
                + (remark != null ? "（备注：" + remark + "）" : "");
        writeStageLog(
                id,
                AppointmentStatus.CONFIRMED.name(),
                AppointmentStatus.CONFIRMED.name(),
                appt.getServiceStage(),
                appt.getServiceStage(),
                SecurityUtils.getCurrentUserId(),
                SecurityUtils.getCurrentRole(),
                truncate(logNote, 255)
        );

        String petName = pet.getName();
        String timeDesc = formatDateTimeSlot(appt.getAppointmentDate(), appt.getStartTime(), appt.getEndTime());

        if (oldGroomer != null) {
            notificationService.send(
                    oldGroomer.getUserId(),
                    NotificationCategory.APPOINTMENT,
                    "订单改派转出通知：" + petName,
                    "预约单（" + appt.getOrderNo() + "，" + timeDesc + "）已由门店改派给" + newGroomerName + "。",
                    "APPOINTMENT",
                    id,
                    null
            );
        }
        notificationService.send(
                targetGroomer.getUserId(),
                NotificationCategory.APPOINTMENT,
                "收到改派预约订单：" + petName,
                "门店已将宠物「" + petName + "」的预约单（" + appt.getOrderNo() + "，" + timeDesc + "）改派给您，请提前查看禁忌标签。",
                "APPOINTMENT",
                id,
                null
        );
        notificationService.send(
                appt.getOwnerId(),
                NotificationCategory.APPOINTMENT,
                "洗护师变更通知：" + petName,
                "您的预约单（" + appt.getOrderNo() + "，" + timeDesc + "）洗护师已调整为" + newGroomerName + "，预约时间不变。",
                "APPOINTMENT",
                id,
                null
        );

        return buildAppointmentDetail(requireAppointment(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public AppointmentDetailVO auditCancelRequest(Long id, CancelAuditRequest request) {
        Appointment appt = requireAppointment(id);
        String currentStatus = appt.getStatus();
        boolean isConfirmed = AppointmentStatus.CONFIRMED.name().equals(currentStatus);
        boolean isInService = AppointmentStatus.IN_SERVICE.name().equals(currentStatus);

        if (!CancelRequestStatus.PENDING.name().equals(appt.getCancelRequestStatus())
                || (!isConfirmed && !isInService)) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "该订单当前无待审批的退单或中止申请");
        }

        if (isInService) {
            if (!ServiceStage.PRE_CHECK.name().equals(appt.getServiceStage())) {
                throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION,
                        "订单已离开健康初检阶段，不允许通过中止退单审批取消");
            }
            GroomingCheckup checkup = groomingCheckupMapper.selectOne(
                    new LambdaQueryWrapper<GroomingCheckup>()
                            .eq(GroomingCheckup::getAppointmentId, id)
                            .last("LIMIT 1")
            );
            if (checkup == null || !Integer.valueOf(0).equals(checkup.getSuitableForGrooming())) {
                throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION,
                        "仅存在判定不适宜洗护的初检记录时，才允许审批服务中订单的中止申请");
            }
        }

        String note = trimToNull(request.note());
        LocalDateTime now = LocalDateTime.now();
        Pet pet = petMapper.selectById(appt.getPetId());
        String petName = pet != null ? pet.getName() : "爱宠";

        if (Boolean.TRUE.equals(request.approved())) {
            String newPayStatus = PayStatus.PAID.name().equals(appt.getPayStatus())
                    ? PayStatus.REFUNDED.name()
                    : PayStatus.UNPAID.name();
            String mergedReason = mergeCancelReason(appt.getCancelReason(), note);

            LambdaUpdateWrapper<Appointment> approveWrapper = new LambdaUpdateWrapper<Appointment>()
                    .eq(Appointment::getId, id)
                    .eq(Appointment::getStatus, currentStatus)
                    .eq(Appointment::getCancelRequestStatus, CancelRequestStatus.PENDING.name())
                    .set(Appointment::getStatus, AppointmentStatus.CANCELLED.name())
                    .set(Appointment::getCancelRequestStatus, CancelRequestStatus.APPROVED.name())
                    .set(Appointment::getPayStatus, newPayStatus)
                    .set(Appointment::getCancelledAt, now)
                    .set(Appointment::getCancelReason, mergedReason);
            if (isInService) {
                approveWrapper.eq(Appointment::getServiceStage, ServiceStage.PRE_CHECK.name());
            }
            int updated = appointmentMapper.update(null, approveWrapper);
            if (updated != 1) {
                throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "订单状态已变更，请刷新后重试");
            }

            String logNote = "管理员审批通过退单/中止申请"
                    + (PayStatus.REFUNDED.name().equals(newPayStatus) ? "并完成模拟退款" : "")
                    + (note != null ? "：" + note : "");
            writeStageLog(
                    id,
                    currentStatus,
                    AppointmentStatus.CANCELLED.name(),
                    appt.getServiceStage(),
                    appt.getServiceStage(),
                    SecurityUtils.getCurrentUserId(),
                    SecurityUtils.getCurrentRole(),
                    truncate(logNote, 255)
            );

            notificationService.send(
                    appt.getOwnerId(),
                    NotificationCategory.APPOINTMENT,
                    truncate("退单申请已通过：" + petName, 120),
                    truncate("您的预约单（" + appt.getOrderNo() + "）退单/中止申请已审批通过"
                            + (PayStatus.REFUNDED.name().equals(newPayStatus) ? "，实付金额已自动退回。" : "。")
                            + (note != null ? "备注：" + note : ""), 500),
                    "APPOINTMENT",
                    id,
                    null
            );

            GroomerProfile groomer = groomerProfileMapper.selectById(appt.getGroomerId());
            if (groomer != null) {
                notificationService.send(
                        groomer.getUserId(),
                        NotificationCategory.APPOINTMENT,
                        truncate("订单退单/中止已审批：" + petName, 120),
                        truncate("预约单（" + appt.getOrderNo() + "）退单/中止申请已由门店审批通过，订单已取消。", 500),
                        "APPOINTMENT",
                        id,
                        null
                );
            }
        } else {
            LambdaUpdateWrapper<Appointment> rejectWrapper = new LambdaUpdateWrapper<Appointment>()
                    .eq(Appointment::getId, id)
                    .eq(Appointment::getStatus, currentStatus)
                    .eq(Appointment::getCancelRequestStatus, CancelRequestStatus.PENDING.name())
                    .set(Appointment::getCancelRequestStatus, CancelRequestStatus.REJECTED.name());
            if (isInService) {
                rejectWrapper.eq(Appointment::getServiceStage, ServiceStage.PRE_CHECK.name());
            }
            int updated = appointmentMapper.update(null, rejectWrapper);
            if (updated != 1) {
                throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "订单状态已变更，请刷新后重试");
            }

            if (isInService) {
                String logNote = "管理员已驳回初检中止申请，退回洗护师重新核验并修订初检单"
                        + (note != null ? "：" + note : "");
                writeStageLog(
                        id,
                        currentStatus,
                        currentStatus,
                        appt.getServiceStage(),
                        appt.getServiceStage(),
                        SecurityUtils.getCurrentUserId(),
                        SecurityUtils.getCurrentRole(),
                        truncate(logNote, 255)
                );

                notificationService.send(
                        appt.getOwnerId(),
                        NotificationCategory.APPOINTMENT,
                        truncate("初检中止申请已退回复核：" + petName, 120),
                        truncate("您的预约单（" + appt.getOrderNo() + "）初检中止申请已被门店驳回，已通知洗护师重新核验并修订初检单"
                                + (note != null ? "，备注：" + note : "。"), 500),
                        "APPOINTMENT",
                        id,
                        null
                );

                GroomerProfile groomer = groomerProfileMapper.selectById(appt.getGroomerId());
                if (groomer != null) {
                    notificationService.send(
                            groomer.getUserId(),
                            NotificationCategory.APPOINTMENT,
                            truncate("初检中止申请被驳回，请修订初检单：" + petName, 120),
                            truncate("预约单（" + appt.getOrderNo() + "）的初检中止申请已被管理员驳回，请重新核验宠物状态并在工作台修订提交初检单"
                                    + (note != null ? "，审批备注：" + note : "。"), 500),
                            "APPOINTMENT",
                            id,
                            null
                    );
                }
            } else {
                String logNote = "管理员驳回退单/中止申请" + (note != null ? "：" + note : "");
                writeStageLog(
                        id,
                        currentStatus,
                        currentStatus,
                        appt.getServiceStage(),
                        appt.getServiceStage(),
                        SecurityUtils.getCurrentUserId(),
                        SecurityUtils.getCurrentRole(),
                        truncate(logNote, 255)
                );

                notificationService.send(
                        appt.getOwnerId(),
                        NotificationCategory.APPOINTMENT,
                        truncate("退单申请未通过：" + petName, 120),
                        truncate("您的预约单（" + appt.getOrderNo() + "）退单申请已被门店驳回"
                                + (note != null ? "，原因：" + note : "，如有疑问请联系门店客服。"), 500),
                        "APPOINTMENT",
                        id,
                        null
                );
            }
        }

        return buildAppointmentDetail(requireAppointment(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public AppointmentDetailVO forceCancelByAdmin(Long id, ForceCancelRequest request) {
        Appointment initialAppt = requireAppointment(id);
        if (initialAppt.getScheduleId() != null) {
            groomerScheduleMapper.selectByIdsOrderedForUpdate(List.of(initialAppt.getScheduleId()));
        }

        Appointment appt = requireAppointment(id);
        String currentStatus = appt.getStatus();
        boolean cancellable = AppointmentStatus.PENDING_PAY.name().equals(currentStatus)
                || AppointmentStatus.CONFIRMED.name().equals(currentStatus)
                || AppointmentStatus.IN_SERVICE.name().equals(currentStatus);
        if (!cancellable) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION,
                    "仅待支付、已确认或服务中的预约订单支持强制取消");
        }

        String trimmedReason = request.reason().trim();
        String finalCancelReason = truncate("[管理员强制取消] " + trimmedReason, 255);
        LocalDateTime now = LocalDateTime.now();
        String newPayStatus = PayStatus.PAID.name().equals(appt.getPayStatus())
                ? PayStatus.REFUNDED.name()
                : appt.getPayStatus();
        String newCancelRequestStatus = CancelRequestStatus.PENDING.name().equals(appt.getCancelRequestStatus())
                ? CancelRequestStatus.APPROVED.name()
                : (StringUtils.hasText(appt.getCancelRequestStatus())
                ? appt.getCancelRequestStatus()
                : CancelRequestStatus.NONE.name());

        int updated = appointmentMapper.update(null, new LambdaUpdateWrapper<Appointment>()
                .eq(Appointment::getId, id)
                .eq(Appointment::getStatus, currentStatus)
                .set(Appointment::getStatus, AppointmentStatus.CANCELLED.name())
                .set(Appointment::getPayStatus, newPayStatus)
                .set(Appointment::getCancelRequestStatus, newCancelRequestStatus)
                .set(Appointment::getCancelReason, finalCancelReason)
                .set(Appointment::getCancelledAt, now));
        if (updated != 1) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "订单状态已变更，请刷新后重试");
        }

        String logNote = "管理员强制取消预约"
                + (PayStatus.REFUNDED.name().equals(newPayStatus) ? "并完成模拟退款" : "")
                + "：" + trimmedReason;
        writeStageLog(
                id,
                currentStatus,
                AppointmentStatus.CANCELLED.name(),
                appt.getServiceStage(),
                appt.getServiceStage(),
                SecurityUtils.getCurrentUserId(),
                SecurityUtils.getCurrentRole(),
                truncate(logNote, 255)
        );

        Pet pet = petMapper.selectById(appt.getPetId());
        String petName = pet != null ? pet.getName() : "爱宠";
        String timeDesc = formatDateTimeSlot(appt.getAppointmentDate(), appt.getStartTime(), appt.getEndTime());

        notificationService.send(
                appt.getOwnerId(),
                NotificationCategory.APPOINTMENT,
                truncate("预约已被门店取消：" + petName, 120),
                truncate("您的预约单（" + appt.getOrderNo() + "，" + timeDesc + "）已由门店管理员强制取消"
                        + (PayStatus.REFUNDED.name().equals(newPayStatus) ? "，实付金额已原路退回" : "")
                        + "。原因：" + trimmedReason, 500),
                "APPOINTMENT",
                id,
                null
        );

        GroomerProfile groomer = groomerProfileMapper.selectById(appt.getGroomerId());
        if (groomer != null) {
            notificationService.send(
                    groomer.getUserId(),
                    NotificationCategory.APPOINTMENT,
                    truncate("订单已被管理员强制取消：" + petName, 120),
                    truncate("预约单（" + appt.getOrderNo() + "，" + timeDesc + "）已由门店管理员强制取消，原因：" + trimmedReason, 500),
                    "APPOINTMENT",
                    id,
                    null
            );
        }

        return buildAppointmentDetail(requireAppointment(id));
    }

    @Override
    public PageResult<AppointmentListVO> listMyAppointments(String status, long page, long size) {
        Long ownerId = SecurityUtils.getCurrentUserId();
        long safePage = Math.max(page, 1);
        long safeSize = Math.min(Math.max(size, 1), 100);

        LambdaQueryWrapper<Appointment> wrapper = new LambdaQueryWrapper<Appointment>()
                .eq(Appointment::getOwnerId, ownerId)
                .orderByDesc(Appointment::getCreatedAt, Appointment::getId);
        if (StringUtils.hasText(status) && !"ALL".equalsIgnoreCase(status.trim())) {
            wrapper.eq(Appointment::getStatus, status.trim().toUpperCase());
        }

        Page<Appointment> mpPage = appointmentMapper.selectPage(new Page<>(safePage, safeSize), wrapper);
        List<AppointmentListVO> vos = assembleListVOs(mpPage.getRecords());
        return PageResult.of(vos, mpPage.getTotal(), mpPage.getCurrent(), mpPage.getSize());
    }

    @Override
    public AppointmentDetailVO getAppointmentDetail(Long id) {
        Appointment appt = requireAppointment(id);
        assertCanViewAppointment(appt);
        return buildAppointmentDetail(appt);
    }

    @Override
    public PageResult<AppointmentListVO> pageAdminAppointments(String keyword,
                                                               String status,
                                                               String cancelRequestStatus,
                                                               String payStatus,
                                                               String orderNo,
                                                               Long groomerId,
                                                               LocalDate startDate,
                                                               LocalDate endDate,
                                                               long page,
                                                               long size) {
        if (startDate != null && endDate != null && endDate.isBefore(startDate)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "结束日期不能早于开始日期");
        }
        long safePage = Math.max(page, 1);
        long safeSize = Math.min(Math.max(size, 1), 100);

        LambdaQueryWrapper<Appointment> wrapper = new LambdaQueryWrapper<Appointment>()
                .orderByDesc(Appointment::getCreatedAt, Appointment::getId);

        if (StringUtils.hasText(status) && !"ALL".equalsIgnoreCase(status.trim())) {
            wrapper.eq(Appointment::getStatus, status.trim().toUpperCase());
        }
        if (StringUtils.hasText(cancelRequestStatus) && !"ALL".equalsIgnoreCase(cancelRequestStatus.trim())) {
            wrapper.eq(Appointment::getCancelRequestStatus, cancelRequestStatus.trim().toUpperCase());
        }
        if (StringUtils.hasText(payStatus) && !"ALL".equalsIgnoreCase(payStatus.trim())) {
            wrapper.eq(Appointment::getPayStatus, payStatus.trim().toUpperCase());
        }
        if (StringUtils.hasText(orderNo)) {
            wrapper.like(Appointment::getOrderNo, orderNo.trim());
        }
        if (groomerId != null) {
            wrapper.eq(Appointment::getGroomerId, groomerId);
        }
        if (startDate != null) {
            wrapper.ge(Appointment::getAppointmentDate, startDate);
        }
        if (endDate != null) {
            wrapper.le(Appointment::getAppointmentDate, endDate);
        }
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            Set<Long> matchedPetIds = petMapper.selectList(new LambdaQueryWrapper<Pet>()
                            .like(Pet::getName, kw))
                    .stream()
                    .map(Pet::getId)
                    .collect(Collectors.toSet());
            Set<Long> matchedOwnerIds = sysUserMapper.selectList(new LambdaQueryWrapper<SysUser>()
                            .like(SysUser::getNickname, kw)
                            .or()
                            .like(SysUser::getPhone, kw))
                    .stream()
                    .map(SysUser::getId)
                    .collect(Collectors.toSet());
            wrapper.and(w -> {
                w.like(Appointment::getOrderNo, kw);
                if (!matchedPetIds.isEmpty()) {
                    w.or().in(Appointment::getPetId, matchedPetIds);
                }
                if (!matchedOwnerIds.isEmpty()) {
                    w.or().in(Appointment::getOwnerId, matchedOwnerIds);
                }
            });
        }

        Page<Appointment> mpPage = appointmentMapper.selectPage(new Page<>(safePage, safeSize), wrapper);
        List<AppointmentListVO> vos = assembleListVOs(mpPage.getRecords());
        return PageResult.of(vos, mpPage.getTotal(), mpPage.getCurrent(), mpPage.getSize());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int releaseExpiredPendingOrders() {
        List<Appointment> expiredOrders = appointmentMapper.selectExpiredPendingPay();
        if (expiredOrders.isEmpty()) {
            return 0;
        }

        LocalDateTime now = LocalDateTime.now();
        int released = 0;
        for (Appointment appt : expiredOrders) {
            int updated = appointmentMapper.update(null, new LambdaUpdateWrapper<Appointment>()
                    .eq(Appointment::getId, appt.getId())
                    .eq(Appointment::getStatus, AppointmentStatus.PENDING_PAY.name())
                    .set(Appointment::getStatus, AppointmentStatus.CANCELLED.name())
                    .set(Appointment::getCancelledAt, now)
                    .set(Appointment::getCancelReason, "超时未支付系统自动取消"));
            if (updated > 0) {
                writeStageLog(
                        appt.getId(),
                        AppointmentStatus.PENDING_PAY.name(),
                        AppointmentStatus.CANCELLED.name(),
                        appt.getServiceStage(),
                        appt.getServiceStage(),
                        null,
                        "SYSTEM",
                        "超时未支付系统自动取消"
                );
                released++;
            }
        }
        return released;
    }

    private Pet requirePet(Long petId) {
        Pet pet = petMapper.selectById(petId);
        if (pet == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "宠物档案不存在");
        }
        return pet;
    }

    private Appointment requireAppointment(Long id) {
        Appointment appt = appointmentMapper.selectById(id);
        if (appt == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "预约订单不存在");
        }
        return appt;
    }

    private void assertCanViewAppointment(Appointment appt) {
        LoginUser current = SecurityUtils.getCurrentUser();
        if (UserRole.ADMIN.name().equals(current.getRole())) {
            return;
        }
        if (UserRole.OWNER.name().equals(current.getRole())) {
            if (!current.getUserId().equals(appt.getOwnerId())) {
                throw new BusinessException(ErrorCode.FORBIDDEN);
            }
            return;
        }
        if (UserRole.GROOMER.name().equals(current.getRole())) {
            if (current.getGroomerId() == null || !current.getGroomerId().equals(appt.getGroomerId())) {
                throw new BusinessException(ErrorCode.FORBIDDEN);
            }
            return;
        }
        throw new BusinessException(ErrorCode.FORBIDDEN);
    }

    private void validateBookingDateTime(LocalDate appointmentDate, LocalTime startTime) {
        LocalDate today = LocalDate.now();
        LocalDateTime now = LocalDateTime.now();
        if (appointmentDate == null
                || appointmentDate.isBefore(today)
                || appointmentDate.isAfter(today.plusDays(MAX_BOOKING_ADVANCE_DAYS))) {
            throw new BusinessException(ErrorCode.INVALID_APPOINTMENT_DATE);
        }
        if (startTime == null
                || startTime.getMinute() % SLOT_STEP_MINUTES != 0
                || startTime.getSecond() != 0
                || startTime.getNano() != 0) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "预约开始时间须为 30 分钟整点（如 09:00、09:30）");
        }
        if (appointmentDate.equals(today)
                && LocalDateTime.of(appointmentDate, startTime).isBefore(now.plusMinutes(MIN_TODAY_LEAD_MINUTES))) {
            throw new BusinessException(ErrorCode.INVALID_APPOINTMENT_DATE);
        }
    }

    private void validateSelfRescheduleAllowed(Appointment appt, LocalDateTime now) {
        int currentCount = appt.getRescheduleCount() == null ? 0 : appt.getRescheduleCount();
        LocalDateTime originalStart = LocalDateTime.of(appt.getAppointmentDate(), appt.getStartTime());
        if (currentCount >= MAX_RESCHEDULE_COUNT || !originalStart.isAfter(now.plusHours(SELF_MODIFY_MIN_HOURS))) {
            throw new BusinessException(ErrorCode.APPT_SELF_MODIFY_FORBIDDEN);
        }
    }

    private GroomerProfile validateActiveGroomerForSpecies(Long groomerId, String petSpecies) {
        GroomerProfile groomer = groomerProfileMapper.selectById(groomerId);
        if (groomer == null || !Integer.valueOf(1).equals(groomer.getWorkStatus())) {
            throw new BusinessException(ErrorCode.SERVICE_UNAVAILABLE, "所选洗护师当前不可接单");
        }
        SysUser user = sysUserMapper.selectById(groomer.getUserId());
        if (user == null || !Integer.valueOf(1).equals(user.getStatus())) {
            throw new BusinessException(ErrorCode.SERVICE_UNAVAILABLE, "所选洗护师当前不可接单");
        }
        if (!isSpeciesApplicable(groomer.getSpecialtySpecies(), petSpecies)) {
            throw new BusinessException(ErrorCode.SERVICE_UNAVAILABLE, "所选洗护师暂不支持该宠物物种");
        }
        return groomer;
    }

    private void validateWithinScheduleAndNoBreak(GroomerSchedule schedule, LocalTime startTime, LocalTime endTime) {
        if (startTime.isBefore(schedule.getStartTime()) || endTime.isAfter(schedule.getEndTime())) {
            throw new BusinessException(ErrorCode.APPT_SLOT_CONFLICT, "所选时段超出洗护师当日工作时间");
        }
        if (schedule.getBreakStartTime() != null && schedule.getBreakEndTime() != null
                && startTime.isBefore(schedule.getBreakEndTime())
                && endTime.isAfter(schedule.getBreakStartTime())) {
            throw new BusinessException(ErrorCode.APPT_SLOT_CONFLICT, "所选时段跨越洗护师午休时间");
        }
    }

    private List<AlertTagSnapshot> buildAlertTagSnapshots(Long petId) {
        List<PetAlertTag> tags = petAlertTagMapper.selectList(new LambdaQueryWrapper<PetAlertTag>()
                .eq(PetAlertTag::getPetId, petId));
        return tags.stream()
                .sorted(Comparator.comparingInt((PetAlertTag t) -> severityRank(t.getSeverity()))
                        .thenComparing(PetAlertTag::getId))
                .map(t -> new AlertTagSnapshot(t.getTagName(), t.getSeverity(), t.getDescription()))
                .toList();
    }

    private void writeStageLog(Long appointmentId,
                               String fromStatus,
                               String toStatus,
                               String fromStage,
                               String toStage,
                               Long operatorId,
                               String operatorRole,
                               String note) {
        AppointmentStageLog log = new AppointmentStageLog();
        log.setAppointmentId(appointmentId);
        log.setFromStatus(fromStatus);
        log.setToStatus(toStatus);
        log.setFromStage(fromStage);
        log.setToStage(toStage);
        log.setOperatorId(operatorId);
        log.setOperatorRole(operatorRole);
        log.setNote(note);
        appointmentStageLogMapper.insert(log);
    }

    private List<AppointmentListVO> assembleListVOs(List<Appointment> appointments) {
        if (appointments.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> apptIds = appointments.stream().map(Appointment::getId).collect(Collectors.toSet());
        Set<Long> petIds = appointments.stream().map(Appointment::getPetId).collect(Collectors.toSet());
        Set<Long> groomerIds = appointments.stream().map(Appointment::getGroomerId).collect(Collectors.toSet());
        Set<Long> ownerIds = appointments.stream().map(Appointment::getOwnerId).collect(Collectors.toSet());

        Map<Long, Pet> petMap = findPetsByIdsIncludeDeleted(petIds);
        Map<Long, GroomerProfile> groomerMap = groomerProfileMapper.selectBatchIds(groomerIds).stream()
                .collect(Collectors.toMap(GroomerProfile::getId, Function.identity()));

        Set<Long> allUserIds = new LinkedHashSet<>(ownerIds);
        groomerMap.values().forEach(g -> allUserIds.add(g.getUserId()));
        Map<Long, SysUser> userMap = allUserIds.isEmpty() ? Collections.emptyMap()
                : sysUserMapper.selectBatchIds(allUserIds).stream()
                .collect(Collectors.toMap(SysUser::getId, Function.identity()));

        Map<Long, List<AppointmentItemVO>> itemsByAppt = appointmentItemMapper.selectList(
                        new LambdaQueryWrapper<AppointmentItem>()
                                .in(AppointmentItem::getAppointmentId, apptIds)
                                .orderByAsc(AppointmentItem::getId))
                .stream()
                .collect(Collectors.groupingBy(
                        AppointmentItem::getAppointmentId,
                        Collectors.mapping(this::toItemVO, Collectors.toList())
                ));

        return appointments.stream().map(appt -> {
            SysUser owner = userMap.get(appt.getOwnerId());
            Pet pet = petMap.get(appt.getPetId());
            GroomerProfile groomer = groomerMap.get(appt.getGroomerId());
            SysUser groomerUser = groomer != null ? userMap.get(groomer.getUserId()) : null;
            List<AppointmentItemVO> itemVOs = itemsByAppt.getOrDefault(appt.getId(), Collections.emptyList());
            String itemsSummary = itemVOs.stream()
                    .map(AppointmentItemVO::serviceName)
                    .collect(Collectors.joining(" + "));

            return new AppointmentListVO(
                    appt.getId(),
                    appt.getOrderNo(),
                    appt.getOwnerId(),
                    owner != null ? owner.getNickname() : null,
                    owner != null ? owner.getPhone() : null,
                    appt.getPetId(),
                    pet != null && StringUtils.hasText(pet.getName()) ? pet.getName() : "已删除宠物",
                    pet != null ? pet.getSpecies() : null,
                    pet != null ? pet.getBreed() : null,
                    pet != null ? pet.getAvatarUrl() : null,
                    appt.getGroomerId(),
                    groomerUser != null ? groomerUser.getNickname() : null,
                    groomer != null ? groomer.getTitle() : null,
                    appt.getScheduleId(),
                    appt.getAppointmentDate(),
                    appt.getStartTime(),
                    appt.getEndTime(),
                    appt.getTotalDurationMinutes(),
                    appt.getTotalAmount(),
                    appt.getStatus(),
                    appt.getServiceStage(),
                    appt.getPayStatus(),
                    appt.getCancelRequestStatus(),
                    appt.getCancelReason(),
                    appt.getVerifyCode(),
                    appt.getExpireAt(),
                    Integer.valueOf(1).equals(appt.getReviewed()),
                    appt.getRescheduleCount(),
                    itemsSummary,
                    itemVOs,
                    appt.getCreatedAt()
            );
        }).toList();
    }

    private AppointmentDetailVO buildAppointmentDetail(Appointment appt) {
        SysUser owner = sysUserMapper.selectById(appt.getOwnerId());
        Pet pet = findPetIncludeDeleted(appt.getPetId());
        GroomerProfile groomer = groomerProfileMapper.selectById(appt.getGroomerId());
        SysUser groomerUser = groomer != null ? sysUserMapper.selectById(groomer.getUserId()) : null;

        List<AppointmentItemVO> items = appointmentItemMapper.selectList(
                        new LambdaQueryWrapper<AppointmentItem>()
                                .eq(AppointmentItem::getAppointmentId, appt.getId())
                                .orderByAsc(AppointmentItem::getId))
                .stream()
                .map(this::toItemVO)
                .toList();

        List<AppointmentStageLogVO> stageLogs = appointmentStageLogMapper.selectList(
                        new LambdaQueryWrapper<AppointmentStageLog>()
                                .eq(AppointmentStageLog::getAppointmentId, appt.getId())
                                .orderByAsc(AppointmentStageLog::getCreatedAt, AppointmentStageLog::getId))
                .stream()
                .map(l -> new AppointmentStageLogVO(
                        l.getId(),
                        l.getFromStatus(),
                        l.getToStatus(),
                        l.getFromStage(),
                        l.getToStage(),
                        l.getOperatorId(),
                        l.getOperatorRole(),
                        l.getNote(),
                        l.getCreatedAt()
                ))
                .toList();

        GroomingCheckup checkup = groomingCheckupMapper.selectOne(
                new LambdaQueryWrapper<GroomingCheckup>()
                        .eq(GroomingCheckup::getAppointmentId, appt.getId()));
        AppointmentCheckupVO checkupVO = checkup == null ? null : new AppointmentCheckupVO(
                checkup.getId(),
                Integer.valueOf(1).equals(checkup.getAlertConfirmed()),
                checkup.getAlertConfirmedAt(),
                checkup.getSkinStatus(),
                checkup.getEarStatus(),
                checkup.getCoatStatus(),
                checkup.getMoodStatus(),
                checkup.getWeightKg(),
                Integer.valueOf(1).equals(checkup.getHasAbnormality()),
                Integer.valueOf(1).equals(checkup.getSuitableForGrooming()),
                checkup.getFindings(),
                checkup.getPhotoUrls() != null ? checkup.getPhotoUrls() : Collections.emptyList(),
                checkup.getCareAdvice(),
                checkup.getFollowUpStatus(),
                checkup.getFollowUpNote(),
                checkup.getFollowedAt(),
                checkup.getCreatedAt()
        );

        AppointmentReview review = appointmentReviewMapper.selectOne(
                new LambdaQueryWrapper<AppointmentReview>()
                        .eq(AppointmentReview::getAppointmentId, appt.getId()));
        AppointmentReviewVO reviewVO = review == null ? null : new AppointmentReviewVO(
                review.getId(),
                review.getServiceRating(),
                review.getGroomerRating(),
                review.getTags() != null ? review.getTags() : Collections.emptyList(),
                review.getContent(),
                review.getImageUrls() != null ? review.getImageUrls() : Collections.emptyList(),
                review.getMerchantReply(),
                review.getRepliedAt(),
                Integer.valueOf(1).equals(review.getVisible()),
                review.getCreatedAt()
        );

        AppointmentPetInfoVO petInfo = pet == null ? null : new AppointmentPetInfoVO(
                pet.getId(),
                pet.getName(),
                pet.getSpecies(),
                pet.getBreed(),
                pet.getGender(),
                pet.getWeightKg(),
                pet.getSizeLevel(),
                pet.getCoatType(),
                pet.getAvatarUrl(),
                pet.getRemark(),
                Integer.valueOf(1).equals(pet.getDeleted())
        );

        AppointmentGroomerInfoVO groomerInfo = groomer == null ? null : new AppointmentGroomerInfoVO(
                groomer.getId(),
                groomer.getUserId(),
                groomer.getEmployeeNo(),
                groomerUser != null ? groomerUser.getNickname() : null,
                groomer.getTitle(),
                groomerUser != null ? groomerUser.getAvatarUrl() : null,
                groomer.getSpecialtySpecies(),
                groomer.getAvgRating()
        );

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime startDateTime = LocalDateTime.of(appt.getAppointmentDate(), appt.getStartTime());
        boolean moreThanTwoHoursAway = startDateTime.isAfter(now.plusHours(SELF_MODIFY_MIN_HOURS));
        boolean pendingCancel = CancelRequestStatus.PENDING.name().equals(appt.getCancelRequestStatus());
        int rescheduleCount = appt.getRescheduleCount() == null ? 0 : appt.getRescheduleCount();

        boolean canSelfCancel = (AppointmentStatus.PENDING_PAY.name().equals(appt.getStatus())
                || (AppointmentStatus.CONFIRMED.name().equals(appt.getStatus()) && moreThanTwoHoursAway))
                && !pendingCancel;
        boolean canSelfReschedule = AppointmentStatus.CONFIRMED.name().equals(appt.getStatus())
                && moreThanTwoHoursAway
                && rescheduleCount < MAX_RESCHEDULE_COUNT
                && !pendingCancel;

        List<AlertTagSnapshot> snapshots = appt.getAlertTagsSnapshot() != null
                ? appt.getAlertTagsSnapshot()
                : Collections.emptyList();

        boolean isGroomer = SecurityUtils.isGroomer();
        String rawOwnerPhone = owner != null ? owner.getPhone() : null;
        String ownerPhone = isGroomer ? maskPhone(rawOwnerPhone) : rawOwnerPhone;
        String verifyCode = isGroomer ? null : appt.getVerifyCode();

        return new AppointmentDetailVO(
                appt.getId(),
                appt.getOrderNo(),
                appt.getOwnerId(),
                owner != null ? owner.getNickname() : null,
                ownerPhone,
                appt.getPetId(),
                appt.getGroomerId(),
                appt.getScheduleId(),
                appt.getAppointmentDate(),
                appt.getStartTime(),
                appt.getEndTime(),
                appt.getTotalDurationMinutes(),
                appt.getTotalAmount(),
                appt.getStatus(),
                appt.getServiceStage(),
                appt.getPayStatus(),
                appt.getPayTime(),
                appt.getExpireAt(),
                verifyCode,
                appt.getOwnerRemark(),
                rescheduleCount,
                appt.getCancelRequestStatus(),
                appt.getCancelReason(),
                appt.getCancelledAt(),
                appt.getCompletedAt(),
                Integer.valueOf(1).equals(appt.getReviewed()),
                appt.getCreatedAt(),
                snapshots,
                petInfo,
                groomerInfo,
                items,
                stageLogs,
                checkupVO,
                reviewVO,
                canSelfCancel,
                canSelfReschedule
        );
    }

    private Pet findPetIncludeDeleted(Long petId) {
        if (petId == null) {
            return null;
        }
        Pet pet = petMapper.selectByIdIncludeDeleted(petId);
        if (pet == null) {
            pet = petMapper.selectById(petId);
        }
        return pet;
    }

    private Map<Long, Pet> findPetsByIdsIncludeDeleted(Collection<Long> petIds) {
        if (petIds == null || petIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Pet> pets = petMapper.selectBatchIdsIncludeDeleted(petIds);
        if (pets == null || pets.isEmpty()) {
            pets = petMapper.selectBatchIds(petIds);
        }
        if (pets == null || pets.isEmpty()) {
            return Collections.emptyMap();
        }
        return pets.stream().collect(Collectors.toMap(Pet::getId, Function.identity(), (a, b) -> a));
    }

    private AppointmentItemVO toItemVO(AppointmentItem item) {
        return new AppointmentItemVO(
                item.getId(),
                item.getServiceId(),
                item.getServiceName(),
                item.getItemType(),
                item.getUnitPrice(),
                item.getDurationMinutes()
        );
    }

    private boolean isSpeciesApplicable(String targetSpecies, String petSpecies) {
        if (!StringUtils.hasText(targetSpecies) || !StringUtils.hasText(petSpecies)) {
            return false;
        }
        return "ALL".equalsIgnoreCase(targetSpecies) || targetSpecies.equalsIgnoreCase(petSpecies);
    }

    private boolean hasOverlap(List<Appointment> activeOrders, LocalTime slotStart, LocalTime slotEnd) {
        for (Appointment order : activeOrders) {
            if (slotStart.isBefore(order.getEndTime()) && slotEnd.isAfter(order.getStartTime())) {
                return true;
            }
        }
        return false;
    }

    private int calculateRequiredSlots(int durationMinutes) {
        return (int) Math.ceil(durationMinutes / (double) SLOT_STEP_MINUTES);
    }

    private int toMinutes(LocalTime time) {
        return time.getHour() * 60 + time.getMinute();
    }

    private LocalTime computeEndTimeOrThrow(LocalTime startTime, int occupiedMinutes) {
        int endMinutes = toMinutes(startTime) + occupiedMinutes;
        if (endMinutes >= 24 * 60) {
            throw new BusinessException(ErrorCode.APPT_SLOT_CONFLICT, "预约结束时间超出当日营业范围");
        }
        return LocalTime.of(endMinutes / 60, endMinutes % 60);
    }

    private int severityRank(String severity) {
        try {
            return AlertSeverity.valueOf(severity).getPriority();
        } catch (Exception ex) {
            return 99;
        }
    }

    private String formatDateTimeSlot(LocalDate date, LocalTime start, LocalTime end) {
        return date + " " + start.format(HH_MM) + "-" + end.format(HH_MM);
    }

    private String mergeCancelReason(String existingReason, String auditNote) {
        String base = trimToNull(existingReason);
        String note = trimToNull(auditNote);
        if (base == null && note == null) {
            return "门店审批同意退单";
        }
        if (base == null) {
            return truncate("审批备注：" + note, 255);
        }
        if (note == null) {
            return truncate(base, 255);
        }
        return truncate(base + "（审批备注：" + note + "）", 255);
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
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

    private String truncate(String value, int maxLen) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }
}
