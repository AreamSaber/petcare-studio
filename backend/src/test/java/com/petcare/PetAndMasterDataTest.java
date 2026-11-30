package com.petcare;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.petcare.common.api.ErrorCode;
import com.petcare.common.enums.AlertSeverity;
import com.petcare.common.enums.CoatType;
import com.petcare.common.enums.HealthRecordType;
import com.petcare.common.enums.PetSizeLevel;
import com.petcare.common.enums.PetSpecies;
import com.petcare.common.enums.ScheduleStatus;
import com.petcare.common.enums.UserRole;
import com.petcare.common.exception.BusinessException;
import com.petcare.dto.pet.PetAlertTagRequest;
import com.petcare.dto.pet.PetSaveRequest;
import com.petcare.dto.schedule.GroomerScheduleDtos.ScheduleBatchRequest;
import com.petcare.dto.schedule.GroomerScheduleDtos.ScheduleUpdateRequest;
import com.petcare.dto.schedule.GroomerScheduleDtos.ScheduleVO;
import com.petcare.dto.service.ServiceAdminDtos.PricingEntry;
import com.petcare.dto.service.ServiceAdminDtos.PricingMatrixRequest;
import com.petcare.entity.Appointment;
import com.petcare.entity.GroomerProfile;
import com.petcare.entity.GroomerSchedule;
import com.petcare.entity.GroomingCheckup;
import com.petcare.entity.HealthRecord;
import com.petcare.entity.HealthReminder;
import com.petcare.entity.Pet;
import com.petcare.entity.PetAlertTag;
import com.petcare.entity.ServiceCategory;
import com.petcare.entity.ServiceItem;
import com.petcare.entity.ServicePricing;
import com.petcare.entity.SysUser;
import com.petcare.mapper.AppointmentMapper;
import com.petcare.mapper.GroomerProfileMapper;
import com.petcare.mapper.GroomerScheduleMapper;
import com.petcare.mapper.GroomingCheckupMapper;
import com.petcare.mapper.HealthRecordMapper;
import com.petcare.mapper.HealthReminderMapper;
import com.petcare.mapper.PetAlertTagMapper;
import com.petcare.mapper.PetMapper;
import com.petcare.mapper.ServiceCategoryMapper;
import com.petcare.mapper.ServiceItemMapper;
import com.petcare.mapper.ServicePricingMapper;
import com.petcare.mapper.SysUserMapper;
import com.petcare.security.LoginUser;
import com.petcare.service.impl.AdminServiceCatalogServiceImpl;
import com.petcare.service.impl.PetServiceImpl;
import com.petcare.service.impl.ScheduleServiceImpl;
import com.petcare.vo.pet.PetVO;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PetAndMasterDataTest {

    @Mock
    private PetMapper petMapper;
    @Mock
    private PetAlertTagMapper petAlertTagMapper;
    @Mock
    private AppointmentMapper appointmentMapper;
    @Mock
    private HealthRecordMapper healthRecordMapper;
    @Mock
    private HealthReminderMapper healthReminderMapper;
    @Mock
    private GroomingCheckupMapper groomingCheckupMapper;
    @Mock
    private SysUserMapper sysUserMapper;

    @Mock
    private ServiceCategoryMapper serviceCategoryMapper;
    @Mock
    private ServiceItemMapper serviceItemMapper;
    @Mock
    private ServicePricingMapper servicePricingMapper;

    @Mock
    private GroomerScheduleMapper groomerScheduleMapper;
    @Mock
    private GroomerProfileMapper groomerProfileMapper;

    private PetServiceImpl petService;
    private AdminServiceCatalogServiceImpl adminServiceCatalogService;
    private ScheduleServiceImpl scheduleService;

    @BeforeAll
    static void initMyBatisPlusLambdaCache() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, Pet.class);
        TableInfoHelper.initTableInfo(assistant, PetAlertTag.class);
        TableInfoHelper.initTableInfo(assistant, HealthReminder.class);
        TableInfoHelper.initTableInfo(assistant, GroomingCheckup.class);
        TableInfoHelper.initTableInfo(assistant, SysUser.class);
        TableInfoHelper.initTableInfo(assistant, ServiceCategory.class);
        TableInfoHelper.initTableInfo(assistant, ServiceItem.class);
        TableInfoHelper.initTableInfo(assistant, ServicePricing.class);
        TableInfoHelper.initTableInfo(assistant, GroomerSchedule.class);
    }

    @BeforeEach
    void setUp() {
        petService = new PetServiceImpl(
                petMapper,
                petAlertTagMapper,
                appointmentMapper,
                healthRecordMapper,
                healthReminderMapper,
                groomingCheckupMapper,
                sysUserMapper
        );
        adminServiceCatalogService = new AdminServiceCatalogServiceImpl(
                serviceCategoryMapper,
                serviceItemMapper,
                servicePricingMapper
        );
        scheduleService = new ScheduleServiceImpl(
                groomerScheduleMapper,
                groomerProfileMapper,
                sysUserMapper,
                appointmentMapper
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    // ==================== PetServiceImpl Tests (G2-B1 & G2-A4) ====================

    @Test
    @DisplayName("G2-B1: Creating 21st pet when owner already has 20 pets throws PET_LIMIT_EXCEEDED (30001)")
    void createPetRejectsWhenOwnerAlreadyHas20Pets() {
        authenticateAs(100L, "ownerA", UserRole.OWNER, null);
        when(petMapper.selectCount(any())).thenReturn(20L);

        assertThatThrownBy(() -> petService.createPet(buildValidPetSaveRequest()))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getErrorCode()).isEqualTo(ErrorCode.PET_LIMIT_EXCEEDED);
                    assertThat(be.getErrorCode().getCode()).isEqualTo(30001);
                    assertThat(be.getErrorCode().getHttpStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                });

        verify(petMapper, never()).insert(any(Pet.class));
        verify(healthRecordMapper, never()).insert(any(HealthRecord.class));
    }

    @Test
    @DisplayName("G2-B1: Creating valid pet inserts Pet and automatically inserts initial WEIGHT HealthRecord")
    void createValidPetInsertsPetAndInitialWeightHealthRecord() {
        authenticateAs(100L, "ownerA", UserRole.OWNER, null);
        when(petMapper.selectCount(any())).thenReturn(2L);
        when(petMapper.insert(any(Pet.class))).thenAnswer(inv -> {
            Pet p = inv.getArgument(0);
            p.setId(501L);
            return 1;
        });
        when(petAlertTagMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(healthReminderMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(groomingCheckupMapper.selectList(any())).thenReturn(Collections.emptyList());

        PetSaveRequest req = buildValidPetSaveRequest();
        req.setSizeLevel(null); // should infer MEDIUM for 12.50 kg
        PetVO result = petService.createPet(req);

        ArgumentCaptor<Pet> petCaptor = ArgumentCaptor.forClass(Pet.class);
        verify(petMapper, times(1)).insert(petCaptor.capture());
        Pet insertedPet = petCaptor.getValue();
        assertThat(insertedPet.getOwnerId()).isEqualTo(100L);
        assertThat(insertedPet.getName()).isEqualTo("豆豆");
        assertThat(insertedPet.getSizeLevel()).isEqualTo(PetSizeLevel.MEDIUM.name());

        ArgumentCaptor<HealthRecord> healthCaptor = ArgumentCaptor.forClass(HealthRecord.class);
        verify(healthRecordMapper, times(1)).insert(healthCaptor.capture());
        HealthRecord initialWeight = healthCaptor.getValue();
        assertThat(initialWeight.getPetId()).isEqualTo(501L);
        assertThat(initialWeight.getRecordType()).isEqualTo(HealthRecordType.WEIGHT.name());
        assertThat(initialWeight.getWeightKg()).isEqualByComparingTo("12.50");
        assertThat(initialWeight.getCreatedBy()).isEqualTo(100L);
        assertThat(initialWeight.getCreatedRole()).isEqualTo(UserRole.OWNER.name());

        assertThat(result.getId()).isEqualTo(501L);
        assertThat(result.getName()).isEqualTo("豆豆");
        assertThat(result.getSizeLevel()).isEqualTo(PetSizeLevel.MEDIUM.name());
    }

    @Test
    @DisplayName("G2-B1: Deleting pet with active appointment throws PET_HAS_ACTIVE_APPOINTMENT (30002)")
    void deletePetWithActiveAppointmentThrowsConflict() {
        authenticateAs(100L, "ownerA", UserRole.OWNER, null);
        Pet pet = buildPet(501L, 100L, "豆豆");
        when(petMapper.selectById(501L)).thenReturn(pet);
        when(appointmentMapper.countActiveByPetId(501L)).thenReturn(1L);

        assertThatThrownBy(() -> petService.deletePet(501L))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getErrorCode()).isEqualTo(ErrorCode.PET_HAS_ACTIVE_APPOINTMENT);
                    assertThat(be.getErrorCode().getCode()).isEqualTo(30002);
                    assertThat(be.getErrorCode().getHttpStatus()).isEqualTo(HttpStatus.CONFLICT);
                });

        verify(petMapper, never()).deleteById(any(Long.class));
    }

    @Test
    @DisplayName("G2-A4: Horizontal privilege escalation (IDOR) - OWNER A blocked from OWNER B's pet operations (20003)")
    void ownerACannotAccessModifyDeleteOrTagOwnerBPet() {
        authenticateAs(100L, "ownerA", UserRole.OWNER, null);
        Pet ownerBPet = buildPet(502L, 200L, "别人家的猫");
        when(petMapper.selectById(502L)).thenReturn(ownerBPet);

        PetSaveRequest updateReq = buildValidPetSaveRequest();
        PetAlertTagRequest tagReq = new PetAlertTagRequest();
        tagReq.setTagName("怕吹风");
        tagReq.setSeverity(AlertSeverity.HIGH);

        assertForbidden(() -> petService.getPetDetail(502L));
        assertForbidden(() -> petService.updatePet(502L, updateReq));
        assertForbidden(() -> petService.deletePet(502L));
        assertForbidden(() -> petService.addAlertTag(502L, tagReq));
        assertForbidden(() -> petService.deleteAlertTag(502L, 999L));

        verify(petMapper, never()).updateById(any(Pet.class));
        verify(petMapper, never()).deleteById(any(Long.class));
        verify(petAlertTagMapper, never()).insert(any(PetAlertTag.class));
    }

    @Test
    @DisplayName("G2-A4: GROOMER is blocked from unassigned pet (20003) and allowed on assigned pet")
    void groomerPetDetailAccessControlledByAssignedOrders() {
        authenticateAs(300L, "groomer01", UserRole.GROOMER, 10L);
        Pet targetPet = buildPet(502L, 200L, "奶糖");
        when(petMapper.selectById(502L)).thenReturn(targetPet);

        // Unassigned pet -> FORBIDDEN (20003)
        when(appointmentMapper.countByPetIdAndGroomerId(502L, 10L)).thenReturn(0L);
        assertForbidden(() -> petService.getPetDetail(502L));

        // Assigned pet -> succeeds
        when(appointmentMapper.countByPetIdAndGroomerId(502L, 10L)).thenReturn(1L);
        when(petAlertTagMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(healthReminderMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(groomingCheckupMapper.selectList(any())).thenReturn(Collections.emptyList());

        PetVO vo = petService.getPetDetail(502L);
        assertThat(vo.getId()).isEqualTo(502L);
        assertThat(vo.getName()).isEqualTo("奶糖");
        assertThat(vo.getOwnerId()).isEqualTo(200L);
    }

    // ==================== AdminServiceCatalogServiceImpl Tests (G2-B2) ====================

    @Test
    @DisplayName("G2-B2: savePricingMatrix rejects duplicate (species, sizeLevel, coatType) with VALIDATION_ERROR (10001)")
    void savePricingMatrixRejectsDuplicateSpecCombinations() {
        ServiceItem service = new ServiceItem();
        service.setId(1L);
        when(serviceItemMapper.selectById(1L)).thenReturn(service);

        PricingEntry first = new PricingEntry(
                PetSpecies.DOG, PetSizeLevel.SMALL, CoatType.SHORT,
                new BigDecimal("88.00"), 60, 1);
        PricingEntry duplicate = new PricingEntry(
                PetSpecies.DOG, PetSizeLevel.SMALL, CoatType.SHORT,
                new BigDecimal("98.00"), 75, 1);
        PricingMatrixRequest request = new PricingMatrixRequest(List.of(first, duplicate));

        assertThatThrownBy(() -> adminServiceCatalogService.savePricingMatrix(1L, request))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
                    assertThat(be.getErrorCode().getCode()).isEqualTo(10001);
                    assertThat(be.getErrorCode().getHttpStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                });

        verify(servicePricingMapper, never()).restoreAndUpdatePricing(any());
        verify(servicePricingMapper, never()).insert(any(ServicePricing.class));
        verify(servicePricingMapper, never()).updateById(any(ServicePricing.class));
    }

    @Test
    @DisplayName("G2-B2: savePricingMatrix restores matching specs, inserts new specs, and disables omitted specs without soft-delete")
    void savePricingMatrixRestoresUpdatesInsertsAndDisablesOmitted() {
        ServiceItem service = new ServiceItem();
        service.setId(1L);
        when(serviceItemMapper.selectById(1L)).thenReturn(service);

        ServicePricing existingSoftDeleted = buildPricingRow(11L, 1L, "DOG", "SMALL", "SHORT", "68.00", 50, 0, 1);
        ServicePricing existingOmittedEnabled = buildPricingRow(12L, 1L, "DOG", "LARGE", "LONG", "188.00", 120, 1, 0);
        ServicePricing existingOmittedAlreadyDisabled = buildPricingRow(13L, 1L, "CAT", "SMALL", "SHORT", "99.00", 60, 0, 0);

        when(servicePricingMapper.selectAllByServiceIdIncludeDeleted(1L))
                .thenReturn(List.of(existingSoftDeleted, existingOmittedEnabled, existingOmittedAlreadyDisabled));
        when(servicePricingMapper.selectList(any())).thenReturn(List.of(existingSoftDeleted, existingOmittedEnabled));

        PricingEntry restoreEntry = new PricingEntry(
                PetSpecies.DOG, PetSizeLevel.SMALL, CoatType.SHORT,
                new BigDecimal("98.00"), 65, 1);
        PricingEntry newEntry = new PricingEntry(
                PetSpecies.DOG, PetSizeLevel.MEDIUM, CoatType.LONG,
                new BigDecimal("148.00"), 90, 1);

        List<ServicePricing> returned = adminServiceCatalogService.savePricingMatrix(
                1L, new PricingMatrixRequest(List.of(restoreEntry, newEntry)));

        assertThat(returned).hasSize(2);

        // Matching soft-deleted row is restored & updated via restoreAndUpdatePricing
        ArgumentCaptor<ServicePricing> restoreCaptor = ArgumentCaptor.forClass(ServicePricing.class);
        verify(servicePricingMapper, times(1)).restoreAndUpdatePricing(restoreCaptor.capture());
        ServicePricing restored = restoreCaptor.getValue();
        assertThat(restored.getId()).isEqualTo(11L);
        assertThat(restored.getPrice()).isEqualByComparingTo("98.00");
        assertThat(restored.getDurationMinutes()).isEqualTo(65);
        assertThat(restored.getEnabled()).isEqualTo(1);
        assertThat(restored.getDeleted()).isEqualTo(0);

        // New spec is inserted
        ArgumentCaptor<ServicePricing> insertCaptor = ArgumentCaptor.forClass(ServicePricing.class);
        verify(servicePricingMapper, times(1)).insert(insertCaptor.capture());
        ServicePricing inserted = insertCaptor.getValue();
        assertThat(inserted.getServiceId()).isEqualTo(1L);
        assertThat(inserted.getSpecies()).isEqualTo("DOG");
        assertThat(inserted.getSizeLevel()).isEqualTo("MEDIUM");
        assertThat(inserted.getCoatType()).isEqualTo("LONG");
        assertThat(inserted.getPrice()).isEqualByComparingTo("148.00");
        assertThat(inserted.getDurationMinutes()).isEqualTo(90);
        assertThat(inserted.getEnabled()).isEqualTo(1);

        // Omitted enabled row is disabled (enabled = 0) via updateById, NOT soft-deleted
        ArgumentCaptor<ServicePricing> disableCaptor = ArgumentCaptor.forClass(ServicePricing.class);
        verify(servicePricingMapper, times(1)).updateById(disableCaptor.capture());
        ServicePricing disabled = disableCaptor.getValue();
        assertThat(disabled.getId()).isEqualTo(12L);
        assertThat(disabled.getEnabled()).isEqualTo(0);

        verify(servicePricingMapper, never()).deleteById(any(Long.class));
    }

    // ==================== ScheduleServiceImpl Tests (G2-B3) ====================

    @Test
    @DisplayName("G2-B3: updateSchedule rejects changing status to REST or LEAVE when active orders exist (40906)")
    void updateScheduleRejectsRestOrLeaveWithActiveOrders() {
        LocalDate workDate = LocalDate.of(2026, 12, 10);
        GroomerSchedule schedule = buildSchedule(50L, 1L, workDate);
        when(groomerScheduleMapper.selectById(50L)).thenReturn(schedule);
        when(appointmentMapper.selectActiveByGroomerAndDate(1L, workDate))
                .thenReturn(List.of(buildActiveAppointment(1L, LocalTime.of(10, 0), LocalTime.of(11, 0))));

        ScheduleUpdateRequest toRest = new ScheduleUpdateRequest(
                LocalTime.of(9, 0), LocalTime.of(18, 0),
                LocalTime.of(12, 0), LocalTime.of(13, 0),
                6, ScheduleStatus.REST, "休假");
        ScheduleUpdateRequest toLeave = new ScheduleUpdateRequest(
                LocalTime.of(9, 0), LocalTime.of(18, 0),
                LocalTime.of(12, 0), LocalTime.of(13, 0),
                6, ScheduleStatus.LEAVE, "请假");

        assertScheduleConflict(() -> scheduleService.updateSchedule(50L, toRest));
        assertScheduleConflict(() -> scheduleService.updateSchedule(50L, toLeave));
        verify(groomerScheduleMapper, never()).update(any(), any());
    }

    @Test
    @DisplayName("G2-B3: updateSchedule rejects shrinking maxOrders or shifting working/break hours into active orders (40906)")
    void updateScheduleRejectsShrinkingMaxOrdersOrConflictingTimeRanges() {
        LocalDate workDate = LocalDate.of(2026, 12, 11);
        GroomerSchedule schedule = buildSchedule(51L, 1L, workDate);
        when(groomerScheduleMapper.selectById(51L)).thenReturn(schedule);

        Appointment morningOrder = buildActiveAppointment(101L, LocalTime.of(10, 0), LocalTime.of(11, 30));
        Appointment afternoonOrder = buildActiveAppointment(102L, LocalTime.of(14, 0), LocalTime.of(15, 30));
        when(appointmentMapper.selectActiveByGroomerAndDate(1L, workDate))
                .thenReturn(List.of(morningOrder, afternoonOrder));

        // 1. maxOrders < activeOrders.size() (1 < 2)
        ScheduleUpdateRequest shrinkMaxOrders = new ScheduleUpdateRequest(
                LocalTime.of(9, 0), LocalTime.of(18, 0),
                LocalTime.of(12, 0), LocalTime.of(13, 0),
                1, ScheduleStatus.WORKING, null);
        assertScheduleConflict(() -> scheduleService.updateSchedule(51L, shrinkMaxOrders));

        // 2. startTime shifted past active order start (10:30 > 10:00)
        ScheduleUpdateRequest shiftStartLate = new ScheduleUpdateRequest(
                LocalTime.of(10, 30), LocalTime.of(18, 0),
                LocalTime.of(12, 0), LocalTime.of(13, 0),
                6, ScheduleStatus.WORKING, null);
        assertScheduleConflict(() -> scheduleService.updateSchedule(51L, shiftStartLate));

        // 3. endTime shifted earlier than active order end (15:00 < 15:30)
        ScheduleUpdateRequest shiftEndEarly = new ScheduleUpdateRequest(
                LocalTime.of(9, 0), LocalTime.of(15, 0),
                LocalTime.of(12, 0), LocalTime.of(13, 0),
                6, ScheduleStatus.WORKING, null);
        assertScheduleConflict(() -> scheduleService.updateSchedule(51L, shiftEndEarly));

        // 4. break window overlaps morning order (11:00-12:00 overlaps 10:00-11:30)
        ScheduleUpdateRequest breakOverlapsOrder = new ScheduleUpdateRequest(
                LocalTime.of(9, 0), LocalTime.of(18, 0),
                LocalTime.of(11, 0), LocalTime.of(12, 0),
                6, ScheduleStatus.WORKING, null);
        assertScheduleConflict(() -> scheduleService.updateSchedule(51L, breakOverlapsOrder));

        verify(groomerScheduleMapper, never()).update(any(), any());

        // 5. Safe non-conflicting adjustment succeeds
        GroomerProfile groomer = new GroomerProfile();
        groomer.setId(1L);
        groomer.setUserId(2L);
        groomer.setEmployeeNo("G001");
        SysUser user = new SysUser();
        user.setId(2L);
        user.setNickname("林洗护");
        when(groomerProfileMapper.selectById(1L)).thenReturn(groomer);
        when(sysUserMapper.selectById(2L)).thenReturn(user);

        ScheduleUpdateRequest safeUpdate = new ScheduleUpdateRequest(
                LocalTime.of(9, 30), LocalTime.of(17, 30),
                LocalTime.of(12, 0), LocalTime.of(13, 0),
                4, ScheduleStatus.WORKING, "微调排班");
        ScheduleVO updated = scheduleService.updateSchedule(51L, safeUpdate);
        assertThat(updated.activeOrderCount()).isEqualTo(2);
        assertThat(updated.maxOrders()).isEqualTo(4);
        verify(groomerScheduleMapper, times(1)).update(any(), any());
    }

    @Test
    @DisplayName("G2-B3: batchGenerateSchedules with overwriteExisting=false skips existing active schedules idempotently and creates missing dates")
    void batchGenerateSchedulesSkipsExistingAndCreatesMissingIdempotently() {
        GroomerProfile groomer = new GroomerProfile();
        groomer.setId(1L);
        when(groomerProfileMapper.selectBatchIds(any())).thenReturn(List.of(groomer));

        LocalDate start = LocalDate.of(2026, 12, 1);
        LocalDate end = LocalDate.of(2026, 12, 7);

        // Dec 1 and Dec 2 already have active schedules; Dec 3..7 do not exist yet
        when(groomerScheduleMapper.selectRawByGroomerAndDate(1L, LocalDate.of(2026, 12, 1)))
                .thenReturn(buildSchedule(101L, 1L, LocalDate.of(2026, 12, 1)));
        when(groomerScheduleMapper.selectRawByGroomerAndDate(1L, LocalDate.of(2026, 12, 2)))
                .thenReturn(buildSchedule(102L, 1L, LocalDate.of(2026, 12, 2)));
        for (int day = 3; day <= 7; day++) {
            when(groomerScheduleMapper.selectRawByGroomerAndDate(1L, LocalDate.of(2026, 12, day)))
                    .thenReturn(null);
        }

        ScheduleBatchRequest batchRequest = new ScheduleBatchRequest(
                List.of(1L),
                start,
                end,
                LocalTime.of(9, 0),
                LocalTime.of(18, 0),
                LocalTime.of(12, 0),
                LocalTime.of(13, 0),
                6,
                ScheduleStatus.WORKING,
                false,
                "周排班"
        );

        Map<String, Integer> firstRun = scheduleService.batchGenerateSchedules(batchRequest);
        assertThat(firstRun)
                .containsEntry("createdCount", 5)
                .containsEntry("updatedCount", 0)
                .containsEntry("skippedCount", 2);
        verify(groomerScheduleMapper, times(5)).insert(any(GroomerSchedule.class));
        verify(groomerScheduleMapper, never()).update(any(), any());

        // Second run with all 7 dates now existing: fully idempotent (0 created, 0 updated, 7 skipped)
        for (int day = 3; day <= 7; day++) {
            LocalDate d = LocalDate.of(2026, 12, day);
            when(groomerScheduleMapper.selectRawByGroomerAndDate(1L, d))
                    .thenReturn(buildSchedule(100L + day, 1L, d));
        }

        Map<String, Integer> secondRun = scheduleService.batchGenerateSchedules(batchRequest);
        assertThat(secondRun)
                .containsEntry("createdCount", 0)
                .containsEntry("updatedCount", 0)
                .containsEntry("skippedCount", 7);
        verify(groomerScheduleMapper, times(5)).insert(any(GroomerSchedule.class));
    }

    // ==================== Helper Methods ====================

    private void authenticateAs(Long userId, String username, UserRole role, Long groomerId) {
        LoginUser principal = new LoginUser(userId, username, username, role.name(), groomerId);
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                principal,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))
        );
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private void assertForbidden(Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN);
                    assertThat(be.getErrorCode().getCode()).isEqualTo(20003);
                    assertThat(be.getErrorCode().getHttpStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                });
    }

    private void assertScheduleConflict(Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getErrorCode()).isEqualTo(ErrorCode.SCHEDULE_HAS_ACTIVE_ORDERS);
                    assertThat(be.getErrorCode().getCode()).isEqualTo(40906);
                    assertThat(be.getErrorCode().getHttpStatus()).isEqualTo(HttpStatus.CONFLICT);
                });
    }

    private PetSaveRequest buildValidPetSaveRequest() {
        PetSaveRequest req = new PetSaveRequest();
        req.setName("豆豆");
        req.setSpecies(PetSpecies.DOG);
        req.setBreed("柯基");
        req.setGender("MALE");
        req.setWeightKg(new BigDecimal("12.50"));
        req.setSizeLevel(PetSizeLevel.MEDIUM);
        req.setCoatType(CoatType.SHORT);
        req.setNeutered(1);
        return req;
    }

    private Pet buildPet(Long id, Long ownerId, String name) {
        Pet pet = new Pet();
        pet.setId(id);
        pet.setOwnerId(ownerId);
        pet.setName(name);
        pet.setSpecies(PetSpecies.DOG.name());
        pet.setBreed("柯基");
        pet.setGender("MALE");
        pet.setWeightKg(new BigDecimal("11.00"));
        pet.setSizeLevel(PetSizeLevel.MEDIUM.name());
        pet.setCoatType(CoatType.SHORT.name());
        pet.setNeutered(1);
        return pet;
    }

    private ServicePricing buildPricingRow(Long id, Long serviceId, String species, String sizeLevel,
                                           String coatType, String price, int duration, int enabled, int deleted) {
        ServicePricing row = new ServicePricing();
        row.setId(id);
        row.setServiceId(serviceId);
        row.setSpecies(species);
        row.setSizeLevel(sizeLevel);
        row.setCoatType(coatType);
        row.setPrice(new BigDecimal(price));
        row.setDurationMinutes(duration);
        row.setEnabled(enabled);
        row.setDeleted(deleted);
        return row;
    }

    private GroomerSchedule buildSchedule(Long id, Long groomerId, LocalDate workDate) {
        GroomerSchedule s = new GroomerSchedule();
        s.setId(id);
        s.setGroomerId(groomerId);
        s.setWorkDate(workDate);
        s.setStartTime(LocalTime.of(9, 0));
        s.setEndTime(LocalTime.of(18, 0));
        s.setBreakStartTime(LocalTime.of(12, 0));
        s.setBreakEndTime(LocalTime.of(13, 0));
        s.setMaxOrders(6);
        s.setStatus(ScheduleStatus.WORKING.name());
        s.setVersion(0);
        s.setDeleted(0);
        return s;
    }

    private Appointment buildActiveAppointment(Long id, LocalTime start, LocalTime end) {
        Appointment a = new Appointment();
        a.setId(id);
        a.setStartTime(start);
        a.setEndTime(end);
        a.setStatus("CONFIRMED");
        return a;
    }
}
