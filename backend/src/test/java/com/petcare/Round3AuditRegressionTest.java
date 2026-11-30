package com.petcare;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.petcare.common.api.PageResult;
import com.petcare.common.enums.AppointmentStatus;
import com.petcare.common.enums.HealthRecordType;
import com.petcare.common.enums.ReminderStatus;
import com.petcare.common.enums.ServiceStage;
import com.petcare.common.enums.UserRole;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.GroomerDashboardVO;
import com.petcare.dto.health.HealthDtos.HealthRecordSaveRequest;
import com.petcare.dto.health.HealthDtos.HealthRecordVO;
import com.petcare.entity.Appointment;
import com.petcare.entity.GroomerProfile;
import com.petcare.entity.HealthRecord;
import com.petcare.entity.HealthReminder;
import com.petcare.entity.HealthReminderRule;
import com.petcare.entity.Pet;
import com.petcare.entity.SysUser;
import com.petcare.mapper.AppointmentItemMapper;
import com.petcare.mapper.AppointmentMapper;
import com.petcare.mapper.AppointmentStageLogMapper;
import com.petcare.mapper.GroomerProfileMapper;
import com.petcare.mapper.GroomingCheckupMapper;
import com.petcare.mapper.HealthRecordMapper;
import com.petcare.mapper.HealthReminderMapper;
import com.petcare.mapper.HealthReminderRuleMapper;
import com.petcare.mapper.PetAlertTagMapper;
import com.petcare.mapper.PetMapper;
import com.petcare.mapper.SysUserMapper;
import com.petcare.security.LoginUser;
import com.petcare.service.NotificationService;
import com.petcare.service.impl.GroomingCheckupServiceImpl;
import com.petcare.service.impl.HealthRecordServiceImpl;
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
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class Round3AuditRegressionTest {

    @Mock private PetMapper petMapper;
    @Mock private AppointmentMapper appointmentMapper;
    @Mock private AppointmentItemMapper appointmentItemMapper;
    @Mock private AppointmentStageLogMapper appointmentStageLogMapper;
    @Mock private GroomingCheckupMapper groomingCheckupMapper;
    @Mock private PetAlertTagMapper petAlertTagMapper;
    @Mock private GroomerProfileMapper groomerProfileMapper;
    @Mock private SysUserMapper sysUserMapper;
    @Mock private HealthRecordMapper healthRecordMapper;
    @Mock private HealthReminderMapper healthReminderMapper;
    @Mock private HealthReminderRuleMapper healthReminderRuleMapper;
    @Mock private NotificationService notificationService;

    private HealthRecordServiceImpl healthRecordService;
    private GroomingCheckupServiceImpl checkupService;

    @BeforeAll
    static void initMyBatisPlusTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, Appointment.class);
        TableInfoHelper.initTableInfo(assistant, GroomerProfile.class);
        TableInfoHelper.initTableInfo(assistant, HealthRecord.class);
        TableInfoHelper.initTableInfo(assistant, HealthReminder.class);
        TableInfoHelper.initTableInfo(assistant, HealthReminderRule.class);
        TableInfoHelper.initTableInfo(assistant, Pet.class);
    }

    @BeforeEach
    void setUp() {
        healthRecordService = new HealthRecordServiceImpl(
                petMapper, appointmentMapper, healthRecordMapper,
                healthReminderMapper, healthReminderRuleMapper, notificationService);

        checkupService = new GroomingCheckupServiceImpl(
                appointmentMapper, appointmentItemMapper, appointmentStageLogMapper,
                groomingCheckupMapper, healthRecordMapper, petMapper,
                petAlertTagMapper, groomerProfileMapper, sysUserMapper, notificationService);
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
    @DisplayName("R3-P1-1: getHealthTimeline returns linked ruleId so edit flow preserves rule binding and advanceDays")
    void timelineReturnsLinkedRuleIdAndUpdatePreservesIt() {
        authenticateAs(4L, "owner_su", "苏晴", UserRole.OWNER, null);

        Pet pet = new Pet();
        pet.setId(101L);
        pet.setOwnerId(4L);
        pet.setName("糯米");
        pet.setSpecies("DOG");

        HealthRecord rec = new HealthRecord();
        rec.setId(808L);
        rec.setPetId(101L);
        rec.setRecordType(HealthRecordType.DEWORM_EXTERNAL.name());
        rec.setTitle("大宠爱体外驱虫");
        rec.setRecordDate(LocalDate.now().minusDays(28));
        rec.setNextDueDate(LocalDate.now().plusDays(2));

        Page<HealthRecord> page = new Page<>(1, 10);
        page.setRecords(List.of(rec));
        page.setTotal(1);

        HealthReminder linked = new HealthReminder();
        linked.setId(1L);
        linked.setSourceRecordId(808L);
        linked.setRuleId(5L);
        linked.setAdvanceDays(3);
        linked.setStatus(ReminderStatus.DUE_SOON.name());

        when(petMapper.selectById(101L)).thenReturn(pet);
        when(healthRecordMapper.selectPage(any(), any())).thenReturn(page);
        when(healthReminderMapper.selectList(any())).thenReturn(List.of(linked));

        PageResult<HealthRecordVO> timeline = healthRecordService.getHealthTimeline(101L, null, 1, 10);

        assertThat(timeline.getRecords()).hasSize(1);
        assertThat(timeline.getRecords().get(0).ruleId()).isEqualTo(5L);
    }

    @Test
    @DisplayName("R3-P1-2: Backfilling an older historical vaccine record skips creating ghost OVERDUE reminder")
    void historicalBackfillDoesNotCreateGhostOverdueReminder() {
        authenticateAs(4L, "owner_su", "苏晴", UserRole.OWNER, null);

        Pet pet = new Pet();
        pet.setId(101L);
        pet.setOwnerId(4L);
        pet.setName("糯米");
        pet.setSpecies("DOG");

        HealthReminderRule rule = new HealthReminderRule();
        rule.setId(1L);
        rule.setSpecies("DOG");
        rule.setRecordType(HealthRecordType.VACCINE.name());
        rule.setItemName("犬六联核心疫苗");
        rule.setIntervalDays(365);
        rule.setAdvanceDays(7);
        rule.setEnabled(1);

        HealthRecord newerSource = new HealthRecord();
        newerSource.setId(850L);
        newerSource.setPetId(101L);
        newerSource.setRecordType(HealthRecordType.VACCINE.name());
        newerSource.setRecordDate(LocalDate.now().minusDays(10));

        HealthReminder newerReminder = new HealthReminder();
        newerReminder.setId(50L);
        newerReminder.setPetId(101L);
        newerReminder.setSourceRecordId(850L);
        newerReminder.setRuleId(1L);
        newerReminder.setRecordType(HealthRecordType.VACCINE.name());
        newerReminder.setStatus(ReminderStatus.UPCOMING.name());

        when(petMapper.selectById(101L)).thenReturn(pet);
        when(healthReminderRuleMapper.selectById(1L)).thenReturn(rule);
        when(healthRecordMapper.insert(any(HealthRecord.class))).thenAnswer(inv -> {
            HealthRecord r = inv.getArgument(0);
            r.setId(851L);
            return 1;
        });
        when(healthReminderMapper.selectList(any())).thenReturn(List.of(newerReminder));
        when(healthRecordMapper.selectBatchIds(any())).thenReturn(List.of(newerSource));
        when(healthRecordMapper.selectById(851L)).thenReturn(null);

        // Backfilling last year's record (375 days ago -> due 10 days ago!)
        HealthRecordSaveRequest backfillReq = new HealthRecordSaveRequest(
                HealthRecordType.VACCINE,
                "去年接种补录",
                LocalDate.now().minusDays(375),
                LocalDate.now().minusDays(10),
                1L,
                "瑞鹏宠物医院",
                "卫佳捌",
                null,
                0,
                null,
                Collections.emptyList()
        );

        healthRecordService.createHealthRecord(101L, backfillReq);

        // Must NOT close the newer active reminder and must NOT insert a ghost OVERDUE reminder or dispatch alert!
        verify(healthReminderMapper, never()).update(eq(null), any());
        verify(healthReminderMapper, never()).insert(any(HealthReminder.class));
        verify(notificationService, never()).send(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("R3-P2-1: GroomerQueueItemVO sets petDeleted=true for soft-deleted pets")
    void groomerQueueItemExposesPetDeletedFlag() {
        authenticateAs(2L, "groomer_lin", "林小暖", UserRole.GROOMER, 1L);

        GroomerProfile gp = new GroomerProfile();
        gp.setId(1L);
        gp.setAvgRating(new BigDecimal("5.00"));
        gp.setCompletedOrders(10);

        Appointment appt = new Appointment();
        appt.setId(4001L);
        appt.setOrderNo("PC202611309999");
        appt.setOwnerId(4L);
        appt.setPetId(101L);
        appt.setGroomerId(1L);
        appt.setAppointmentDate(LocalDate.now());
        appt.setStartTime(LocalTime.of(10, 0));
        appt.setEndTime(LocalTime.of(11, 0));
        appt.setTotalDurationMinutes(60);
        appt.setStatus(AppointmentStatus.COMPLETED.name());
        appt.setServiceStage(ServiceStage.FINISHED.name());
        appt.setAlertTagsSnapshot(Collections.emptyList());

        Pet deletedPet = new Pet();
        deletedPet.setId(101L);
        deletedPet.setName("糯米");
        deletedPet.setSpecies("DOG");
        deletedPet.setDeleted(1);

        SysUser owner = new SysUser();
        owner.setId(4L);
        owner.setNickname("苏晴");
        owner.setPhone("13900000001");

        when(groomerProfileMapper.selectById(1L)).thenReturn(gp);
        when(appointmentMapper.selectList(any())).thenReturn(List.of(appt));
        when(sysUserMapper.selectBatchIds(any())).thenReturn(List.of(owner));
        when(petMapper.selectBatchIdsIncludeDeleted(any())).thenReturn(List.of(deletedPet));
        when(petAlertTagMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(appointmentItemMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(groomingCheckupMapper.selectList(any())).thenReturn(Collections.emptyList());

        GroomerDashboardVO dashboard = checkupService.getGroomerDashboard();

        assertThat(dashboard.todayQueue()).hasSize(1);
        assertThat(dashboard.todayQueue().get(0).petName()).isEqualTo("糯米");
        assertThat(dashboard.todayQueue().get(0).petDeleted()).isTrue();
    }

    @Test
    @DisplayName("R3-P2-2: Custom reminder strips duplicate pet prefix and does not false-close multi-segment titles")
    void customReminderStripsDuplicatePrefixAndAvoidsFalseClose() {
        authenticateAs(4L, "owner_su", "苏晴", UserRole.OWNER, null);

        Pet pet = new Pet();
        pet.setId(101L);
        pet.setOwnerId(4L);
        pet.setName("糯米");
        pet.setSpecies("DOG");

        HealthReminder multiSegmentReminder = new HealthReminder();
        multiSegmentReminder.setId(601L);
        multiSegmentReminder.setPetId(101L);
        multiSegmentReminder.setRuleId(null);
        multiSegmentReminder.setRecordType(HealthRecordType.CHECKUP.name());
        multiSegmentReminder.setTitle("糯米 - 皮肤 - 复查");
        multiSegmentReminder.setStatus(ReminderStatus.DUE_SOON.name());

        when(petMapper.selectById(101L)).thenReturn(pet);
        when(healthRecordMapper.insert(any(HealthRecord.class))).thenAnswer(inv -> {
            HealthRecord r = inv.getArgument(0);
            r.setId(960L);
            return 1;
        });
        when(healthReminderMapper.selectList(any())).thenReturn(List.of(multiSegmentReminder));
        when(healthRecordMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(healthRecordMapper.selectById(960L)).thenReturn(null);

        // User submits "糯米 - 复查": must NOT false-close "糯米 - 皮肤 - 复查" AND must store title "糯米 - 复查" (not "糯米 - 糯米 - 复查")
        HealthRecordSaveRequest req = new HealthRecordSaveRequest(
                HealthRecordType.CHECKUP,
                "糯米 - 复查",
                LocalDate.now(),
                LocalDate.now().plusDays(30),
                null,
                null,
                null,
                null,
                0,
                null,
                Collections.emptyList()
        );

        healthRecordService.createHealthRecord(101L, req);

        verify(healthReminderMapper, never()).update(eq(null), any());

        ArgumentCaptor<HealthReminder> captor = ArgumentCaptor.forClass(HealthReminder.class);
        verify(healthReminderMapper, times(1)).insert(captor.capture());
        assertThat(captor.getValue().getTitle()).isEqualTo("糯米 - 复查");
    }
}
