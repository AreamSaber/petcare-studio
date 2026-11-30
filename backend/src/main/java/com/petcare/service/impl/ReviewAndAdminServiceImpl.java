package com.petcare.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.petcare.common.api.ErrorCode;
import com.petcare.common.api.PageResult;
import com.petcare.common.enums.AppointmentStatus;
import com.petcare.common.exception.BusinessException;
import com.petcare.common.util.SecurityUtils;
import com.petcare.dto.ops.ReviewAndAdminDtos.AbnormalCheckupBrief;
import com.petcare.dto.ops.ReviewAndAdminDtos.AdminReviewVO;
import com.petcare.dto.ops.ReviewAndAdminDtos.AdminUserVO;
import com.petcare.dto.ops.ReviewAndAdminDtos.BannerNoticeRequest;
import com.petcare.dto.ops.ReviewAndAdminDtos.CreateReviewRequest;
import com.petcare.dto.ops.ReviewAndAdminDtos.DailyTrendItem;
import com.petcare.dto.ops.ReviewAndAdminDtos.DashboardOverviewVO;
import com.petcare.dto.ops.ReviewAndAdminDtos.GroomerWorkloadItem;
import com.petcare.dto.ops.ReviewAndAdminDtos.ResetPasswordRequest;
import com.petcare.dto.ops.ReviewAndAdminDtos.ReviewReplyRequest;
import com.petcare.dto.ops.ReviewAndAdminDtos.ReviewVisibilityRequest;
import com.petcare.dto.ops.ReviewAndAdminDtos.StatusDistributionItem;
import com.petcare.dto.ops.ReviewAndAdminDtos.TopServiceItem;
import com.petcare.dto.ops.ReviewAndAdminDtos.UserStatusRequest;
import com.petcare.entity.Appointment;
import com.petcare.entity.AppointmentReview;
import com.petcare.entity.GroomerProfile;
import com.petcare.entity.Pet;
import com.petcare.entity.SysBannerNotice;
import com.petcare.entity.SysOperationLog;
import com.petcare.entity.SysUser;
import com.petcare.mapper.AppointmentMapper;
import com.petcare.mapper.AppointmentReviewMapper;
import com.petcare.mapper.DashboardMapper;
import com.petcare.mapper.GroomerProfileMapper;
import com.petcare.mapper.PetMapper;
import com.petcare.mapper.SysBannerNoticeMapper;
import com.petcare.mapper.SysOperationLogMapper;
import com.petcare.mapper.SysUserMapper;
import com.petcare.service.ReviewAndAdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ReviewAndAdminServiceImpl implements ReviewAndAdminService {

    private static final Set<String> VALID_CONTENT_TYPES = Set.of("BANNER", "NOTICE");
    private static final BigDecimal ZERO_AMOUNT = new BigDecimal("0.00");
    private static final BigDecimal DEFAULT_RATING = new BigDecimal("5.00");
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final AppointmentMapper appointmentMapper;
    private final AppointmentReviewMapper appointmentReviewMapper;
    private final GroomerProfileMapper groomerProfileMapper;
    private final PetMapper petMapper;
    private final SysUserMapper sysUserMapper;
    private final SysBannerNoticeMapper sysBannerNoticeMapper;
    private final SysOperationLogMapper sysOperationLogMapper;
    private final DashboardMapper dashboardMapper;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AdminReviewVO submitReview(Long appointmentId, CreateReviewRequest request) {
        Appointment appointment = appointmentMapper.selectById(appointmentId);
        if (appointment == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "预约订单不存在");
        }
        Long currentUserId = SecurityUtils.getCurrentUserId();
        if (!currentUserId.equals(appointment.getOwnerId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        if (!AppointmentStatus.COMPLETED.name().equals(appointment.getStatus())) {
            throw new BusinessException(ErrorCode.APPT_INVALID_TRANSITION, "仅已完成的洗护订单才允许评价");
        }
        long existingCount = appointmentReviewMapper.selectCount(new LambdaQueryWrapper<AppointmentReview>()
                .eq(AppointmentReview::getAppointmentId, appointmentId));
        if (Integer.valueOf(1).equals(appointment.getReviewed()) || existingCount > 0) {
            throw new BusinessException(ErrorCode.REVIEW_ALREADY_SUBMITTED);
        }

        AppointmentReview review = new AppointmentReview();
        review.setAppointmentId(appointmentId);
        review.setOwnerId(appointment.getOwnerId());
        review.setGroomerId(appointment.getGroomerId());
        review.setServiceRating(request.serviceRating());
        review.setGroomerRating(request.groomerRating());
        review.setTags(request.tags() != null ? request.tags() : Collections.emptyList());
        review.setContent(trimToNull(request.content()));
        review.setImageUrls(request.imageUrls() != null ? request.imageUrls() : Collections.emptyList());
        review.setVisible(1);
        appointmentReviewMapper.insert(review);

        appointmentMapper.update(null, new LambdaUpdateWrapper<Appointment>()
                .eq(Appointment::getId, appointmentId)
                .set(Appointment::getReviewed, 1));

        recalculateGroomerAvgRating(appointment.getGroomerId());

        AppointmentReview saved = appointmentReviewMapper.selectById(review.getId());
        return enrichReviews(List.of(saved != null ? saved : review)).get(0);
    }

    @Override
    public PageResult<AdminReviewVO> pageAdminReviews(Long groomerId, Integer visible, Integer minRating,
                                                      Boolean replied, String keyword, long page, long size) {
        long safePage = Math.max(page, 1);
        long safeSize = Math.min(Math.max(size, 1), 100);

        LambdaQueryWrapper<AppointmentReview> wrapper = new LambdaQueryWrapper<AppointmentReview>()
                .orderByDesc(AppointmentReview::getCreatedAt, AppointmentReview::getId);

        if (groomerId != null) {
            wrapper.eq(AppointmentReview::getGroomerId, groomerId);
        }
        if (visible != null) {
            wrapper.eq(AppointmentReview::getVisible, visible);
        }
        if (minRating != null) {
            wrapper.ge(AppointmentReview::getServiceRating, minRating);
        }
        if (Boolean.TRUE.equals(replied)) {
            wrapper.isNotNull(AppointmentReview::getMerchantReply);
        } else if (Boolean.FALSE.equals(replied)) {
            wrapper.isNull(AppointmentReview::getMerchantReply);
        }
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            List<SysUser> matchedUsers = sysUserMapper.selectList(new LambdaQueryWrapper<SysUser>()
                    .like(SysUser::getNickname, kw)
                    .or()
                    .like(SysUser::getPhone, kw));
            Set<Long> matchedUserIds = matchedUsers.stream().map(SysUser::getId).collect(Collectors.toSet());

            List<Appointment> matchedAppts = appointmentMapper.selectList(new LambdaQueryWrapper<Appointment>()
                    .like(Appointment::getOrderNo, kw));
            Set<Long> matchedApptIds = matchedAppts.stream().map(Appointment::getId).collect(Collectors.toSet());

            wrapper.and(w -> {
                w.like(AppointmentReview::getContent, kw)
                        .or()
                        .like(AppointmentReview::getMerchantReply, kw);
                if (!matchedUserIds.isEmpty()) {
                    w.or().in(AppointmentReview::getOwnerId, matchedUserIds);
                }
                if (!matchedApptIds.isEmpty()) {
                    w.or().in(AppointmentReview::getAppointmentId, matchedApptIds);
                }
            });
        }

        Page<AppointmentReview> mpPage = appointmentReviewMapper.selectPage(new Page<>(safePage, safeSize), wrapper);
        List<AdminReviewVO> vos = enrichReviews(mpPage.getRecords());
        return PageResult.of(vos, mpPage.getTotal(), mpPage.getCurrent(), mpPage.getSize());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AdminReviewVO replyReview(Long id, ReviewReplyRequest request) {
        AppointmentReview review = appointmentReviewMapper.selectById(id);
        if (review == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "评价记录不存在");
        }
        String reply = request.merchantReply().trim();
        LocalDateTime now = LocalDateTime.now();

        appointmentReviewMapper.update(null, new LambdaUpdateWrapper<AppointmentReview>()
                .eq(AppointmentReview::getId, id)
                .set(AppointmentReview::getMerchantReply, reply)
                .set(AppointmentReview::getRepliedAt, now));

        review.setMerchantReply(reply);
        review.setRepliedAt(now);
        return enrichReviews(List.of(review)).get(0);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AdminReviewVO toggleReviewVisibility(Long id, ReviewVisibilityRequest request) {
        AppointmentReview review = appointmentReviewMapper.selectById(id);
        if (review == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "评价记录不存在");
        }
        if (request.visible() == null || (request.visible() != 0 && request.visible() != 1)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "前台可见状态仅支持 0 或 1");
        }

        appointmentReviewMapper.update(null, new LambdaUpdateWrapper<AppointmentReview>()
                .eq(AppointmentReview::getId, id)
                .set(AppointmentReview::getVisible, request.visible()));

        recalculateGroomerAvgRating(review.getGroomerId());

        review.setVisible(request.visible());
        return enrichReviews(List.of(review)).get(0);
    }

    @Override
    public DashboardOverviewVO getDashboardOverview() {
        LocalDate today = LocalDate.now();

        long todayAppointmentCount = dashboardMapper.countTodayAppointments(today);
        long todayCompletedCount = dashboardMapper.countTodayCompleted(today);
        BigDecimal todayRevenue = scaleAmount(dashboardMapper.sumTodayRevenue(today));
        long pendingAbnormalCheckups = dashboardMapper.countPendingAbnormalCheckups();
        long overdueHealthPetsCount = dashboardMapper.countOverdueHealthPets(today);

        // Zero-filled 14-day trend series: [today - 13, ..., today]
        LocalDate trendStart = today.minusDays(13);
        Map<LocalDate, DashboardMapper.DailyTrendRow> trendMap = dashboardMapper
                .selectDailyTrends(trendStart, today)
                .stream()
                .filter(row -> row.getStatDate() != null)
                .collect(Collectors.toMap(DashboardMapper.DailyTrendRow::getStatDate, Function.identity(), (a, b) -> a));

        List<DailyTrendItem> dailyTrends = new ArrayList<>(14);
        for (int i = 0; i < 14; i++) {
            LocalDate date = trendStart.plusDays(i);
            DashboardMapper.DailyTrendRow row = trendMap.get(date);
            long count = row != null && row.getAppointmentCount() != null ? row.getAppointmentCount() : 0L;
            BigDecimal rev = row != null ? scaleAmount(row.getRevenue()) : ZERO_AMOUNT;
            dailyTrends.add(new DailyTrendItem(date, count, rev));
        }

        // Top 6 services over recent 30 days + upcoming 14 days
        List<TopServiceItem> topServices = dashboardMapper
                .selectTopServices(today.minusDays(29), today.plusDays(14), 6)
                .stream()
                .map(row -> new TopServiceItem(
                        row.getServiceId(),
                        row.getServiceName(),
                        row.getItemType(),
                        row.getBookingCount() != null ? row.getBookingCount() : 0L,
                        scaleAmount(row.getTotalRevenue())
                ))
                .toList();

        // Groomer workloads over rolling window [today - 6, today + 6]
        List<GroomerWorkloadItem> groomerWorkloads = dashboardMapper
                .selectGroomerWorkloads(today.minusDays(6), today.plusDays(6))
                .stream()
                .map(row -> {
                    long scheduled = row.getScheduledMinutes() != null ? row.getScheduledMinutes() : 0L;
                    long booked = row.getBookedMinutes() != null ? row.getBookedMinutes() : 0L;
                    long orders = row.getOrderCount() != null ? row.getOrderCount() : 0L;
                    BigDecimal loadRate = scheduled > 0
                            ? BigDecimal.valueOf(booked)
                                    .multiply(HUNDRED)
                                    .divide(BigDecimal.valueOf(scheduled), 2, RoundingMode.HALF_UP)
                            : ZERO_AMOUNT;
                    return new GroomerWorkloadItem(
                            row.getGroomerId(),
                            row.getGroomerNickname(),
                            row.getEmployeeNo(),
                            scheduled,
                            booked,
                            loadRate,
                            orders
                    );
                })
                .toList();

        // Appointment status distribution
        List<StatusDistributionItem> statusDistribution = dashboardMapper.selectStatusDistribution()
                .stream()
                .map(row -> new StatusDistributionItem(
                        row.getStatus(),
                        row.getCount() != null ? row.getCount() : 0L
                ))
                .toList();

        // Latest 10 pending abnormal checkups
        List<AbnormalCheckupBrief> recentAbnormalCheckups = dashboardMapper.selectRecentAbnormalCheckups(10)
                .stream()
                .map(row -> new AbnormalCheckupBrief(
                        row.getCheckupId(),
                        row.getAppointmentId(),
                        row.getOrderNo(),
                        row.getPetId(),
                        row.getPetName(),
                        row.getPetSpecies(),
                        row.getOwnerNickname(),
                        row.getOwnerPhone(),
                        row.getGroomerNickname(),
                        row.getSkinStatus(),
                        row.getEarStatus(),
                        row.getCoatStatus(),
                        row.getMoodStatus(),
                        row.getSuitableForGrooming(),
                        row.getFindings(),
                        row.getFollowUpStatus(),
                        row.getCreatedAt()
                ))
                .toList();

        return new DashboardOverviewVO(
                todayAppointmentCount,
                todayCompletedCount,
                todayRevenue,
                pendingAbnormalCheckups,
                overdueHealthPetsCount,
                dailyTrends,
                topServices,
                groomerWorkloads,
                statusDistribution,
                recentAbnormalCheckups
        );
    }

    @Override
    public List<SysBannerNotice> listBannersNotices(String contentType, Integer status) {
        LambdaQueryWrapper<SysBannerNotice> wrapper = new LambdaQueryWrapper<SysBannerNotice>()
                .orderByDesc(SysBannerNotice::getIsPinned)
                .orderByAsc(SysBannerNotice::getSortOrder)
                .orderByDesc(SysBannerNotice::getId);

        if (StringUtils.hasText(contentType) && !"ALL".equalsIgnoreCase(contentType)) {
            wrapper.eq(SysBannerNotice::getContentType, contentType.trim().toUpperCase());
        }
        if (status != null) {
            wrapper.eq(SysBannerNotice::getStatus, status);
        }
        return sysBannerNoticeMapper.selectList(wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SysBannerNotice createBannerNotice(BannerNoticeRequest request) {
        String contentType = validateContentType(request.contentType());
        if ("NOTICE".equals(contentType) && !StringUtils.hasText(request.content())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "门店公告正文不能为空");
        }

        SysBannerNotice entity = new SysBannerNotice();
        entity.setContentType(contentType);
        entity.setTitle(request.title().trim());
        entity.setImageUrl(trimToNull(request.imageUrl()));
        entity.setContent(trimToNull(request.content()));
        entity.setLinkUrl(trimToNull(request.linkUrl()));
        entity.setIsPinned(Integer.valueOf(1).equals(request.isPinned()) ? 1 : 0);
        entity.setSortOrder(request.sortOrder() != null ? request.sortOrder() : 0);
        entity.setStatus(request.status() != null && request.status() == 0 ? 0 : 1);
        sysBannerNoticeMapper.insert(entity);
        return sysBannerNoticeMapper.selectById(entity.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SysBannerNotice updateBannerNotice(Long id, BannerNoticeRequest request) {
        SysBannerNotice existing = sysBannerNoticeMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "轮播图或公告记录不存在");
        }
        String contentType = validateContentType(request.contentType());
        if ("NOTICE".equals(contentType) && !StringUtils.hasText(request.content())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "门店公告正文不能为空");
        }

        Integer isPinned = request.isPinned() != null ? (request.isPinned() == 1 ? 1 : 0) : existing.getIsPinned();
        Integer sortOrder = request.sortOrder() != null ? request.sortOrder() : existing.getSortOrder();
        Integer status = request.status() != null ? (request.status() == 0 ? 0 : 1) : existing.getStatus();

        sysBannerNoticeMapper.update(null, new LambdaUpdateWrapper<SysBannerNotice>()
                .eq(SysBannerNotice::getId, id)
                .set(SysBannerNotice::getContentType, contentType)
                .set(SysBannerNotice::getTitle, request.title().trim())
                .set(SysBannerNotice::getImageUrl, trimToNull(request.imageUrl()))
                .set(SysBannerNotice::getContent, trimToNull(request.content()))
                .set(SysBannerNotice::getLinkUrl, trimToNull(request.linkUrl()))
                .set(SysBannerNotice::getIsPinned, isPinned)
                .set(SysBannerNotice::getSortOrder, sortOrder)
                .set(SysBannerNotice::getStatus, status));

        return sysBannerNoticeMapper.selectById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteBannerNotice(Long id) {
        SysBannerNotice existing = sysBannerNoticeMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "轮播图或公告记录不存在");
        }
        sysBannerNoticeMapper.deleteById(id);
    }

    @Override
    public PageResult<AdminUserVO> pageUsers(String role, Integer status, String keyword, long page, long size) {
        long safePage = Math.max(page, 1);
        long safeSize = Math.min(Math.max(size, 1), 100);

        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<SysUser>()
                .orderByDesc(SysUser::getCreatedAt, SysUser::getId);

        if (StringUtils.hasText(role) && !"ALL".equalsIgnoreCase(role)) {
            wrapper.eq(SysUser::getRole, role.trim().toUpperCase());
        }
        if (status != null) {
            wrapper.eq(SysUser::getStatus, status);
        }
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(SysUser::getUsername, kw)
                    .or().like(SysUser::getNickname, kw)
                    .or().like(SysUser::getPhone, kw));
        }

        Page<SysUser> mpPage = sysUserMapper.selectPage(new Page<>(safePage, safeSize), wrapper);
        List<AdminUserVO> vos = mpPage.getRecords().stream().map(this::toAdminUserVO).toList();
        return PageResult.of(vos, mpPage.getTotal(), mpPage.getCurrent(), mpPage.getSize());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AdminUserVO updateUserStatus(Long id, UserStatusRequest request) {
        SysUser user = sysUserMapper.selectById(id);
        if (user == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "用户账号不存在");
        }
        if (request.status() == null || (request.status() != 0 && request.status() != 1)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "账号状态仅支持 0 或 1");
        }
        Long currentUserId = SecurityUtils.getCurrentUserId();
        if (currentUserId.equals(id) && Integer.valueOf(0).equals(request.status())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "禁止禁用当前登录的管理员自身账号");
        }

        LambdaUpdateWrapper<SysUser> updateWrapper = new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, id)
                .set(SysUser::getStatus, request.status());
        if (Integer.valueOf(1).equals(request.status())) {
            updateWrapper.set(SysUser::getLoginFailCount, 0)
                    .set(SysUser::getLockUntil, null);
        }
        sysUserMapper.update(null, updateWrapper);

        SysUser updated = sysUserMapper.selectById(id);
        return toAdminUserVO(updated != null ? updated : user);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetUserPassword(Long id, ResetPasswordRequest request) {
        SysUser user = sysUserMapper.selectById(id);
        if (user == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "用户账号不存在");
        }
        Long currentUserId = SecurityUtils.getCurrentUserId();
        if (currentUserId.equals(id)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "请前往个人设置页面修改当前登录账号密码");
        }
        sysUserMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, id)
                .set(SysUser::getPasswordHash, passwordEncoder.encode(request.newPassword()))
                .set(SysUser::getLoginFailCount, 0)
                .set(SysUser::getLockUntil, null)
                .setSql("token_version = COALESCE(token_version, 1) + 1"));
    }

    @Override
    public PageResult<SysOperationLog> pageOperationLogs(String module, String operatorName,
                                                         LocalDate startDate, LocalDate endDate,
                                                         long page, long size) {
        long safePage = Math.max(page, 1);
        long safeSize = Math.min(Math.max(size, 1), 100);

        LambdaQueryWrapper<SysOperationLog> wrapper = new LambdaQueryWrapper<SysOperationLog>()
                .orderByDesc(SysOperationLog::getCreatedAt, SysOperationLog::getId);

        if (StringUtils.hasText(module) && !"ALL".equalsIgnoreCase(module)) {
            wrapper.eq(SysOperationLog::getModule, module.trim().toUpperCase());
        }
        if (StringUtils.hasText(operatorName)) {
            wrapper.like(SysOperationLog::getOperatorName, operatorName.trim());
        }
        if (startDate != null) {
            wrapper.ge(SysOperationLog::getCreatedAt, startDate.atStartOfDay());
        }
        if (endDate != null) {
            wrapper.lt(SysOperationLog::getCreatedAt, endDate.plusDays(1).atStartOfDay());
        }

        Page<SysOperationLog> mpPage = sysOperationLogMapper.selectPage(new Page<>(safePage, safeSize), wrapper);
        return PageResult.from(mpPage);
    }

    private void recalculateGroomerAvgRating(Long groomerId) {
        if (groomerId == null) {
            return;
        }
        List<AppointmentReview> visibleReviews = appointmentReviewMapper.selectList(
                new LambdaQueryWrapper<AppointmentReview>()
                        .eq(AppointmentReview::getGroomerId, groomerId)
                        .eq(AppointmentReview::getVisible, 1)
        );

        BigDecimal avgRating;
        if (visibleReviews.isEmpty()) {
            avgRating = DEFAULT_RATING;
        } else {
            BigDecimal sum = BigDecimal.ZERO;
            for (AppointmentReview r : visibleReviews) {
                int rating = r.getGroomerRating() != null ? r.getGroomerRating() : 5;
                sum = sum.add(BigDecimal.valueOf(rating));
            }
            avgRating = sum.divide(BigDecimal.valueOf(visibleReviews.size()), 2, RoundingMode.HALF_UP);
        }

        groomerProfileMapper.update(null, new LambdaUpdateWrapper<GroomerProfile>()
                .eq(GroomerProfile::getId, groomerId)
                .set(GroomerProfile::getAvgRating, avgRating));
    }

    private List<AdminReviewVO> enrichReviews(List<AppointmentReview> reviews) {
        if (reviews.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> ownerIds = reviews.stream().map(AppointmentReview::getOwnerId).collect(Collectors.toSet());
        Set<Long> groomerIds = reviews.stream().map(AppointmentReview::getGroomerId).collect(Collectors.toSet());
        Set<Long> apptIds = reviews.stream().map(AppointmentReview::getAppointmentId).collect(Collectors.toSet());

        Map<Long, GroomerProfile> groomerMap = groomerProfileMapper.selectBatchIds(groomerIds).stream()
                .collect(Collectors.toMap(GroomerProfile::getId, Function.identity()));

        Set<Long> allUserIds = groomerMap.values().stream()
                .map(GroomerProfile::getUserId)
                .collect(Collectors.toSet());
        allUserIds.addAll(ownerIds);
        Map<Long, SysUser> userMap = allUserIds.isEmpty() ? Collections.emptyMap()
                : sysUserMapper.selectBatchIds(allUserIds).stream()
                        .collect(Collectors.toMap(SysUser::getId, Function.identity()));

        Map<Long, Appointment> apptMap = appointmentMapper.selectBatchIds(apptIds).stream()
                .collect(Collectors.toMap(Appointment::getId, Function.identity()));

        Set<Long> petIds = apptMap.values().stream()
                .map(Appointment::getPetId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        List<Pet> pets = petIds.isEmpty() ? Collections.emptyList()
                : petMapper.selectBatchIdsIncludeDeleted(petIds);
        if ((pets == null || pets.isEmpty()) && !petIds.isEmpty()) {
            pets = petMapper.selectBatchIds(petIds);
        }
        Map<Long, Pet> petMap = pets == null ? Collections.emptyMap()
                : pets.stream().collect(Collectors.toMap(Pet::getId, Function.identity(), (a, b) -> a));

        return reviews.stream().map(r -> {
            SysUser owner = userMap.get(r.getOwnerId());
            Appointment appt = apptMap.get(r.getAppointmentId());
            Pet pet = appt != null ? petMap.get(appt.getPetId()) : null;
            GroomerProfile gp = groomerMap.get(r.getGroomerId());
            SysUser groomerUser = gp != null ? userMap.get(gp.getUserId()) : null;

            return new AdminReviewVO(
                    r.getId(),
                    r.getAppointmentId(),
                    appt != null ? appt.getOrderNo() : null,
                    r.getOwnerId(),
                    owner != null ? owner.getNickname() : null,
                    owner != null ? owner.getAvatarUrl() : null,
                    pet != null ? pet.getId() : (appt != null ? appt.getPetId() : null),
                    pet != null ? pet.getName() : (appt != null ? "已删除宠物" : null),
                    pet != null ? pet.getBreed() : null,
                    r.getGroomerId(),
                    groomerUser != null ? groomerUser.getNickname() : null,
                    r.getServiceRating(),
                    r.getGroomerRating(),
                    r.getTags() != null ? r.getTags() : Collections.emptyList(),
                    r.getContent(),
                    r.getImageUrls() != null ? r.getImageUrls() : Collections.emptyList(),
                    r.getMerchantReply(),
                    r.getRepliedAt(),
                    r.getVisible(),
                    r.getCreatedAt()
            );
        }).toList();
    }

    private AdminUserVO toAdminUserVO(SysUser user) {
        return new AdminUserVO(
                user.getId(),
                user.getUsername(),
                user.getPhone(),
                user.getNickname(),
                user.getAvatarUrl(),
                user.getRole(),
                user.getStatus(),
                user.getLoginFailCount(),
                user.getLockUntil(),
                user.getLastLoginAt(),
                user.getCreatedAt()
        );
    }

    private String validateContentType(String contentType) {
        String normalized = contentType == null ? "" : contentType.trim().toUpperCase();
        if (!VALID_CONTENT_TYPES.contains(normalized)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "内容类型仅支持 BANNER 或 NOTICE");
        }
        return normalized;
    }

    private BigDecimal scaleAmount(BigDecimal value) {
        return value == null ? ZERO_AMOUNT : value.setScale(2, RoundingMode.HALF_UP);
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
