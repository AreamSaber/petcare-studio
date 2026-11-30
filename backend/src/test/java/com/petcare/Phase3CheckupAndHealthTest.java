package com.petcare;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.petcare.common.api.ErrorCode;
import com.petcare.common.enums.AppointmentStatus;
import com.petcare.common.enums.CheckupCoatStatus;
import com.petcare.common.enums.CheckupEarStatus;
import com.petcare.common.enums.CheckupMoodStatus;
import com.petcare.common.enums.CheckupSkinStatus;
import com.petcare.common.enums.FollowUpStatus;
import com.petcare.common.enums.HealthRecordType;
import com.petcare.common.enums.NotificationCategory;
import com.petcare.common.enums.ReminderStatus;
import com.petcare.common.enums.ServiceStage;
import com.petcare.common.enums.UserRole;
import com.petcare.common.exception.BusinessException;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.CheckupSubmitRequest;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.CheckupSubmitVO;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.StageAdvanceRequest;
import com.petcare.dto.health.HealthDtos.HealthRecordSaveRequest;
import com.petcare.dto.health.HealthDtos.HealthRecordVO;
import com.petcare.dto.ops.ReviewAndAdminDtos.CreateReviewRequest;
import com.petcare.dto.ops.ReviewAndAdminDtos.DailyTrendItem;
import com.petcare.dto.ops.ReviewAndAdminDtos.DashboardOverviewVO;
import com.petcare.dto.ops.ReviewAndAdminDtos.UserStatusRequest;
import com.petcare.entity.Appointment;
import com.petcare.entity.AppointmentItem;
import com.petcare.entity.AppointmentReview;
import com.petcare.entity.AppointmentStageLog;
import com.petcare.entity.GroomerProfile;
import com.petcare.entity.GroomingCheckup;
import com.petcare.entity.HealthRecord;
import com.petcare.entity.HealthReminder;
import com.petcare.entity.HealthReminderRule;
import com.petcare.entity.Pet;
import com.petcare.entity.PetAlertTag;
import com.petcare.entity.SysBannerNotice;
import com.petcare.entity.SysOperationLog;
import com.petcare.entity.SysUser;
import com.petcare.mapper.AppointmentItemMapper;
import com.petcare.mapper.AppointmentMapper;
import com.petcare.mapper.AppointmentReviewMapper;
import com.petcare.mapper.AppointmentStageLogMapper;
import com.petcare.mapper.DashboardMapper;
import com.petcare.mapper.GroomerProfileMapper;
import com.petcare.mapper.GroomingCheckupMapper;
import com.petcare.mapper.HealthRecordMapper;
import com.petcare.mapper.HealthReminderMapper;
import com.petcare.mapper.HealthReminderRuleMapper;
import com.petcare.mapper.PetAlertTagMapper;
import com.petcare.mapper.PetMapper;
import com.petcare.mapper.SysBannerNoticeMapper;
import com.petcare.mapper.SysOperationLogMapper;
import com.petcare.mapper.SysUserMapper;
import com.petcare.security.LoginUser;
import com.petcare.service.NotificationService;
import com.petcare.service.impl.GroomingCheckupServiceImpl;
import com.petcare.service.impl.HealthRecordServiceImpl;
import com.petcare.service.impl.ReviewAndAdminServiceImpl;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class Phase3CheckupAndHealthTest {

    @Mock
    private AppointmentMapper appointmentMapper;
    @Mock
    private AppointmentItemMapper appointmentItemMapper;
    @Mock
    private AppointmentStageLogMapper appointmentStageLogMapper;
    @Mock
    private GroomingCheckupMapper groomingCheckupMapper;
    @Mock
    private HealthRecordMapper healthRecordMapper;
    @Mock
    private HealthReminderMapper healthReminderMapper;
    @Mock
    private HealthReminderRuleMapper healthReminderRuleMapper;
    @Mock
    private PetMapper petMapper;
    @Mock
    private PetAlertTagMapper petAlertTagMapper;
    @Mock
    private GroomerProfileMapper groomerProfileMapper;
    @Mock
    private SysUserMapper sysUserMapper;
    @Mock
    private NotificationService notificationService;

    @Mock
    private AppointmentReviewMapper appointmentReviewMapper;
    @Mock
    private SysBannerNoticeMapper sysBannerNoticeMapper;
    @Mock
    private SysOperationLogMapper sysOperationLogMapper;
    @Mock
    private DashboardMapper dashboardMapper;
    @Mock
    private PasswordEncoder passwordEncoder;

    private GroomingCheckupServiceImpl checkupService;
    private HealthRecordServiceImpl healthRecordService;
    private ReviewAndAdminServiceImpl reviewAndAdminService;

    @BeforeAll
    static void initMyBatisPlusLambdaCache() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, Appointment.class);
        TableInfoHelper.initTableInfo(assistant, AppointmentItem.class);
        TableInfoHelper.initTableInfo(assistant, AppointmentStageLog.class);
        TableInfoHelper.initTableInfo(assistant, AppointmentReview.class);
        TableInfoHelper.initTableInfo(assistant, GroomingCheckup.class);
        TableInfoHelper.initTableInfo(assistant, GroomerProfile.class);
        TableInfoHelper.initTableInfo(assistant, Pet.class);
        TableInfoHelper.initTableInfo(assistant, PetAlertTag.class);
        TableInfoHelper.initTableInfo(assistant, SysUser.class);
        TableInfoHelper.initTableInfo(assistant, HealthRecord.class);
        TableInfoHelper.initTableInfo(assistant, HealthReminder.class);
        TableInfoHelper.initTableInfo(assistant, HealthReminderRule.class);
        TableInfoHelper.initTableInfo(assistant, SysBannerNotice.class);
        TableInfoHelper.initTableInfo(assistant, SysOperationLog.class);
    }

    @BeforeEach
    void setUp() {
        checkupService = new GroomingCheckupServiceImpl(
                appointmentMapper,
                appointmentItemMapper,
                appointmentStageLogMapper,
                groomingCheckupMapper,
                healthRecordMapper,
                petMapper,
                petAlertTagMapper,
                groomerProfileMapper,
                sysUserMapper,
                notificationService
        );
        healthRecordService = new HealthRecordServiceImpl(
                petMapper,
                appointmentMapper,
                healthRecordMapper,
                healthReminderMapper,
                healthReminderRuleMapper,
                notificationService
        );
        reviewAndAdminService = new ReviewAndAdminServiceImpl(
                appointmentMapper,
                appointmentReviewMapper,
                groomerProfileMapper,
                petMapper,
                sysUserMapper,
                sysBannerNoticeMapper,
                sysOperationLogMapper,
                dashboardMapper,
                passwordEncoder
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    // ==================== GroomingCheckupServiceImpl Tests ====================

    @Test
    @DisplayName("G3-A4: submitCheckup with alertConfirmed=false throws CHECKUP_ALERT_UNCONFIRMED (50001) and writes nothing")
    void submitCheckupUnconfirmedAlertThrows50001() {
        authenticateAs(2L, "groomer_lin", "林小暖", UserRole.GROOMER, 1L);

        Appointment appt = buildInServiceAppointment(5001L, 4L, 101L, 1L, ServiceStage.PRE_CHECK);
        when(appointmentMapper.selectById(5001L)).thenReturn(appt);
        when(groomingCheckupMapper.selectCount(any())).thenReturn(0L);

        CheckupSubmitRequest request = new CheckupSubmitRequest(
                false,
                CheckupSkinStatus.NORMAL,
                CheckupEarStatus.NORMAL,
                CheckupCoatStatus.NORMAL,
                CheckupMoodStatus.CALM,
                new BigDecimal("4.60"),
                true,
                null,
                Collections.emptyList()
        );

        assertBusinessError(
                () -> checkupService.submitCheckup(5001L, request),
                ErrorCode.CHECKUP_ALERT_UNCONFIRMED, 50001, HttpStatus.BAD_REQUEST
        );

        verify(groomingCheckupMapper, never()).insert(any(GroomingCheckup.class));
        verify(healthRecordMapper, never()).insert(any(HealthRecord.class));
        verify(petMapper, never()).update(any(), any());
        verify(notificationService, never()).send(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("G3-A4: submitCheckup with REDNESS + weight 4.75 + suitable=true syncs checkup, 2 health records, pet weight, WASHING stage, and HEALTH_ALERT notifications")
    void submitCheckupAbnormalWithWeightSyncsAllTablesAndAlerts() {
        authenticateAs(2L, "groomer_lin", "林小暖", UserRole.GROOMER, 1L);

        Appointment appt = buildInServiceAppointment(5002L, 4L, 101L, 1L, ServiceStage.PRE_CHECK);
        when(appointmentMapper.selectById(5002L)).thenReturn(appt);
        when(groomingCheckupMapper.selectCount(any())).thenReturn(0L);
        when(groomingCheckupMapper.insert(any(GroomingCheckup.class))).thenAnswer(inv -> {
            GroomingCheckup c = inv.getArgument(0);
            c.setId(9001L);
            return 1;
        });

        AtomicLong hrSeq = new AtomicLong(7001L);
        when(healthRecordMapper.insert(any(HealthRecord.class))).thenAnswer(inv -> {
            HealthRecord r = inv.getArgument(0);
            r.setId(hrSeq.getAndIncrement());
            return 1;
        });

        Pet pet = buildPet(101L, 4L, "糯米");
        when(petMapper.selectById(101L)).thenReturn(pet);

        CheckupSubmitRequest request = new CheckupSubmitRequest(
                true,
                CheckupSkinStatus.REDNESS,
                CheckupEarStatus.NORMAL,
                CheckupCoatStatus.NORMAL,
                CheckupMoodStatus.CALM,
                new BigDecimal("4.75"),
                true,
                "腹部皮肤轻微泛红，采用温和无香洗浴并持续观察",
                List.of("/uploads/checkup/redness.jpg")
        );

        CheckupSubmitVO vo = checkupService.submitCheckup(5002L, request);

        assertThat(vo.checkupId()).isEqualTo(9001L);
        assertThat(vo.appointmentId()).isEqualTo(5002L);
        assertThat(vo.hasAbnormality()).isTrue();
        assertThat(vo.syncedHealthRecordId()).isEqualTo(7001L);
        assertThat(vo.syncedWeightRecordId()).isEqualTo(7002L);
        assertThat(vo.nextServiceStage()).isEqualTo(ServiceStage.WASHING.name());
        assertThat(vo.alertDispatched()).isTrue();

        // 1. Verify GroomingCheckup persisted with hasAbnormality=1, followUpStatus=PENDING
        ArgumentCaptor<GroomingCheckup> checkupCaptor = ArgumentCaptor.forClass(GroomingCheckup.class);
        verify(groomingCheckupMapper, times(1)).insert(checkupCaptor.capture());
        GroomingCheckup savedCheckup = checkupCaptor.getValue();
        assertThat(savedCheckup.getAlertConfirmed()).isEqualTo(1);
        assertThat(savedCheckup.getSkinStatus()).isEqualTo(CheckupSkinStatus.REDNESS.name());
        assertThat(savedCheckup.getWeightKg()).isEqualByComparingTo("4.75");
        assertThat(savedCheckup.getHasAbnormality()).isEqualTo(1);
        assertThat(savedCheckup.getSuitableForGrooming()).isEqualTo(1);
        assertThat(savedCheckup.getFollowUpStatus()).isEqualTo(FollowUpStatus.PENDING.name());

        // 2. Verify BOTH HealthRecord(GROOMING_CHECK) and HealthRecord(WEIGHT) inserted with sourceCheckupId=9001
        ArgumentCaptor<HealthRecord> hrCaptor = ArgumentCaptor.forClass(HealthRecord.class);
        verify(healthRecordMapper, times(2)).insert(hrCaptor.capture());
        List<HealthRecord> insertedRecords = hrCaptor.getAllValues();

        HealthRecord checkupRecord = insertedRecords.get(0);
        assertThat(checkupRecord.getRecordType()).isEqualTo(HealthRecordType.GROOMING_CHECK.name());
        assertThat(checkupRecord.getSourceCheckupId()).isEqualTo(9001L);
        assertThat(checkupRecord.getIsAbnormal()).isEqualTo(1);
        assertThat(checkupRecord.getWeightKg()).isEqualByComparingTo("4.75");

        HealthRecord weightRecord = insertedRecords.get(1);
        assertThat(weightRecord.getRecordType()).isEqualTo(HealthRecordType.WEIGHT.name());
        assertThat(weightRecord.getSourceCheckupId()).isEqualTo(9001L);
        assertThat(weightRecord.getWeightKg()).isEqualByComparingTo("4.75");

        // 3. Verify Pet.weight_kg updated
        verify(petMapper, times(1)).update(eq(null), any());

        // 4. Verify appointment advanced to WASHING and stage log recorded
        verify(appointmentMapper, times(1)).update(eq(null), any());
        ArgumentCaptor<AppointmentStageLog> logCaptor = ArgumentCaptor.forClass(AppointmentStageLog.class);
        verify(appointmentStageLogMapper, times(1)).insert(logCaptor.capture());
        assertThat(logCaptor.getValue().getFromStage()).isEqualTo(ServiceStage.PRE_CHECK.name());
        assertThat(logCaptor.getValue().getToStage()).isEqualTo(ServiceStage.WASHING.name());

        // 5. Verify HEALTH_ALERT dispatched to owner + all admins
        verify(notificationService, times(1)).send(
                eq(4L), eq(NotificationCategory.HEALTH_ALERT), any(), any(),
                eq("CHECKUP"), eq(9001L), eq("CHECKUP:9001:OWNER")
        );
        verify(notificationService, times(1)).sendToAllAdmins(
                eq(NotificationCategory.HEALTH_ALERT), any(), any(),
                eq("CHECKUP"), eq(9001L), eq("CHECKUP:9001")
        );
    }

    @Test
    @DisplayName("G3-B1: advanceStage blocks PRE_CHECK->WASHING without checkup (50001), unsuitable checkup (50002), and illegal jump WASHING->READY_PICKUP (40903)")
    void advanceStageEnforcesCheckupSafetyGuardAndUnidirectionalTransitions() {
        authenticateAs(2L, "groomer_lin", "林小暖", UserRole.GROOMER, 1L);

        // Case 1: Skipping PRE_CHECK -> WASHING without checkup -> 50001
        Appointment preCheckNoCheckup = buildInServiceAppointment(5010L, 4L, 101L, 1L, ServiceStage.PRE_CHECK);
        when(appointmentMapper.selectById(5010L)).thenReturn(preCheckNoCheckup);
        when(groomingCheckupMapper.selectOne(any())).thenReturn(null);

        assertBusinessError(
                () -> checkupService.advanceStage(5010L, new StageAdvanceRequest(ServiceStage.WASHING, null, null)),
                ErrorCode.CHECKUP_ALERT_UNCONFIRMED, 50001, HttpStatus.BAD_REQUEST
        );

        // Case 2: PRE_CHECK -> WASHING when suitableForGrooming == 0 -> 50002
        Appointment preCheckUnsuitable = buildInServiceAppointment(5011L, 4L, 101L, 1L, ServiceStage.PRE_CHECK);
        GroomingCheckup unsuitableCheckup = new GroomingCheckup();
        unsuitableCheckup.setId(9011L);
        unsuitableCheckup.setAppointmentId(5011L);
        unsuitableCheckup.setAlertConfirmed(1);
        unsuitableCheckup.setSuitableForGrooming(0);
        when(appointmentMapper.selectById(5011L)).thenReturn(preCheckUnsuitable);
        when(groomingCheckupMapper.selectOne(any())).thenReturn(unsuitableCheckup);

        assertBusinessError(
                () -> checkupService.advanceStage(5011L, new StageAdvanceRequest(ServiceStage.WASHING, null, null)),
                ErrorCode.CHECKUP_UNSUITABLE_FOR_WASH, 50002, HttpStatus.CONFLICT
        );

        // Case 3: Illegal stage jump WASHING -> READY_PICKUP -> 40903
        Appointment washingAppt = buildInServiceAppointment(5012L, 4L, 101L, 1L, ServiceStage.WASHING);
        when(appointmentMapper.selectById(5012L)).thenReturn(washingAppt);

        assertBusinessError(
                () -> checkupService.advanceStage(5012L, new StageAdvanceRequest(ServiceStage.READY_PICKUP, null, null)),
                ErrorCode.APPT_INVALID_TRANSITION, 40903, HttpStatus.CONFLICT
        );

        verify(appointmentMapper, never()).update(any(), any());
    }

    // ==================== HealthRecordServiceImpl Tests ====================

    @Test
    @DisplayName("G3-B2: OWNER updating or deleting a checkup-synced HealthRecord throws HEALTH_RECORD_READONLY (50003); ADMIN is allowed")
    void checkupSyncedHealthRecordReadonlyForOwnerButMutableByAdmin() {
        Pet pet = buildPet(101L, 4L, "糯米");
        HealthRecord syncedRecord = new HealthRecord();
        syncedRecord.setId(807L);
        syncedRecord.setPetId(101L);
        syncedRecord.setRecordType(HealthRecordType.GROOMING_CHECK.name());
        syncedRecord.setTitle("门店洗护健康初检");
        syncedRecord.setRecordDate(LocalDate.now());
        syncedRecord.setSourceCheckupId(501L);

        when(petMapper.selectById(101L)).thenReturn(pet);
        when(healthRecordMapper.selectById(807L)).thenReturn(syncedRecord);

        HealthRecordSaveRequest updateReq = new HealthRecordSaveRequest(
                HealthRecordType.GROOMING_CHECK,
                "修改后的初检标题",
                LocalDate.now(),
                null,
                null,
                "宠悦家 PetCare Studio",
                null,
                new BigDecimal("4.55"),
                1,
                "管理员补充复查说明",
                Collections.emptyList()
        );

        // OWNER blocked from both update and delete -> 50003 (HTTP 403)
        authenticateAs(4L, "owner_su", "苏晴", UserRole.OWNER, null);
        assertBusinessError(
                () -> healthRecordService.updateHealthRecord(101L, 807L, updateReq),
                ErrorCode.HEALTH_RECORD_READONLY, 50003, HttpStatus.FORBIDDEN
        );
        assertBusinessError(
                () -> healthRecordService.deleteHealthRecord(101L, 807L),
                ErrorCode.HEALTH_RECORD_READONLY, 50003, HttpStatus.FORBIDDEN
        );
        verify(healthRecordMapper, never()).updateById(any(HealthRecord.class));
        verify(healthRecordMapper, never()).deleteById(any(Long.class));

        // ADMIN allowed to update and delete
        authenticateAs(1L, "admin", "店长小悦", UserRole.ADMIN, null);
        HealthRecordVO updatedVo = healthRecordService.updateHealthRecord(101L, 807L, updateReq);
        assertThat(updatedVo.title()).isEqualTo("修改后的初检标题");
        assertThat(updatedVo.readonlyForOwner()).isTrue();
        verify(healthRecordMapper, times(1)).updateById(any(HealthRecord.class));

        healthRecordService.deleteHealthRecord(101L, 807L);
        verify(healthRecordMapper, times(1)).deleteById(807L);
    }

    @Test
    @DisplayName("T3.3 HealthRecord: Creating VACCINE record with ruleId auto-calculates nextDueDate, closes matching-rule old reminders only, and schedules new reminder")
    void createVaccineWithRuleAutoCalculatesNextDueDateAndClosesOldReminders() {
        authenticateAs(4L, "owner_su", "苏晴", UserRole.OWNER, null);

        Pet pet = buildPet(101L, 4L, "糯米");
        HealthReminderRule rule = new HealthReminderRule();
        rule.setId(1L);
        rule.setSpecies("DOG");
        rule.setRecordType(HealthRecordType.VACCINE.name());
        rule.setItemName("犬六联/八联核心疫苗");
        rule.setIntervalDays(365);
        rule.setAdvanceDays(7);
        rule.setEnabled(1);

        HealthReminder oldSameRule = new HealthReminder();
        oldSameRule.setId(901L);
        oldSameRule.setPetId(101L);
        oldSameRule.setRuleId(1L);
        oldSameRule.setRecordType(HealthRecordType.VACCINE.name());
        oldSameRule.setTitle("糯米 - 犬六联/八联核心疫苗");
        oldSameRule.setStatus(ReminderStatus.DUE_SOON.name());

        HealthReminder oldOtherRule = new HealthReminder();
        oldOtherRule.setId(902L);
        oldOtherRule.setPetId(101L);
        oldOtherRule.setRuleId(2L);
        oldOtherRule.setRecordType(HealthRecordType.VACCINE.name());
        oldOtherRule.setTitle("糯米 - 狂犬病疫苗");
        oldOtherRule.setStatus(ReminderStatus.DUE_SOON.name());

        when(petMapper.selectById(101L)).thenReturn(pet);
        when(healthReminderRuleMapper.selectById(1L)).thenReturn(rule);
        when(healthReminderMapper.selectList(any())).thenReturn(List.of(oldSameRule, oldOtherRule));
        when(healthRecordMapper.insert(any(HealthRecord.class))).thenAnswer(inv -> {
            HealthRecord r = inv.getArgument(0);
            r.setId(850L);
            return 1;
        });
        when(healthRecordMapper.selectById(850L)).thenReturn(null);

        LocalDate recordDate = LocalDate.now();
        HealthRecordSaveRequest req = new HealthRecordSaveRequest(
                HealthRecordType.VACCINE,
                "犬八联年度加强针",
                recordDate,
                null, // let ruleId calculate nextDueDate
                1L,
                "瑞鹏宠物医院",
                "卫佳捌",
                null,
                0,
                "留观正常",
                Collections.emptyList()
        );

        HealthRecordVO created = healthRecordService.createHealthRecord(101L, req);

        LocalDate expectedDueDate = recordDate.plusDays(365);
        assertThat(created.nextDueDate()).isEqualTo(expectedDueDate);

        // Old active VACCINE reminder matching ruleId=1 closed to DONE via update(...)
        verify(healthReminderMapper, times(1)).update(eq(null), any());

        // New UPCOMING reminder inserted with rule's advanceDays and auto-computed dueDate
        ArgumentCaptor<HealthReminder> reminderCaptor = ArgumentCaptor.forClass(HealthReminder.class);
        verify(healthReminderMapper, times(1)).insert(reminderCaptor.capture());
        HealthReminder newReminder = reminderCaptor.getValue();
        assertThat(newReminder.getPetId()).isEqualTo(101L);
        assertThat(newReminder.getOwnerId()).isEqualTo(4L);
        assertThat(newReminder.getSourceRecordId()).isEqualTo(850L);
        assertThat(newReminder.getRuleId()).isEqualTo(1L);
        assertThat(newReminder.getRecordType()).isEqualTo(HealthRecordType.VACCINE.name());
        assertThat(newReminder.getDueDate()).isEqualTo(expectedDueDate);
        assertThat(newReminder.getAdvanceDays()).isEqualTo(7);
        assertThat(newReminder.getStatus()).isEqualTo(ReminderStatus.UPCOMING.name());
    }

    // ==================== ReviewAndAdminServiceImpl Tests ====================

    @Test
    @DisplayName("T3.4 Review: Duplicate review on already-reviewed completed order throws REVIEW_ALREADY_SUBMITTED (50004)")
    void duplicateReviewThrows50004() {
        authenticateAs(4L, "owner_su", "苏晴", UserRole.OWNER, null);

        Appointment completedReviewed = new Appointment();
        completedReviewed.setId(1001L);
        completedReviewed.setOwnerId(4L);
        completedReviewed.setGroomerId(1L);
        completedReviewed.setStatus(AppointmentStatus.COMPLETED.name());
        completedReviewed.setReviewed(1);

        when(appointmentMapper.selectById(1001L)).thenReturn(completedReviewed);
        when(appointmentReviewMapper.selectCount(any())).thenReturn(1L);

        CreateReviewRequest req = new CreateReviewRequest(5, 5, List.of("初检细致"), "很满意", Collections.emptyList());

        assertBusinessError(
                () -> reviewAndAdminService.submitReview(1001L, req),
                ErrorCode.REVIEW_ALREADY_SUBMITTED, 50004, HttpStatus.CONFLICT
        );
        verify(appointmentReviewMapper, never()).insert(any(AppointmentReview.class));
    }

    @Test
    @DisplayName("G3-B3 Dashboard: 14-day trend strictly returns length 14 with missing dates zero-filled")
    void dashboardOverviewReturnsExact14DayZeroFilledTrend() {
        LocalDate today = LocalDate.now();
        LocalDate threeDaysAgo = today.minusDays(3);

        when(dashboardMapper.countTodayAppointments(today)).thenReturn(4L);
        when(dashboardMapper.countTodayCompleted(today)).thenReturn(2L);
        when(dashboardMapper.sumTodayRevenue(today)).thenReturn(new BigDecimal("304.00"));
        when(dashboardMapper.countPendingAbnormalCheckups()).thenReturn(1L);
        when(dashboardMapper.countOverdueHealthPets(today)).thenReturn(1L);

        DashboardMapper.DailyTrendRow rowToday = new DashboardMapper.DailyTrendRow();
        rowToday.setStatDate(today);
        rowToday.setAppointmentCount(4L);
        rowToday.setRevenue(new BigDecimal("304.00"));

        DashboardMapper.DailyTrendRow row3DaysAgo = new DashboardMapper.DailyTrendRow();
        row3DaysAgo.setStatDate(threeDaysAgo);
        row3DaysAgo.setAppointmentCount(2L);
        row3DaysAgo.setRevenue(new BigDecimal("216.5"));

        when(dashboardMapper.selectDailyTrends(today.minusDays(13), today))
                .thenReturn(List.of(row3DaysAgo, rowToday));
        when(dashboardMapper.selectTopServices(any(), any(), eq(6))).thenReturn(Collections.emptyList());
        when(dashboardMapper.selectGroomerWorkloads(any(), any())).thenReturn(Collections.emptyList());
        when(dashboardMapper.selectStatusDistribution()).thenReturn(Collections.emptyList());
        when(dashboardMapper.selectRecentAbnormalCheckups(10)).thenReturn(Collections.emptyList());

        DashboardOverviewVO overview = reviewAndAdminService.getDashboardOverview();

        assertThat(overview.dailyTrends()).hasSize(14);
        assertThat(overview.dailyTrends().get(0).date()).isEqualTo(today.minusDays(13));
        assertThat(overview.dailyTrends().get(13).date()).isEqualTo(today);

        for (int i = 0; i < 14; i++) {
            DailyTrendItem item = overview.dailyTrends().get(i);
            LocalDate expectedDate = today.minusDays(13 - i);
            assertThat(item.date()).isEqualTo(expectedDate);
            if (expectedDate.equals(today)) {
                assertThat(item.appointmentCount()).isEqualTo(4L);
                assertThat(item.revenue()).isEqualByComparingTo("304.00");
            } else if (expectedDate.equals(threeDaysAgo)) {
                assertThat(item.appointmentCount()).isEqualTo(2L);
                assertThat(item.revenue()).isEqualByComparingTo("216.50");
            } else {
                assertThat(item.appointmentCount()).isZero();
                assertThat(item.revenue()).isEqualByComparingTo("0.00");
            }
        }
    }

    @Test
    @DisplayName("T3.4 Admin User: Admin attempting to disable their own account throws VALIDATION_ERROR (10001)")
    void adminCannotDisableOwnAccount() {
        authenticateAs(1L, "admin", "店长小悦", UserRole.ADMIN, null);

        SysUser adminUser = new SysUser();
        adminUser.setId(1L);
        adminUser.setUsername("admin");
        adminUser.setRole(UserRole.ADMIN.name());
        adminUser.setStatus(1);
        when(sysUserMapper.selectById(1L)).thenReturn(adminUser);

        assertBusinessError(
                () -> reviewAndAdminService.updateUserStatus(1L, new UserStatusRequest(0)),
                ErrorCode.VALIDATION_ERROR, 10001, HttpStatus.BAD_REQUEST
        );
        verify(sysUserMapper, never()).update(any(), any());
    }

    // ==================== Helpers ====================

    private void authenticateAs(Long userId, String username, String nickname, UserRole role, Long groomerId) {
        LoginUser principal = new LoginUser(userId, username, nickname, role.name(), groomerId);
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                principal, null, List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))
        );
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private void assertBusinessError(Runnable action, ErrorCode expected, int expectedCode, HttpStatus expectedStatus) {
        assertThatThrownBy(action::run)
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getErrorCode()).isEqualTo(expected);
                    assertThat(be.getErrorCode().getCode()).isEqualTo(expectedCode);
                    assertThat(be.getErrorCode().getHttpStatus()).isEqualTo(expectedStatus);
                });
    }

    private Appointment buildInServiceAppointment(Long id, Long ownerId, Long petId, Long groomerId, ServiceStage stage) {
        Appointment a = new Appointment();
        a.setId(id);
        a.setOrderNo("PC2026113000" + id);
        a.setOwnerId(ownerId);
        a.setPetId(petId);
        a.setGroomerId(groomerId);
        a.setAppointmentDate(LocalDate.now());
        a.setStartTime(LocalTime.of(10, 0));
        a.setEndTime(LocalTime.of(11, 0));
        a.setTotalDurationMinutes(60);
        a.setStatus(AppointmentStatus.IN_SERVICE.name());
        a.setServiceStage(stage.name());
        return a;
    }

    private Pet buildPet(Long id, Long ownerId, String name) {
        Pet p = new Pet();
        p.setId(id);
        p.setOwnerId(ownerId);
        p.setName(name);
        p.setSpecies("DOG");
        p.setWeightKg(new BigDecimal("4.50"));
        return p;
    }
}
