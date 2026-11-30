package com.petcare;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.petcare.aspect.AuditLog;
import com.petcare.aspect.OperationLogAspect;
import com.petcare.common.api.ErrorCode;
import com.petcare.common.enums.AppointmentStatus;
import com.petcare.common.enums.CancelRequestStatus;
import com.petcare.common.enums.CheckupCoatStatus;
import com.petcare.common.enums.CheckupEarStatus;
import com.petcare.common.enums.CheckupMoodStatus;
import com.petcare.common.enums.CheckupSkinStatus;
import com.petcare.common.enums.FollowUpStatus;
import com.petcare.common.enums.HealthRecordType;
import com.petcare.common.enums.PayStatus;
import com.petcare.common.enums.ServiceStage;
import com.petcare.common.enums.UserRole;
import com.petcare.common.exception.BusinessException;
import com.petcare.common.util.JwtUtils;
import com.petcare.dto.appointment.AppointmentDtos.AppointmentDetailVO;
import com.petcare.dto.auth.LoginRequest;
import com.petcare.dto.auth.RefreshTokenRequest;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.CheckInRequest;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.CheckupSubmitRequest;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.CheckupSubmitVO;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.StageAdvanceRequest;
import com.petcare.dto.health.HealthDtos.HealthRecordSaveRequest;
import com.petcare.entity.Appointment;
import com.petcare.entity.GroomerProfile;
import com.petcare.entity.GroomingCheckup;
import com.petcare.entity.HealthRecord;
import com.petcare.entity.HealthReminder;
import com.petcare.entity.Pet;
import com.petcare.entity.SysOperationLog;
import com.petcare.entity.SysUser;
import com.petcare.mapper.AppointmentItemMapper;
import com.petcare.mapper.AppointmentMapper;
import com.petcare.mapper.AppointmentReviewMapper;
import com.petcare.mapper.AppointmentStageLogMapper;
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
import com.petcare.mapper.SysOperationLogMapper;
import com.petcare.mapper.SysUserMapper;
import com.petcare.security.LoginUser;
import com.petcare.service.NotificationService;
import com.petcare.service.impl.AppointmentServiceImpl;
import com.petcare.service.impl.AuthServiceImpl;
import com.petcare.service.impl.FileStorageServiceImpl;
import com.petcare.service.impl.GroomingCheckupServiceImpl;
import com.petcare.service.impl.HealthRecordServiceImpl;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.aspectj.lang.ProceedingJoinPoint;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditFixesRegressionTest {

    private static final String TEST_JWT_SECRET =
            "PetCareStudioAuditRegressionTestSecretKeyAtLeast32Bytes2026!";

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
    @Mock private SysOperationLogMapper operationLogMapper;
    @Mock private NotificationService notificationService;

    private AppointmentServiceImpl appointmentService;
    private GroomingCheckupServiceImpl checkupService;
    private HealthRecordServiceImpl healthRecordService;
    private AuthServiceImpl authService;
    private JwtUtils jwtUtils;
    private PasswordEncoder passwordEncoder;

    @BeforeAll
    static void initMyBatisPlusTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, Appointment.class);
        TableInfoHelper.initTableInfo(assistant, GroomingCheckup.class);
        TableInfoHelper.initTableInfo(assistant, GroomerProfile.class);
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
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        RequestContextHolder.resetRequestAttributes();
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
    @DisplayName("P0-01: Rejected checkup abort can be revised in-place to suitable=true without deadlock")
    void rejectedCheckupCanBeRevisedToSuitable() {
        authenticateAs(2L, "groomer_lin", "林小暖", UserRole.GROOMER, 1L);

        Appointment appt = new Appointment();
        appt.setId(2001L);
        appt.setOrderNo("PC202611300099");
        appt.setOwnerId(4L);
        appt.setPetId(101L);
        appt.setGroomerId(1L);
        appt.setStatus(AppointmentStatus.IN_SERVICE.name());
        appt.setServiceStage(ServiceStage.PRE_CHECK.name());
        appt.setCancelRequestStatus(CancelRequestStatus.REJECTED.name());
        appt.setAlertTagsSnapshot(Collections.emptyList());

        GroomingCheckup existing = new GroomingCheckup();
        existing.setId(701L);
        existing.setAppointmentId(2001L);
        existing.setPetId(101L);
        existing.setGroomerId(1L);
        existing.setSuitableForGrooming(0);
        existing.setWeightKg(new BigDecimal("4.50"));

        Pet pet = new Pet();
        pet.setId(101L);
        pet.setOwnerId(4L);
        pet.setName("糯米");
        pet.setWeightKg(new BigDecimal("4.50"));

        when(appointmentMapper.selectById(2001L)).thenReturn(appt);
        when(groomingCheckupMapper.selectCount(any())).thenReturn(1L);
        when(groomingCheckupMapper.selectOne(any())).thenReturn(existing);
        when(appointmentMapper.update(eq(null), any())).thenReturn(1);
        when(groomingCheckupMapper.updateById(any(GroomingCheckup.class))).thenReturn(1);
        when(healthRecordMapper.selectOne(any())).thenReturn(null);

        CheckupSubmitRequest reviseReq = new CheckupSubmitRequest(
                true,
                CheckupSkinStatus.NORMAL,
                CheckupEarStatus.NORMAL,
                CheckupCoatStatus.NORMAL,
                CheckupMoodStatus.CALM,
                new BigDecimal("4.60"),
                true,
                "二次复核状态平稳，适宜洗护",
                Collections.emptyList()
        );

        CheckupSubmitVO result = checkupService.submitCheckup(2001L, reviseReq);

        assertThat(result.checkupId()).isEqualTo(701L);
        assertThat(result.hasAbnormality()).isFalse();
        assertThat(result.nextServiceStage()).isEqualTo(ServiceStage.WASHING.name());
        verify(groomingCheckupMapper, times(1)).updateById(any(GroomingCheckup.class));
        verify(groomingCheckupMapper, never()).insert(any(GroomingCheckup.class));
    }

    @Test
    @DisplayName("P0-02: Groomer viewing appointment detail receives null verifyCode and masked ownerPhone")
    void groomerAppointmentDetailRedactsVerifyCodeAndMasksPhone() {
        Appointment appt = new Appointment();
        appt.setId(1002L);
        appt.setOrderNo("PC202611300002");
        appt.setOwnerId(4L);
        appt.setPetId(101L);
        appt.setGroomerId(1L);
        appt.setAppointmentDate(LocalDate.now().plusDays(1));
        appt.setStartTime(LocalTime.of(14, 0));
        appt.setEndTime(LocalTime.of(16, 0));
        appt.setTotalDurationMinutes(120);
        appt.setTotalAmount(new BigDecimal("188.00"));
        appt.setStatus(AppointmentStatus.CONFIRMED.name());
        appt.setPayStatus(PayStatus.PAID.name());
        appt.setVerifyCode("882016");
        appt.setCancelRequestStatus(CancelRequestStatus.NONE.name());
        appt.setRescheduleCount(0);
        appt.setAlertTagsSnapshot(Collections.emptyList());

        Pet pet = new Pet();
        pet.setId(101L);
        pet.setName("糯米");
        pet.setSpecies("DOG");
        pet.setBreed("泰迪");

        SysUser owner = new SysUser();
        owner.setId(4L);
        owner.setNickname("苏晴");
        owner.setPhone("13900000001");

        GroomerProfile gp = new GroomerProfile();
        gp.setId(1L);
        gp.setUserId(2L);
        gp.setEmployeeNo("G001");
        gp.setTitle("首席犬猫美容师");

        SysUser groomerUser = new SysUser();
        groomerUser.setId(2L);
        groomerUser.setNickname("林小暖");

        when(appointmentMapper.selectById(1002L)).thenReturn(appt);
        when(petMapper.selectById(101L)).thenReturn(pet);
        when(sysUserMapper.selectById(4L)).thenReturn(owner);
        when(groomerProfileMapper.selectById(1L)).thenReturn(gp);
        when(sysUserMapper.selectById(2L)).thenReturn(groomerUser);
        when(appointmentItemMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(appointmentStageLogMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(groomingCheckupMapper.selectOne(any())).thenReturn(null);

        // Groomer must NOT see verifyCode or raw phone
        authenticateAs(2L, "groomer_lin", "林小暖", UserRole.GROOMER, 1L);
        AppointmentDetailVO groomerView = appointmentService.getAppointmentDetail(1002L);
        assertThat(groomerView.verifyCode()).isNull();
        assertThat(groomerView.ownerPhone()).isEqualTo("139****0001");

        // Owner MUST still see their own verifyCode and phone
        authenticateAs(4L, "owner_su", "苏晴", UserRole.OWNER, null);
        AppointmentDetailVO ownerView = appointmentService.getAppointmentDetail(1002L);
        assertThat(ownerView.verifyCode()).isEqualTo("882016");
        assertThat(ownerView.ownerPhone()).isEqualTo("13900000001");
    }

    @Test
    @DisplayName("P1-01: Concurrent READY_PICKUP -> FINISHED CAS failure prevents duplicate completed_orders increment")
    void finishStageCasFailureDoesNotIncrementCompletedOrders() {
        authenticateAs(2L, "groomer_lin", "林小暖", UserRole.GROOMER, 1L);

        Appointment appt = new Appointment();
        appt.setId(2002L);
        appt.setOrderNo("PC202611300100");
        appt.setOwnerId(4L);
        appt.setPetId(101L);
        appt.setGroomerId(1L);
        appt.setStatus(AppointmentStatus.IN_SERVICE.name());
        appt.setServiceStage(ServiceStage.READY_PICKUP.name());

        when(appointmentMapper.selectById(2002L)).thenReturn(appt);
        when(appointmentMapper.update(eq(null), any())).thenReturn(0); // concurrent loser

        assertThatThrownBy(() -> checkupService.advanceStage(
                2002L, new StageAdvanceRequest(ServiceStage.FINISHED, null, null)))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(ErrorCode.APPT_INVALID_TRANSITION));

        verify(groomerProfileMapper, never()).update(any(), any());
    }

    @Test
    @DisplayName("P1-02: Check-in is blocked when appointment has PENDING cancel request")
    void checkInBlockedWhenCancelRequestPending() {
        authenticateAs(2L, "groomer_lin", "林小暖", UserRole.GROOMER, 1L);

        Appointment appt = new Appointment();
        appt.setId(2003L);
        appt.setOrderNo("PC202611300101");
        appt.setOwnerId(4L);
        appt.setPetId(101L);
        appt.setGroomerId(1L);
        appt.setStatus(AppointmentStatus.CONFIRMED.name());
        appt.setVerifyCode("882016");
        appt.setCancelRequestStatus(CancelRequestStatus.PENDING.name());

        when(appointmentMapper.selectById(2003L)).thenReturn(appt);

        assertThatThrownBy(() -> checkupService.checkIn(2003L, new CheckInRequest("882016")))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(ErrorCode.APPT_INVALID_TRANSITION));
    }

    @Test
    @DisplayName("P1-06: Normal 4-dimension checkup with suitable=false enters follow-up ledger as PENDING")
    void normalDimensionsUnsuitableStillSetsPendingFollowUp() {
        authenticateAs(2L, "groomer_lin", "林小暖", UserRole.GROOMER, 1L);

        Appointment appt = new Appointment();
        appt.setId(2004L);
        appt.setOrderNo("PC202611300102");
        appt.setOwnerId(4L);
        appt.setPetId(101L);
        appt.setGroomerId(1L);
        appt.setStatus(AppointmentStatus.IN_SERVICE.name());
        appt.setServiceStage(ServiceStage.PRE_CHECK.name());
        appt.setCancelRequestStatus(CancelRequestStatus.NONE.name());
        appt.setAlertTagsSnapshot(Collections.emptyList());

        Pet pet = new Pet();
        pet.setId(101L);
        pet.setOwnerId(4L);
        pet.setName("糯米");

        when(appointmentMapper.selectById(2004L)).thenReturn(appt);
        when(groomingCheckupMapper.selectCount(any())).thenReturn(0L);
        when(petMapper.selectById(101L)).thenReturn(pet);
        when(appointmentMapper.update(eq(null), any())).thenReturn(1);
        when(groomingCheckupMapper.insert(any(GroomingCheckup.class))).thenAnswer(inv -> {
            GroomingCheckup c = inv.getArgument(0);
            c.setId(777L);
            return 1;
        });

        CheckupSubmitRequest req = new CheckupSubmitRequest(
                true,
                CheckupSkinStatus.NORMAL,
                CheckupEarStatus.NORMAL,
                CheckupCoatStatus.NORMAL,
                CheckupMoodStatus.CALM,
                new BigDecimal("4.50"),
                false,
                "宠物刚接种完疫苗 2 天，按规范暂不宜洗浴",
                Collections.emptyList()
        );

        checkupService.submitCheckup(2004L, req);

        ArgumentCaptor<GroomingCheckup> captor = ArgumentCaptor.forClass(GroomingCheckup.class);
        verify(groomingCheckupMapper, times(1)).insert(captor.capture());
        assertThat(captor.getValue().getSuitableForGrooming()).isEqualTo(0);
        assertThat(captor.getValue().getFollowUpStatus()).isEqualTo(FollowUpStatus.PENDING.name());
    }

    @Test
    @DisplayName("P1-07: Changing a health record type from VACCINE to WEIGHT deletes orphan active reminders")
    void changingHealthRecordOutOfReminderTypeDeletesOrphanReminders() {
        authenticateAs(4L, "owner_su", "苏晴", UserRole.OWNER, null);

        Pet pet = new Pet();
        pet.setId(101L);
        pet.setOwnerId(4L);
        pet.setName("糯米");

        HealthRecord existing = new HealthRecord();
        existing.setId(888L);
        existing.setPetId(101L);
        existing.setRecordType(HealthRecordType.VACCINE.name());
        existing.setTitle("误录记录");
        existing.setRecordDate(LocalDate.now());
        existing.setCreatedRole(UserRole.OWNER.name());

        when(petMapper.selectById(101L)).thenReturn(pet);
        when(healthRecordMapper.selectById(888L)).thenReturn(existing);
        when(healthRecordMapper.update(eq(null), any())).thenReturn(1);

        HealthRecordSaveRequest req = new HealthRecordSaveRequest(
                HealthRecordType.WEIGHT,
                "居家称重",
                LocalDate.now(),
                null,
                null,
                null,
                null,
                new BigDecimal("4.80"),
                0,
                null,
                Collections.emptyList()
        );

        healthRecordService.updateHealthRecord(101L, 888L, req);

        verify(healthReminderMapper, times(1)).delete(any());
    }

    @Test
    @DisplayName("P1-10: Failed login after 10-minute lock expires resets fail count to 1 instead of immediate re-lock")
    void failedLoginAfterLockExpiresResetsFailCount() {
        SysUser user = new SysUser();
        user.setId(4L);
        user.setUsername("owner_su");
        user.setPasswordHash(passwordEncoder.encode("PetCare@2026"));
        user.setRole(UserRole.OWNER.name());
        user.setStatus(1);
        user.setLoginFailCount(5);
        user.setLockUntil(LocalDateTime.now().minusMinutes(2)); // lock already expired!
        user.setTokenVersion(1);

        when(sysUserMapper.selectOne(any())).thenReturn(user);

        LoginRequest req = new LoginRequest();
        req.setAccount("owner_su");
        req.setPassword("WrongPwd@1");

        assertThatThrownBy(() -> authService.login(req))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getErrorCode()).isEqualTo(ErrorCode.INVALID_CREDENTIALS);
                });
        verify(sysUserMapper, times(1)).update(eq(null), any());
    }

    @Test
    @DisplayName("P2-08: Owner uploading to admin-only bizType=banner is rejected with FORBIDDEN (20003)")
    void ownerCannotUploadToBannerBizType(@TempDir Path tempDir) {
        authenticateAs(4L, "owner_su", "苏晴", UserRole.OWNER, null);
        FileStorageServiceImpl storage = new FileStorageServiceImpl(tempDir.toString(), 5L);
        byte[] fakeJpeg = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F', 0, 1};
        MockMultipartFile file = new MockMultipartFile("file", "a.jpg", "image/jpeg", fakeJpeg);

        assertThatThrownBy(() -> storage.storeImage(file, "banner"))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(ErrorCode.FORBIDDEN));
    }

    @Test
    @DisplayName("P2-09: Stale refresh token with older token_version is rejected after password change or logout")
    void staleTokenVersionRejectedOnRefresh() {
        SysUser user = new SysUser();
        user.setId(4L);
        user.setUsername("owner_su");
        user.setRole(UserRole.OWNER.name());
        user.setStatus(1);
        user.setTokenVersion(2); // incremented after logout/password change

        String oldRefreshToken = jwtUtils.generateRefreshToken(4L, "owner_su", "OWNER", 1);
        when(sysUserMapper.selectById(4L)).thenReturn(user);

        RefreshTokenRequest req = new RefreshTokenRequest();
        req.setRefreshToken(oldRefreshToken);

        assertThatThrownBy(() -> authService.refresh(req))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(ErrorCode.REFRESH_TOKEN_INVALID));
    }

    @Test
    @DisplayName("P2-12: OperationLogAspect masks password containing escaped quotes without leaking tail characters")
    void operationLogMasksPasswordContainingEscapedQuotes() throws Throwable {
        authenticateAs(1L, "admin", "店长小悦", UserRole.ADMIN, null);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/admin/users/4/reset-password");
        request.setRemoteAddr("127.0.0.1");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        OperationLogAspect aspect = new OperationLogAspect(operationLogMapper, new ObjectMapper());
        ProceedingJoinPoint pjp = mock(ProceedingJoinPoint.class);
        when(pjp.getArgs()).thenReturn(new Object[]{
                Map.of("newPassword", "Abc\"DefSecretTail999", "reason", "客户遗忘密码")
        });
        when(pjp.proceed()).thenReturn("ok");

        AuditLog auditLog = mock(AuditLog.class);
        when(auditLog.module()).thenReturn("USER");
        when(auditLog.action()).thenReturn("重置用户密码");

        aspect.around(pjp, auditLog);

        ArgumentCaptor<SysOperationLog> captor = ArgumentCaptor.forClass(SysOperationLog.class);
        verify(operationLogMapper, times(1)).insert(captor.capture());
        String summary = captor.getValue().getRequestSummary();
        assertThat(summary).doesNotContain("Abc");
        assertThat(summary).doesNotContain("DefSecretTail999");
        assertThat(summary).contains("\"newPassword\":\"***\"");
        assertThat(summary).contains("客户遗忘密码");
    }
}
