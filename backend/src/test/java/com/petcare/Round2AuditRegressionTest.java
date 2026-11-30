package com.petcare;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.petcare.common.api.ErrorCode;
import com.petcare.common.enums.AppointmentStatus;
import com.petcare.common.enums.CancelRequestStatus;
import com.petcare.common.enums.CheckupCoatStatus;
import com.petcare.common.enums.CheckupEarStatus;
import com.petcare.common.enums.CheckupMoodStatus;
import com.petcare.common.enums.CheckupSkinStatus;
import com.petcare.common.enums.CoatType;
import com.petcare.common.enums.HealthRecordType;
import com.petcare.common.enums.PayStatus;
import com.petcare.common.enums.PetSpecies;
import com.petcare.common.enums.ReminderStatus;
import com.petcare.common.enums.ScheduleStatus;
import com.petcare.common.enums.ServiceStage;
import com.petcare.common.enums.UserRole;
import com.petcare.common.exception.BusinessException;
import com.petcare.common.util.JwtUtils;
import com.petcare.dto.appointment.AppointmentDtos.AppointmentDetailVO;
import com.petcare.dto.appointment.AppointmentDtos.ReassignRequest;
import com.petcare.dto.auth.ChangePasswordRequest;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.CheckupSubmitRequest;
import com.petcare.dto.health.HealthDtos.HealthRecordSaveRequest;
import com.petcare.dto.ops.ReviewAndAdminDtos.ResetPasswordRequest;
import com.petcare.dto.pet.PetSaveRequest;
import com.petcare.entity.Appointment;
import com.petcare.entity.GroomerProfile;
import com.petcare.entity.GroomerSchedule;
import com.petcare.entity.GroomingCheckup;
import com.petcare.entity.HealthRecord;
import com.petcare.entity.HealthReminder;
import com.petcare.entity.HealthReminderRule;
import com.petcare.entity.Pet;
import com.petcare.entity.SysUser;
import com.petcare.mapper.AppointmentItemMapper;
import com.petcare.mapper.AppointmentMapper;
import com.petcare.mapper.AppointmentReviewMapper;
import com.petcare.mapper.AppointmentStageLogMapper;
import com.petcare.mapper.DashboardMapper;
import com.petcare.mapper.GroomerProfileMapper;
import com.petcare.mapper.GroomerScheduleMapper;
import com.petcare.mapper.GroomingCheckupMapper;
import com.petcare.mapper.HealthRecordMapper;
import com.petcare.mapper.HealthReminderMapper;
import com.petcare.mapper.HealthReminderRuleMapper;
import com.petcare.mapper.PetAlertTagMapper;
import com.petcare.mapper.PetMapper;
import com.petcare.mapper.ServiceCategoryMapper;
import com.petcare.mapper.ServiceItemMapper;
import com.petcare.mapper.ServicePricingMapper;
import com.petcare.mapper.SysBannerNoticeMapper;
import com.petcare.mapper.SysOperationLogMapper;
import com.petcare.mapper.SysUserMapper;
import com.petcare.security.LoginUser;
import com.petcare.service.NotificationService;
import com.petcare.service.impl.AppointmentServiceImpl;
import com.petcare.service.impl.AuthServiceImpl;
import com.petcare.service.impl.GroomingCheckupServiceImpl;
import com.petcare.service.impl.HealthRecordServiceImpl;
import com.petcare.service.impl.ReviewAndAdminServiceImpl;
import com.petcare.vo.auth.AuthTokenVO;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class Round2AuditRegressionTest {

    private static final String TEST_JWT_SECRET =
            "PetCareStudioRound2AuditRegressionTestSecretKeyAtLeast32Bytes2026!";

    @Mock private AppointmentMapper appointmentMapper;
    @Mock private AppointmentItemMapper appointmentItemMapper;
    @Mock private AppointmentStageLogMapper appointmentStageLogMapper;
    @Mock private AppointmentReviewMapper appointmentReviewMapper;
    @Mock private GroomingCheckupMapper groomingCheckupMapper;
    @Mock private GroomerScheduleMapper groomerScheduleMapper;
    @Mock private GroomerProfileMapper groomerProfileMapper;
    @Mock private PetMapper petMapper;
    @Mock private PetAlertTagMapper petAlertTagMapper;
    @Mock private ServiceItemMapper serviceItemMapper;
    @Mock private ServicePricingMapper servicePricingMapper;
    @Mock private ServiceCategoryMapper serviceCategoryMapper;
    @Mock private HealthRecordMapper healthRecordMapper;
    @Mock private HealthReminderMapper healthReminderMapper;
    @Mock private HealthReminderRuleMapper healthReminderRuleMapper;
    @Mock private SysUserMapper sysUserMapper;
    @Mock private SysBannerNoticeMapper sysBannerNoticeMapper;
    @Mock private SysOperationLogMapper sysOperationLogMapper;
    @Mock private DashboardMapper dashboardMapper;
    @Mock private NotificationService notificationService;

    private AppointmentServiceImpl appointmentService;
    private GroomingCheckupServiceImpl checkupService;
    private HealthRecordServiceImpl healthRecordService;
    private AuthServiceImpl authService;
    private ReviewAndAdminServiceImpl reviewAndAdminService;
    private JwtUtils jwtUtils;
    private PasswordEncoder passwordEncoder;

    @BeforeAll
    static void initMyBatisPlusTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, Appointment.class);
        TableInfoHelper.initTableInfo(assistant, GroomingCheckup.class);
        TableInfoHelper.initTableInfo(assistant, GroomerProfile.class);
        TableInfoHelper.initTableInfo(assistant, GroomerSchedule.class);
        TableInfoHelper.initTableInfo(assistant, HealthRecord.class);
        TableInfoHelper.initTableInfo(assistant, HealthReminder.class);
        TableInfoHelper.initTableInfo(assistant, Pet.class);
        TableInfoHelper.initTableInfo(assistant, SysUser.class);
    }

    @BeforeEach
    void setUp() {
        appointmentService = new AppointmentServiceImpl(
                appointmentMapper, appointmentItemMapper, appointmentStageLogMapper,
                appointmentReviewMapper, groomingCheckupMapper, groomerScheduleMapper,
                groomerProfileMapper, petMapper, petAlertTagMapper,
                serviceItemMapper, servicePricingMapper, serviceCategoryMapper,
                sysUserMapper, notificationService);

        checkupService = new GroomingCheckupServiceImpl(
                appointmentMapper, appointmentItemMapper, appointmentStageLogMapper,
                groomingCheckupMapper, healthRecordMapper, petMapper,
                petAlertTagMapper, groomerProfileMapper, sysUserMapper, notificationService);

        healthRecordService = new HealthRecordServiceImpl(
                petMapper, appointmentMapper, healthRecordMapper,
                healthReminderMapper, healthReminderRuleMapper, notificationService);

        passwordEncoder = new BCryptPasswordEncoder();
        jwtUtils = new JwtUtils(TEST_JWT_SECRET, 7200L, 604800L);
        authService = new AuthServiceImpl(sysUserMapper, groomerProfileMapper, passwordEncoder, jwtUtils);

        reviewAndAdminService = new ReviewAndAdminServiceImpl(
                appointmentMapper, appointmentReviewMapper, groomerProfileMapper,
                petMapper, sysUserMapper, sysBannerNoticeMapper,
                sysOperationLogMapper, dashboardMapper, passwordEncoder);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(Long userId, String username, String nickname, UserRole role, Long groomerId) {
        LoginUser loginUser = new LoginUser(userId, username, nickname, role.name(), groomerId);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        loginUser,
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))
                )
        );
    }

    @Test
    @DisplayName("R2-P0-1a: mockPay acquires schedule & pet locks and rejects if groomer slot was taken after expiry window")
    void mockPayRejectsWhenGroomerSlotTakenAfterExpiryRace() {
        authenticateAs(4L, "owner_su", "苏晴", UserRole.OWNER, null);

        LocalDate tomorrow = LocalDate.now().plusDays(1);
        Appointment appt = new Appointment();
        appt.setId(3001L);
        appt.setOrderNo("PC202611309901");
        appt.setOwnerId(4L);
        appt.setPetId(101L);
        appt.setGroomerId(1L);
        appt.setScheduleId(50L);
        appt.setAppointmentDate(tomorrow);
        appt.setStartTime(LocalTime.of(14, 0));
        appt.setEndTime(LocalTime.of(15, 0));
        appt.setStatus(AppointmentStatus.PENDING_PAY.name());
        appt.setPayStatus(PayStatus.UNPAID.name());
        appt.setExpireAt(LocalDateTime.now().plusSeconds(1));

        GroomerSchedule schedule = new GroomerSchedule();
        schedule.setId(50L);
        schedule.setGroomerId(1L);
        schedule.setWorkDate(tomorrow);
        schedule.setStartTime(LocalTime.of(9, 0));
        schedule.setEndTime(LocalTime.of(18, 0));
        schedule.setStatus(ScheduleStatus.WORKING.name());
        schedule.setMaxOrders(6);

        Pet pet = new Pet();
        pet.setId(101L);
        pet.setOwnerId(4L);
        pet.setName("糯米");

        when(appointmentMapper.selectById(3001L)).thenReturn(appt);
        when(groomerScheduleMapper.selectByIdForUpdate(50L)).thenReturn(schedule);
        when(petMapper.selectByIdForUpdate(101L)).thenReturn(pet);
        when(appointmentMapper.selectActiveByGroomerAndDate(1L, tomorrow)).thenReturn(Collections.emptyList());
        when(appointmentMapper.countGroomerOverlap(1L, tomorrow, LocalTime.of(14, 0), LocalTime.of(15, 0), 3001L))
                .thenReturn(1L); // concurrent booking took the slot!

        assertThatThrownBy(() -> appointmentService.mockPay(3001L))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(ErrorCode.APPT_SLOT_CONFLICT));

        verify(appointmentMapper, never()).update(eq(null), any());
    }

    @Test
    @DisplayName("R2-P0-1b: mockPay rejects when SQL CAS expire_at > NOW() guard returns 0")
    void mockPayRejectsWhenSqlCasExpireGuardFails() {
        authenticateAs(4L, "owner_su", "苏晴", UserRole.OWNER, null);

        LocalDate tomorrow = LocalDate.now().plusDays(1);
        Appointment appt = new Appointment();
        appt.setId(3002L);
        appt.setOrderNo("PC202611309902");
        appt.setOwnerId(4L);
        appt.setPetId(101L);
        appt.setGroomerId(1L);
        appt.setScheduleId(50L);
        appt.setAppointmentDate(tomorrow);
        appt.setStartTime(LocalTime.of(14, 0));
        appt.setEndTime(LocalTime.of(15, 0));
        appt.setStatus(AppointmentStatus.PENDING_PAY.name());
        appt.setPayStatus(PayStatus.UNPAID.name());
        appt.setExpireAt(LocalDateTime.now().plusSeconds(1));

        GroomerSchedule schedule = new GroomerSchedule();
        schedule.setId(50L);
        schedule.setGroomerId(1L);
        schedule.setWorkDate(tomorrow);
        schedule.setStartTime(LocalTime.of(9, 0));
        schedule.setEndTime(LocalTime.of(18, 0));
        schedule.setStatus(ScheduleStatus.WORKING.name());
        schedule.setMaxOrders(6);

        Pet pet = new Pet();
        pet.setId(101L);
        pet.setOwnerId(4L);
        pet.setName("糯米");

        when(appointmentMapper.selectById(3002L)).thenReturn(appt);
        when(groomerScheduleMapper.selectByIdForUpdate(50L)).thenReturn(schedule);
        when(petMapper.selectByIdForUpdate(101L)).thenReturn(pet);
        when(appointmentMapper.selectActiveByGroomerAndDate(1L, tomorrow)).thenReturn(Collections.emptyList());
        when(appointmentMapper.countGroomerOverlap(1L, tomorrow, LocalTime.of(14, 0), LocalTime.of(15, 0), 3002L))
                .thenReturn(0L);
        when(appointmentMapper.countPetOverlap(101L, tomorrow, LocalTime.of(14, 0), LocalTime.of(15, 0), 3002L))
                .thenReturn(0L);
        when(appointmentMapper.update(eq(null), any())).thenReturn(0); // DB NOW() >= expire_at!

        assertThatThrownBy(() -> appointmentService.mockPay(3002L))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(ErrorCode.APPT_INVALID_TRANSITION));
    }

    @Test
    @DisplayName("R2-P0-2: Soft-deleted pet preserves real petInfo snapshot and marks deleted=true on appointment detail")
    void softDeletedPetPreservesSnapshotAndMarksDeletedFlag() {
        authenticateAs(4L, "owner_su", "苏晴", UserRole.OWNER, null);

        Appointment appt = new Appointment();
        appt.setId(3003L);
        appt.setOrderNo("PC202611250001");
        appt.setOwnerId(4L);
        appt.setPetId(101L);
        appt.setGroomerId(1L);
        appt.setAppointmentDate(LocalDate.now().minusDays(3));
        appt.setStartTime(LocalTime.of(10, 0));
        appt.setEndTime(LocalTime.of(11, 30));
        appt.setTotalDurationMinutes(90);
        appt.setTotalAmount(new BigDecimal("116.00"));
        appt.setStatus(AppointmentStatus.COMPLETED.name());
        appt.setPayStatus(PayStatus.PAID.name());
        appt.setCancelRequestStatus(CancelRequestStatus.NONE.name());
        appt.setRescheduleCount(0);
        appt.setAlertTagsSnapshot(Collections.emptyList());

        Pet deletedPet = new Pet();
        deletedPet.setId(101L);
        deletedPet.setOwnerId(4L);
        deletedPet.setName("糯米");
        deletedPet.setSpecies("DOG");
        deletedPet.setBreed("泰迪");
        deletedPet.setDeleted(1);

        SysUser owner = new SysUser();
        owner.setId(4L);
        owner.setNickname("苏晴");
        owner.setPhone("13900000001");

        GroomerProfile gp = new GroomerProfile();
        gp.setId(1L);
        gp.setUserId(2L);
        gp.setEmployeeNo("G001");

        SysUser groomerUser = new SysUser();
        groomerUser.setId(2L);
        groomerUser.setNickname("林小暖");

        when(appointmentMapper.selectById(3003L)).thenReturn(appt);
        when(petMapper.selectByIdIncludeDeleted(101L)).thenReturn(deletedPet);
        when(sysUserMapper.selectById(4L)).thenReturn(owner);
        when(groomerProfileMapper.selectById(1L)).thenReturn(gp);
        when(sysUserMapper.selectById(2L)).thenReturn(groomerUser);
        when(appointmentItemMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(appointmentStageLogMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(groomingCheckupMapper.selectOne(any())).thenReturn(null);

        AppointmentDetailVO detail = appointmentService.getAppointmentDetail(3003L);

        assertThat(detail.petInfo()).isNotNull();
        assertThat(detail.petInfo().name()).isEqualTo("糯米");
        assertThat(detail.petInfo().deleted()).isTrue();
    }

    @Test
    @DisplayName("R2-P1-1a: changePassword increments token_version and returns fresh AuthTokenVO for seamless session sync")
    void changePasswordReturnsFreshTokenWithIncrementedVersion() {
        authenticateAs(4L, "owner_su", "苏晴", UserRole.OWNER, null);

        SysUser existing = new SysUser();
        existing.setId(4L);
        existing.setUsername("owner_su");
        existing.setNickname("苏晴");
        existing.setPhone("13900000001");
        existing.setRole(UserRole.OWNER.name());
        existing.setStatus(1);
        existing.setTokenVersion(1);
        existing.setPasswordHash(passwordEncoder.encode("PetCare@2026"));

        SysUser updated = new SysUser();
        updated.setId(4L);
        updated.setUsername("owner_su");
        updated.setNickname("苏晴");
        updated.setPhone("13900000001");
        updated.setRole(UserRole.OWNER.name());
        updated.setStatus(1);
        updated.setTokenVersion(2);
        updated.setPasswordHash(passwordEncoder.encode("NewPass@2026"));

        when(sysUserMapper.selectById(4L)).thenReturn(existing, updated);

        ChangePasswordRequest req = new ChangePasswordRequest();
        req.setOldPassword("PetCare@2026");
        req.setNewPassword("NewPass@2026");

        AuthTokenVO newToken = authService.changePassword(req);

        assertThat(newToken).isNotNull();
        assertThat(newToken.getAccessToken()).isNotBlank();
        assertThat(jwtUtils.extractTokenVersion(jwtUtils.parseClaims(newToken.getAccessToken()))).isEqualTo(2);
        assertThat(jwtUtils.extractTokenVersion(jwtUtils.parseClaims(newToken.getRefreshToken()))).isEqualTo(2);
    }

    @Test
    @DisplayName("R2-P1-1b: Admin cannot reset their own password via admin user-management endpoint")
    void adminCannotResetOwnPassword() {
        authenticateAs(1L, "admin", "店长小悦", UserRole.ADMIN, null);

        SysUser admin = new SysUser();
        admin.setId(1L);
        admin.setUsername("admin");
        admin.setRole(UserRole.ADMIN.name());
        when(sysUserMapper.selectById(1L)).thenReturn(admin);

        assertThatThrownBy(() -> reviewAndAdminService.resetUserPassword(1L, new ResetPasswordRequest("NewAdmin@2026")))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(ErrorCode.VALIDATION_ERROR));

        verify(sysUserMapper, never()).update(eq(null), any());
    }

    @Test
    @DisplayName("R2-P1-2: markNoShow strictly blocks appointments with PENDING cancel request")
    void markNoShowBlocksPendingCancelRequest() {
        authenticateAs(2L, "groomer_lin", "林小暖", UserRole.GROOMER, 1L);

        Appointment appt = new Appointment();
        appt.setId(3004L);
        appt.setOrderNo("PC202611309904");
        appt.setOwnerId(4L);
        appt.setPetId(101L);
        appt.setGroomerId(1L);
        appt.setAppointmentDate(LocalDate.now());
        appt.setStartTime(LocalTime.now().minusHours(2));
        appt.setStatus(AppointmentStatus.CONFIRMED.name());
        appt.setCancelRequestStatus(CancelRequestStatus.PENDING.name());

        when(appointmentMapper.selectById(3004L)).thenReturn(appt);

        assertThatThrownBy(() -> checkupService.markNoShow(3004L))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(ErrorCode.APPT_INVALID_TRANSITION));

        verify(appointmentMapper, never()).update(eq(null), any());
    }

    @Test
    @DisplayName("R2-P1-3a: Editing an old VACCINE record whose reminder is already DONE without changing nextDueDate does not resurrect OVERDUE reminder")
    void editingDoneVaccineRecordDoesNotResurrectOverdueReminder() {
        authenticateAs(4L, "owner_su", "苏晴", UserRole.OWNER, null);

        Pet pet = new Pet();
        pet.setId(101L);
        pet.setOwnerId(4L);
        pet.setName("糯米");
        pet.setSpecies("DOG");

        LocalDate pastDue = LocalDate.now().minusDays(20);
        HealthRecord existing = new HealthRecord();
        existing.setId(901L);
        existing.setPetId(101L);
        existing.setRecordType(HealthRecordType.VACCINE.name());
        existing.setTitle("狂犬病疫苗");
        existing.setRecordDate(LocalDate.now().minusDays(385));
        existing.setNextDueDate(pastDue);
        existing.setCreatedRole(UserRole.OWNER.name());

        HealthReminder terminalReminder = new HealthReminder();
        terminalReminder.setId(501L);
        terminalReminder.setSourceRecordId(901L);
        terminalReminder.setStatus(ReminderStatus.DONE.name());

        when(petMapper.selectById(101L)).thenReturn(pet);
        when(healthRecordMapper.selectById(901L)).thenReturn(existing);
        when(healthRecordMapper.update(eq(null), any())).thenReturn(1);
        // 1st selectOne: active reminder -> null; 2nd selectOne: terminal reminder -> DONE
        when(healthReminderMapper.selectOne(any())).thenReturn(null, terminalReminder);

        HealthRecordSaveRequest editPhotosOnly = new HealthRecordSaveRequest(
                HealthRecordType.VACCINE,
                "狂犬病疫苗",
                existing.getRecordDate(),
                pastDue, // unchanged nextDueDate
                null,
                "瑞鹏宠物医院",
                "卫佳捌",
                null,
                0,
                "补传疫苗本照片",
                List.of("/uploads/health/2026/11/a.jpg")
        );

        healthRecordService.updateHealthRecord(101L, 901L, editPhotosOnly);

        verify(healthReminderMapper, never()).insert(any(HealthReminder.class));
    }

    @Test
    @DisplayName("R2-P1-3b: Binding a DOG vaccine rule to a CAT pet throws VALIDATION_ERROR")
    void bindingIncompatibleRuleSpeciesThrowsValidationError() {
        authenticateAs(4L, "owner_su", "苏晴", UserRole.OWNER, null);

        Pet cat = new Pet();
        cat.setId(102L);
        cat.setOwnerId(4L);
        cat.setName("汤圆");
        cat.setSpecies("CAT");

        HealthReminderRule dogRule = new HealthReminderRule();
        dogRule.setId(1L);
        dogRule.setSpecies("DOG");
        dogRule.setRecordType(HealthRecordType.VACCINE.name());
        dogRule.setItemName("犬六联核心疫苗");
        dogRule.setIntervalDays(365);
        dogRule.setAdvanceDays(7);
        dogRule.setEnabled(1);

        when(petMapper.selectById(102L)).thenReturn(cat);
        when(healthReminderRuleMapper.selectById(1L)).thenReturn(dogRule);

        HealthRecordSaveRequest req = new HealthRecordSaveRequest(
                HealthRecordType.VACCINE,
                "猫三联",
                LocalDate.now(),
                null,
                1L,
                null,
                null,
                null,
                0,
                null,
                Collections.emptyList()
        );

        assertThatThrownBy(() -> healthRecordService.createHealthRecord(102L, req))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(ErrorCode.VALIDATION_ERROR));
    }

    @Test
    @DisplayName("R2-P1-4: Checkup revision clears stale followUpNote and deletes orphan WEIGHT record when weightKg is cleared")
    void checkupRevisionClearsFollowUpAndDeletesOrphanWeight() {
        authenticateAs(2L, "groomer_lin", "林小暖", UserRole.GROOMER, 1L);

        Appointment appt = new Appointment();
        appt.setId(3005L);
        appt.setOrderNo("PC202611309905");
        appt.setOwnerId(4L);
        appt.setPetId(101L);
        appt.setGroomerId(1L);
        appt.setStatus(AppointmentStatus.IN_SERVICE.name());
        appt.setServiceStage(ServiceStage.PRE_CHECK.name());
        appt.setCancelRequestStatus(CancelRequestStatus.REJECTED.name());
        appt.setAlertTagsSnapshot(Collections.emptyList());

        GroomingCheckup existing = new GroomingCheckup();
        existing.setId(755L);
        existing.setAppointmentId(3005L);
        existing.setPetId(101L);
        existing.setGroomerId(1L);
        existing.setSuitableForGrooming(0);
        existing.setWeightKg(new BigDecimal("4.50"));
        existing.setFollowUpNote("旧回访备注");

        HealthRecord oldWeightRecord = new HealthRecord();
        oldWeightRecord.setId(955L);
        oldWeightRecord.setPetId(101L);
        oldWeightRecord.setSourceCheckupId(755L);
        oldWeightRecord.setRecordType(HealthRecordType.WEIGHT.name());
        oldWeightRecord.setWeightKg(new BigDecimal("4.50"));

        HealthRecord earlierWeightRecord = new HealthRecord();
        earlierWeightRecord.setId(900L);
        earlierWeightRecord.setPetId(101L);
        earlierWeightRecord.setRecordType(HealthRecordType.WEIGHT.name());
        earlierWeightRecord.setWeightKg(new BigDecimal("4.30"));

        when(appointmentMapper.selectById(3005L)).thenReturn(appt);
        when(groomingCheckupMapper.selectCount(any())).thenReturn(1L);
        when(groomingCheckupMapper.selectOne(any())).thenReturn(existing);
        when(groomingCheckupMapper.updateById(any(GroomingCheckup.class))).thenReturn(1);
        when(appointmentMapper.update(eq(null), any())).thenReturn(1);
        // 1st selectOne: GROOMING_CHECK -> null; 2nd selectOne: old WEIGHT -> oldWeightRecord; 3rd selectOne: latest remaining WEIGHT -> earlierWeightRecord
        when(healthRecordMapper.selectOne(any())).thenReturn(null, oldWeightRecord, earlierWeightRecord);

        CheckupSubmitRequest reviseNoWeight = new CheckupSubmitRequest(
                true,
                CheckupSkinStatus.REDNESS,
                CheckupEarStatus.NORMAL,
                CheckupCoatStatus.NORMAL,
                CheckupMoodStatus.CALM,
                null, // cleared weightKg
                true,
                "复核仅轻微发红，采用低敏洗护",
                Collections.emptyList()
        );

        checkupService.submitCheckup(3005L, reviseNoWeight);

        assertThat(existing.getFollowUpNote()).isNull();
        assertThat(existing.getFollowedBy()).isNull();
        assertThat(existing.getFollowedAt()).isNull();
        verify(healthRecordMapper, times(1)).deleteById(955L);
        verify(petMapper, times(1)).update(eq(null), any());
    }

    @Test
    @DisplayName("R2-P2-5 & R2-P2-6: Invalid PetSaveRequest.gender fails validation; reassignGroomer blocks PENDING cancel")
    void petGenderValidationAndReassignBlocksPendingCancel() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

        PetSaveRequest invalidReq = new PetSaveRequest();
        invalidReq.setName("糯米");
        invalidReq.setSpecies(PetSpecies.DOG);
        invalidReq.setBreed("泰迪");
        invalidReq.setGender("SUPER_LONG_INVALID_GENDER_VALUE");
        invalidReq.setWeightKg(new BigDecimal("4.50"));
        invalidReq.setCoatType(CoatType.LONG);

        Set<ConstraintViolation<PetSaveRequest>> violations = validator.validate(invalidReq);
        assertThat(violations).anyMatch(v -> "gender".equals(v.getPropertyPath().toString()));

        invalidReq.setGender("female");
        assertThat(validator.validate(invalidReq)).isEmpty();

        // R2-P2-6: reassignGroomer blocks PENDING cancel request
        authenticateAs(1L, "admin", "店长小悦", UserRole.ADMIN, null);
        Appointment appt = new Appointment();
        appt.setId(3006L);
        appt.setStatus(AppointmentStatus.CONFIRMED.name());
        appt.setCancelRequestStatus(CancelRequestStatus.PENDING.name());
        when(appointmentMapper.selectById(3006L)).thenReturn(appt);

        assertThatThrownBy(() -> appointmentService.reassignGroomer(3006L, new ReassignRequest(2L, "临时调整")))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(ErrorCode.APPT_INVALID_TRANSITION));
    }
}
