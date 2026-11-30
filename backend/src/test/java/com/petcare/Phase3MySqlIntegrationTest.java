package com.petcare;

import com.petcare.common.api.ErrorCode;
import com.petcare.common.enums.AppointmentStatus;
import com.petcare.common.enums.CancelRequestStatus;
import com.petcare.common.enums.CheckupCoatStatus;
import com.petcare.common.enums.CheckupEarStatus;
import com.petcare.common.enums.CheckupMoodStatus;
import com.petcare.common.enums.CheckupSkinStatus;
import com.petcare.common.enums.FollowUpStatus;
import com.petcare.common.enums.HealthRecordType;
import com.petcare.common.enums.NotificationCategory;
import com.petcare.common.enums.PayStatus;
import com.petcare.common.enums.ReminderStatus;
import com.petcare.common.enums.ScheduleStatus;
import com.petcare.common.enums.ServiceStage;
import com.petcare.common.enums.UserRole;
import com.petcare.common.exception.BusinessException;
import com.petcare.common.util.OrderNoGenerator;
import com.petcare.dto.appointment.AppointmentDtos.AppointmentDetailVO;
import com.petcare.dto.appointment.AppointmentDtos.CreateAppointmentRequest;
import com.petcare.dto.appointment.AppointmentDtos.RescheduleRequest;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.CheckupSubmitRequest;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.CheckupSubmitVO;
import com.petcare.entity.Appointment;
import com.petcare.entity.GroomerSchedule;
import com.petcare.entity.GroomingCheckup;
import com.petcare.entity.HealthRecord;
import com.petcare.entity.HealthReminder;
import com.petcare.entity.Pet;
import com.petcare.mapper.AppointmentMapper;
import com.petcare.mapper.GroomerScheduleMapper;
import com.petcare.mapper.GroomingCheckupMapper;
import com.petcare.mapper.HealthRecordMapper;
import com.petcare.mapper.HealthReminderMapper;
import com.petcare.mapper.PetMapper;
import com.petcare.scheduler.AppointmentTimeoutScheduler;
import com.petcare.security.LoginUser;
import com.petcare.service.AppointmentService;
import com.petcare.service.GroomingCheckupService;
import com.petcare.service.HealthRecordService;
import com.petcare.service.NotificationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;

@SpringBootTest(
        classes = PetCareApplication.class,
        properties = {
                "spring.datasource.hikari.maximum-pool-size=25"
        }
)
@EnabledIfEnvironmentVariable(named = "RUN_MYSQL_IT", matches = "true")
class Phase3MySqlIntegrationTest {

    @Autowired
    private AppointmentService appointmentService;
    @Autowired
    private GroomingCheckupService groomingCheckupService;
    @Autowired
    private HealthRecordService healthRecordService;
    @Autowired
    private AppointmentTimeoutScheduler appointmentTimeoutScheduler;
    @Autowired
    private AppointmentMapper appointmentMapper;
    @Autowired
    private GroomerScheduleMapper groomerScheduleMapper;
    @Autowired
    private GroomingCheckupMapper groomingCheckupMapper;
    @Autowired
    private HealthRecordMapper healthRecordMapper;
    @Autowired
    private HealthReminderMapper healthReminderMapper;
    @Autowired
    private PetMapper petMapper;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @SpyBean
    private NotificationService notificationService;

    private final List<Long> createdAppointmentIds = new CopyOnWriteArrayList<>();
    private final List<Long> createdCheckupIds = new CopyOnWriteArrayList<>();
    private final List<Long> createdHealthRecordIds = new CopyOnWriteArrayList<>();
    private final List<Long> createdReminderIds = new CopyOnWriteArrayList<>();
    private final List<Long> createdPetIds = new CopyOnWriteArrayList<>();
    private final List<Long> createdScheduleIds = new CopyOnWriteArrayList<>();
    private final List<String> createdNotificationDedupeKeys = new CopyOnWriteArrayList<>();
    private final Map<Long, BigDecimal> originalPetWeights = new ConcurrentHashMap<>();

    @BeforeAll
    static void alignTimezoneWithMySql() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"));
    }

    @AfterEach
    void cleanupTestRows() {
        SecurityContextHolder.clearContext();
        Mockito.reset(notificationService);

        if (!createdNotificationDedupeKeys.isEmpty()) {
            String placeholders = placeholders(createdNotificationDedupeKeys.size());
            jdbcTemplate.update(
                    "DELETE FROM sys_notification WHERE dedupe_key IN (" + placeholders + ")",
                    createdNotificationDedupeKeys.toArray()
            );
        }
        if (!createdCheckupIds.isEmpty()) {
            String placeholders = placeholders(createdCheckupIds.size());
            jdbcTemplate.update(
                    "DELETE FROM sys_notification WHERE biz_type = 'CHECKUP' AND biz_id IN (" + placeholders + ")",
                    createdCheckupIds.toArray()
            );
            jdbcTemplate.update(
                    "DELETE FROM health_record WHERE source_checkup_id IN (" + placeholders + ")",
                    createdCheckupIds.toArray()
            );
        }
        if (!createdAppointmentIds.isEmpty()) {
            String placeholders = placeholders(createdAppointmentIds.size());
            jdbcTemplate.update(
                    "DELETE FROM sys_notification WHERE biz_type = 'APPOINTMENT' AND biz_id IN (" + placeholders + ")",
                    createdAppointmentIds.toArray()
            );
            jdbcTemplate.update(
                    "DELETE FROM grooming_checkup WHERE appointment_id IN (" + placeholders + ")",
                    createdAppointmentIds.toArray()
            );
            jdbcTemplate.update(
                    "DELETE FROM appointment_review WHERE appointment_id IN (" + placeholders + ")",
                    createdAppointmentIds.toArray()
            );
            jdbcTemplate.update(
                    "DELETE FROM appointment_stage_log WHERE appointment_id IN (" + placeholders + ")",
                    createdAppointmentIds.toArray()
            );
            jdbcTemplate.update(
                    "DELETE FROM appointment_item WHERE appointment_id IN (" + placeholders + ")",
                    createdAppointmentIds.toArray()
            );
            jdbcTemplate.update(
                    "DELETE FROM appointment WHERE id IN (" + placeholders + ")",
                    createdAppointmentIds.toArray()
            );
        }
        if (!createdCheckupIds.isEmpty()) {
            String placeholders = placeholders(createdCheckupIds.size());
            jdbcTemplate.update(
                    "DELETE FROM grooming_checkup WHERE id IN (" + placeholders + ")",
                    createdCheckupIds.toArray()
            );
        }
        if (!createdHealthRecordIds.isEmpty()) {
            String placeholders = placeholders(createdHealthRecordIds.size());
            jdbcTemplate.update(
                    "DELETE FROM health_record WHERE id IN (" + placeholders + ")",
                    createdHealthRecordIds.toArray()
            );
        }
        if (!createdReminderIds.isEmpty()) {
            String placeholders = placeholders(createdReminderIds.size());
            jdbcTemplate.update(
                    "DELETE FROM health_reminder WHERE id IN (" + placeholders + ")",
                    createdReminderIds.toArray()
            );
        }
        if (!createdPetIds.isEmpty()) {
            String placeholders = placeholders(createdPetIds.size());
            jdbcTemplate.update(
                    "DELETE FROM health_record WHERE pet_id IN (" + placeholders + ")",
                    createdPetIds.toArray()
            );
            jdbcTemplate.update(
                    "DELETE FROM health_reminder WHERE pet_id IN (" + placeholders + ")",
                    createdPetIds.toArray()
            );
            jdbcTemplate.update(
                    "DELETE FROM pet WHERE id IN (" + placeholders + ")",
                    createdPetIds.toArray()
            );
        }
        if (!createdScheduleIds.isEmpty()) {
            String placeholders = placeholders(createdScheduleIds.size());
            jdbcTemplate.update(
                    "DELETE FROM groomer_schedule WHERE id IN (" + placeholders + ")",
                    createdScheduleIds.toArray()
            );
        }
        for (Map.Entry<Long, BigDecimal> entry : originalPetWeights.entrySet()) {
            jdbcTemplate.update("UPDATE pet SET weight_kg = ? WHERE id = ?", entry.getValue(), entry.getKey());
        }

        createdAppointmentIds.clear();
        createdCheckupIds.clear();
        createdHealthRecordIds.clear();
        createdReminderIds.clear();
        createdPetIds.clear();
        createdScheduleIds.clear();
        createdNotificationDedupeKeys.clear();
        originalPetWeights.clear();
    }

    // ==================== G3-A2: 20-Thread Concurrent Booking ====================

    @Test
    @DisplayName("G3-A2: 20 concurrent threads booking the same groomer & slot yields strictly 1 success, 19 APPT_SLOT_CONFLICT (40901), and 1 active row in MySQL")
    void g3a2_twentyThreadsConcurrentBookingSameGroomerAndSlotOnlyOneSucceeds() throws Exception {
        LocalDate testDate = LocalDate.now().plusDays(11);
        ensureWorkingSchedule(1L, testDate,
                LocalTime.of(9, 0), LocalTime.of(18, 0),
                LocalTime.of(12, 0), LocalTime.of(13, 0), 6);

        assertThat(appointmentMapper.selectActiveByGroomerAndDate(1L, testDate)).isEmpty();

        // Create 20 distinct temp DOG/SMALL/LONG pets (10 under owner_su=4, 10 under owner_zhou=5)
        // so all 20 threads strictly contend on the groomer_schedule row lock (40901) without tripping pet lock (40902)
        int threadCount = 20;
        List<Pet> tempPets = new ArrayList<>(threadCount);
        for (int i = 0; i < threadCount; i++) {
            Long ownerId = (i < 10) ? 4L : 5L;
            tempPets.add(createTempDog(ownerId, "并发犬" + i, new BigDecimal("4.50")));
        }

        ExecutorService pool = Executors.newFixedThreadPool(threadCount);
        CountDownLatch readyLatch = new CountDownLatch(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger slotConflictCount = new AtomicInteger(0);
        List<Throwable> unexpectedErrors = new CopyOnWriteArrayList<>();

        for (int i = 0; i < threadCount; i++) {
            final int idx = i;
            final Pet pet = tempPets.get(i);
            final Long ownerId = pet.getOwnerId();
            final String username = ownerId.equals(4L) ? "owner_su" : "owner_zhou";

            pool.submit(() -> {
                try {
                    authenticateAs(ownerId, username, username, UserRole.OWNER, null);
                    CreateAppointmentRequest req = new CreateAppointmentRequest(
                            pet.getId(),
                            1L,
                            testDate,
                            LocalTime.of(10, 0),
                            1L,
                            Collections.emptyList(),
                            "G3-A2-thread-" + idx
                    );
                    readyLatch.countDown();
                    startLatch.await(15, TimeUnit.SECONDS);

                    AppointmentDetailVO created = appointmentService.createAppointment(req);
                    createdAppointmentIds.add(created.id());
                    successCount.incrementAndGet();
                } catch (BusinessException be) {
                    if (be.getErrorCode() == ErrorCode.APPT_SLOT_CONFLICT) {
                        slotConflictCount.incrementAndGet();
                    } else {
                        unexpectedErrors.add(be);
                    }
                } catch (Throwable t) {
                    unexpectedErrors.add(t);
                } finally {
                    SecurityContextHolder.clearContext();
                    doneLatch.countDown();
                }
            });
        }

        assertThat(readyLatch.await(15, TimeUnit.SECONDS)).isTrue();
        startLatch.countDown();
        assertThat(doneLatch.await(30, TimeUnit.SECONDS)).isTrue();
        pool.shutdownNow();

        assertThat(unexpectedErrors).isEmpty();
        assertThat(successCount.get()).isEqualTo(1);
        assertThat(slotConflictCount.get()).isEqualTo(19);

        List<Appointment> activeOrders = appointmentMapper.selectActiveByGroomerAndDate(1L, testDate);
        assertThat(activeOrders).hasSize(1);
        assertThat(activeOrders.get(0).getStartTime()).isEqualTo(LocalTime.of(10, 0));
        assertThat(activeOrders.get(0).getEndTime()).isEqualTo(LocalTime.of(11, 0));
    }

    // ==================== G3-A3a: Concurrent Same-Pet Overlap Across Two Groomers ====================

    @Test
    @DisplayName("G3-A3a: Concurrent same-pet booking across groomer 1 and groomer 2 yields strictly 1 success and 1 PET_TIME_CONFLICT (40902)")
    void g3a3a_concurrentSamePetBookingAcrossTwoGroomersOnlyOneSucceeds() throws Exception {
        LocalDate testDate = LocalDate.now().plusDays(12);
        ensureWorkingSchedule(1L, testDate,
                LocalTime.of(9, 0), LocalTime.of(18, 0),
                LocalTime.of(12, 0), LocalTime.of(13, 0), 6);
        ensureWorkingSchedule(2L, testDate,
                LocalTime.of(10, 0), LocalTime.of(19, 0),
                LocalTime.of(12, 30), LocalTime.of(13, 30), 6);

        // Seed pet 103 (大黄, owner_zhou=5L, DOG/LARGE/LONG) fits both groomer 1 (ALL) and groomer 2 (DOG)
        Long petId = 103L;
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch readyLatch = new CountDownLatch(2);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(2);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger petConflictCount = new AtomicInteger(0);
        List<Throwable> unexpectedErrors = new CopyOnWriteArrayList<>();

        for (Long groomerId : List.of(1L, 2L)) {
            pool.submit(() -> {
                try {
                    authenticateAs(5L, "owner_zhou", "周航", UserRole.OWNER, null);
                    CreateAppointmentRequest req = new CreateAppointmentRequest(
                            petId,
                            groomerId,
                            testDate,
                            LocalTime.of(10, 0),
                            1L,
                            Collections.emptyList(),
                            "G3-A3a-groomer-" + groomerId
                    );
                    readyLatch.countDown();
                    startLatch.await(10, TimeUnit.SECONDS);

                    AppointmentDetailVO created = appointmentService.createAppointment(req);
                    createdAppointmentIds.add(created.id());
                    successCount.incrementAndGet();
                } catch (BusinessException be) {
                    if (be.getErrorCode() == ErrorCode.PET_TIME_CONFLICT) {
                        petConflictCount.incrementAndGet();
                    } else {
                        unexpectedErrors.add(be);
                    }
                } catch (Throwable t) {
                    unexpectedErrors.add(t);
                } finally {
                    SecurityContextHolder.clearContext();
                    doneLatch.countDown();
                }
            });
        }

        assertThat(readyLatch.await(10, TimeUnit.SECONDS)).isTrue();
        startLatch.countDown();
        assertThat(doneLatch.await(20, TimeUnit.SECONDS)).isTrue();
        pool.shutdownNow();

        assertThat(unexpectedErrors).isEmpty();
        assertThat(successCount.get()).isEqualTo(1);
        assertThat(petConflictCount.get()).isEqualTo(1);
        assertThat(appointmentMapper.countPetOverlap(petId, testDate, LocalTime.of(10, 0), LocalTime.of(11, 30), null))
                .isEqualTo(1L);
    }

    // ==================== G3-A3b: Concurrent Cross-Swap Reschedule Deadlock Prevention ====================

    @Test
    @DisplayName("G3-A3b: Concurrent cross-swap reschedule across two schedules locks in deterministic ID ASC order with zero deadlocks")
    void g3a3b_concurrentCrossSwapRescheduleZeroDeadlocksBothSucceed() throws Exception {
        LocalDate day12 = LocalDate.now().plusDays(12);
        LocalDate day13 = LocalDate.now().plusDays(13);

        Long schedule1Id = ensureWorkingSchedule(1L, day12,
                LocalTime.of(9, 0), LocalTime.of(18, 0),
                LocalTime.of(12, 0), LocalTime.of(13, 0), 6);
        Long schedule2Id = ensureWorkingSchedule(2L, day13,
                LocalTime.of(10, 0), LocalTime.of(19, 0),
                LocalTime.of(12, 30), LocalTime.of(13, 30), 6);

        Pet petA = createTempDog(4L, "互换犬A", new BigDecimal("4.50"));
        Pet petB = createTempDog(5L, "互换犬B", new BigDecimal("4.60"));

        // Create and pay Appt A (groomer 1 on day+12 at 14:00-15:00)
        authenticateAs(4L, "owner_su", "苏晴", UserRole.OWNER, null);
        AppointmentDetailVO apptA = appointmentService.createAppointment(new CreateAppointmentRequest(
                petA.getId(), 1L, day12, LocalTime.of(14, 0), 1L, Collections.emptyList(), "swap-A"
        ));
        createdAppointmentIds.add(apptA.id());
        appointmentService.mockPay(apptA.id());

        // Create and pay Appt B (groomer 2 on day+13 at 14:00-15:00)
        authenticateAs(5L, "owner_zhou", "周航", UserRole.OWNER, null);
        AppointmentDetailVO apptB = appointmentService.createAppointment(new CreateAppointmentRequest(
                petB.getId(), 2L, day13, LocalTime.of(14, 0), 1L, Collections.emptyList(), "swap-B"
        ));
        createdAppointmentIds.add(apptB.id());
        appointmentService.mockPay(apptB.id());
        SecurityContextHolder.clearContext();

        // Launch two concurrent threads cross-swapping schedules (A: sched1 -> sched2@15:30, B: sched2 -> sched1@15:30)
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch readyLatch = new CountDownLatch(2);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(2);

        AtomicInteger successCount = new AtomicInteger(0);
        List<Throwable> unexpectedErrors = new CopyOnWriteArrayList<>();

        pool.submit(() -> {
            try {
                authenticateAs(4L, "owner_su", "苏晴", UserRole.OWNER, null);
                readyLatch.countDown();
                startLatch.await(10, TimeUnit.SECONDS);
                appointmentService.reschedule(apptA.id(), new RescheduleRequest(2L, day13, LocalTime.of(15, 30)));
                successCount.incrementAndGet();
            } catch (Throwable t) {
                unexpectedErrors.add(t);
            } finally {
                SecurityContextHolder.clearContext();
                doneLatch.countDown();
            }
        });

        pool.submit(() -> {
            try {
                authenticateAs(5L, "owner_zhou", "周航", UserRole.OWNER, null);
                readyLatch.countDown();
                startLatch.await(10, TimeUnit.SECONDS);
                appointmentService.reschedule(apptB.id(), new RescheduleRequest(1L, day12, LocalTime.of(15, 30)));
                successCount.incrementAndGet();
            } catch (Throwable t) {
                unexpectedErrors.add(t);
            } finally {
                SecurityContextHolder.clearContext();
                doneLatch.countDown();
            }
        });

        assertThat(readyLatch.await(10, TimeUnit.SECONDS)).isTrue();
        startLatch.countDown();
        assertThat(doneLatch.await(20, TimeUnit.SECONDS)).isTrue();
        pool.shutdownNow();

        assertThat(unexpectedErrors).isEmpty();
        assertThat(successCount.get()).isEqualTo(2);

        Appointment reloadedA = appointmentMapper.selectById(apptA.id());
        Appointment reloadedB = appointmentMapper.selectById(apptB.id());

        assertThat(reloadedA.getGroomerId()).isEqualTo(2L);
        assertThat(reloadedA.getScheduleId()).isEqualTo(schedule2Id);
        assertThat(reloadedA.getAppointmentDate()).isEqualTo(day13);
        assertThat(reloadedA.getStartTime()).isEqualTo(LocalTime.of(15, 30));
        assertThat(reloadedA.getRescheduleCount()).isEqualTo(1);

        assertThat(reloadedB.getGroomerId()).isEqualTo(1L);
        assertThat(reloadedB.getScheduleId()).isEqualTo(schedule1Id);
        assertThat(reloadedB.getAppointmentDate()).isEqualTo(day12);
        assertThat(reloadedB.getStartTime()).isEqualTo(LocalTime.of(15, 30));
        assertThat(reloadedB.getRescheduleCount()).isEqualTo(1);
    }

    // ==================== G3-A4: Real MySQL Checkup Atomic Commit & Rollback ====================

    @Test
    @DisplayName("G3-A4: Real MySQL checkup enforces alertConfirmed, atomically commits 4 tables + notifications, and fully rolls back on midway failure")
    void g3a4_realMySqlCheckupAtomicCommitAndTransactionalRollback() {
        LocalDate testDate = LocalDate.now().plusDays(11);
        Long scheduleId = ensureWorkingSchedule(1L, testDate,
                LocalTime.of(9, 0), LocalTime.of(18, 0),
                LocalTime.of(12, 0), LocalTime.of(13, 0), 6);

        Pet petCommit = createTempDog(4L, "初检提交犬", new BigDecimal("4.50"));
        Appointment apptCommit = insertPreCheckAppointment(4L, petCommit.getId(), 1L, scheduleId, testDate,
                LocalTime.of(14, 0), LocalTime.of(15, 0));

        authenticateAs(2L, "groomer_lin", "林小暖", UserRole.GROOMER, 1L);

        // 1) alertConfirmed = false -> 50001 with zero persisted rows
        CheckupSubmitRequest unconfirmedReq = new CheckupSubmitRequest(
                false,
                CheckupSkinStatus.REDNESS,
                CheckupEarStatus.NORMAL,
                CheckupCoatStatus.NORMAL,
                CheckupMoodStatus.CALM,
                new BigDecimal("4.88"),
                true,
                "腹部泛红",
                Collections.emptyList()
        );
        assertThatThrownBy(() -> groomingCheckupService.submitCheckup(apptCommit.getId(), unconfirmedReq))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(ErrorCode.CHECKUP_ALERT_UNCONFIRMED));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM grooming_checkup WHERE appointment_id = ?", Integer.class, apptCommit.getId()))
                .isZero();

        // 2) Valid abnormal checkup commit -> verify all real MySQL tables atomically populated
        CheckupSubmitRequest validAbnormalReq = new CheckupSubmitRequest(
                true,
                CheckupSkinStatus.REDNESS,
                CheckupEarStatus.NORMAL,
                CheckupCoatStatus.NORMAL,
                CheckupMoodStatus.CALM,
                new BigDecimal("4.88"),
                true,
                "腹部皮肤轻度泛红，使用低敏香波洗浴并记录跟进",
                List.of("/uploads/checkup/g3a4.jpg")
        );
        CheckupSubmitVO vo = groomingCheckupService.submitCheckup(apptCommit.getId(), validAbnormalReq);
        createdCheckupIds.add(vo.checkupId());
        createdHealthRecordIds.add(vo.syncedHealthRecordId());
        createdHealthRecordIds.add(vo.syncedWeightRecordId());

        assertThat(vo.hasAbnormality()).isTrue();
        assertThat(vo.nextServiceStage()).isEqualTo(ServiceStage.WASHING.name());
        assertThat(vo.alertDispatched()).isTrue();

        GroomingCheckup persistedCheckup = groomingCheckupMapper.selectById(vo.checkupId());
        assertThat(persistedCheckup).isNotNull();
        assertThat(persistedCheckup.getSkinStatus()).isEqualTo(CheckupSkinStatus.REDNESS.name());
        assertThat(persistedCheckup.getHasAbnormality()).isEqualTo(1);
        assertThat(persistedCheckup.getFollowUpStatus()).isEqualTo(FollowUpStatus.PENDING.name());
        assertThat(persistedCheckup.getWeightKg()).isEqualByComparingTo("4.88");

        HealthRecord syncedCheckupRecord = healthRecordMapper.selectById(vo.syncedHealthRecordId());
        HealthRecord syncedWeightRecord = healthRecordMapper.selectById(vo.syncedWeightRecordId());
        assertThat(syncedCheckupRecord).isNotNull();
        assertThat(syncedCheckupRecord.getRecordType()).isEqualTo(HealthRecordType.GROOMING_CHECK.name());
        assertThat(syncedCheckupRecord.getSourceCheckupId()).isEqualTo(vo.checkupId());
        assertThat(syncedWeightRecord).isNotNull();
        assertThat(syncedWeightRecord.getRecordType()).isEqualTo(HealthRecordType.WEIGHT.name());
        assertThat(syncedWeightRecord.getWeightKg()).isEqualByComparingTo("4.88");
        assertThat(syncedWeightRecord.getSourceCheckupId()).isEqualTo(vo.checkupId());

        Pet reloadedPet = petMapper.selectById(petCommit.getId());
        assertThat(reloadedPet.getWeightKg()).isEqualByComparingTo("4.88");

        Appointment reloadedAppt = appointmentMapper.selectById(apptCommit.getId());
        assertThat(reloadedAppt.getServiceStage()).isEqualTo(ServiceStage.WASHING.name());

        Integer alertCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_notification WHERE category = 'HEALTH_ALERT' AND biz_type = 'CHECKUP' AND biz_id = ?",
                Integer.class, vo.checkupId()
        );
        assertThat(alertCount).isGreaterThanOrEqualTo(2); // owner + active admin(s)

        // 3) Transactional rollback atomicity: simulate failure during notification dispatch midway
        Pet petRollback = createTempDog(4L, "初检回滚犬", new BigDecimal("5.20"));
        Appointment apptRollback = insertPreCheckAppointment(4L, petRollback.getId(), 1L, scheduleId, testDate,
                LocalTime.of(15, 30), LocalTime.of(16, 30));

        CheckupSubmitRequest rollbackReq = new CheckupSubmitRequest(
                true,
                CheckupSkinStatus.REDNESS,
                CheckupEarStatus.DIRTY,
                CheckupCoatStatus.NORMAL,
                CheckupMoodStatus.NERVOUS,
                new BigDecimal("5.99"),
                true,
                "模拟异常回滚检验",
                Collections.emptyList()
        );

        try {
            doThrow(new RuntimeException("Simulated notification dispatch failure"))
                    .when(notificationService)
                    .send(eq(4L), eq(NotificationCategory.HEALTH_ALERT), any(), any(), eq("CHECKUP"), any(), any());

            assertThatThrownBy(() -> groomingCheckupService.submitCheckup(apptRollback.getId(), rollbackReq))
                    .isInstanceOf(RuntimeException.class)
                    .hasMessageContaining("Simulated notification dispatch failure");
        } finally {
            Mockito.reset(notificationService);
        }

        // Verify ZERO orphan rows remained in MySQL after transaction rollback
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM grooming_checkup WHERE appointment_id = ?", Integer.class, apptRollback.getId()))
                .isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM health_record WHERE pet_id = ?", Integer.class, petRollback.getId()))
                .isZero();
        assertThat(petMapper.selectById(petRollback.getId()).getWeightKg()).isEqualByComparingTo("5.20");
        assertThat(appointmentMapper.selectById(apptRollback.getId()).getServiceStage())
                .isEqualTo(ServiceStage.PRE_CHECK.name());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM appointment_stage_log WHERE appointment_id = ? AND to_stage = 'WASHING'",
                Integer.class, apptRollback.getId()))
                .isZero();
    }

    // ==================== G3-A5: Real MySQL Timeout Release & Reminder Idempotency ====================

    @Test
    @DisplayName("G3-A5: Real MySQL timeout scheduler releases expired PENDING_PAY order AND double reminder scan produces strictly 1 deduplicated notification")
    void g3a5_realMySqlTimeoutReleaseAndReminderDoubleScanIdempotency() {
        // Part 1: Expired PENDING_PAY appointment released by AppointmentTimeoutScheduler
        LocalDate testDate = LocalDate.now().plusDays(13);
        Long scheduleId = ensureWorkingSchedule(1L, testDate,
                LocalTime.of(9, 0), LocalTime.of(18, 0),
                LocalTime.of(12, 0), LocalTime.of(13, 0), 6);

        Appointment expiredAppt = new Appointment();
        expiredAppt.setOrderNo(OrderNoGenerator.nextOrderNo());
        expiredAppt.setOwnerId(4L);
        expiredAppt.setPetId(101L);
        expiredAppt.setGroomerId(1L);
        expiredAppt.setScheduleId(scheduleId);
        expiredAppt.setAppointmentDate(testDate);
        expiredAppt.setStartTime(LocalTime.of(9, 0));
        expiredAppt.setEndTime(LocalTime.of(10, 0));
        expiredAppt.setTotalDurationMinutes(60);
        expiredAppt.setTotalAmount(new BigDecimal("88.00"));
        expiredAppt.setStatus(AppointmentStatus.PENDING_PAY.name());
        expiredAppt.setServiceStage(ServiceStage.NONE.name());
        expiredAppt.setPayStatus(PayStatus.UNPAID.name());
        expiredAppt.setExpireAt(LocalDateTime.now().minusMinutes(5));
        expiredAppt.setRescheduleCount(0);
        expiredAppt.setCancelRequestStatus(CancelRequestStatus.NONE.name());
        expiredAppt.setReviewed(0);
        appointmentMapper.insert(expiredAppt);
        createdAppointmentIds.add(expiredAppt.getId());

        appointmentTimeoutScheduler.releaseExpiredPendingOrders();

        Appointment afterRelease = appointmentMapper.selectById(expiredAppt.getId());
        assertThat(afterRelease.getStatus()).isEqualTo(AppointmentStatus.CANCELLED.name());
        assertThat(afterRelease.getCancelledAt()).isNotNull();
        assertThat(afterRelease.getCancelReason()).contains("超时未支付");

        Integer stageLogCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM appointment_stage_log WHERE appointment_id = ? AND from_status = 'PENDING_PAY' AND to_status = 'CANCELLED' AND operator_role = 'SYSTEM'",
                Integer.class, expiredAppt.getId()
        );
        assertThat(stageLogCount).isEqualTo(1);
        assertThat(appointmentMapper.countGroomerOverlap(1L, testDate, LocalTime.of(9, 0), LocalTime.of(10, 0), null))
                .isZero();

        // Part 2: Double-scan reminder idempotency on pet 103 via uk_dedupe_key + INSERT IGNORE
        LocalDate dueDate = LocalDate.now().plusDays(2);
        HealthReminder reminder = new HealthReminder();
        reminder.setPetId(103L);
        reminder.setOwnerId(5L);
        reminder.setRecordType(HealthRecordType.DEWORM_EXTERNAL.name());
        reminder.setTitle("大黄 - 体外驱虫幂等测试提醒");
        reminder.setDueDate(dueDate);
        reminder.setAdvanceDays(7);
        reminder.setStatus(ReminderStatus.DUE_SOON.name());
        healthReminderMapper.insert(reminder);
        createdReminderIds.add(reminder.getId());

        String expectedDedupeKey = "REMINDER:" + reminder.getId() + ":DUE_SOON:" + dueDate;
        createdNotificationDedupeKeys.add(expectedDedupeKey);

        int firstDispatched = healthRecordService.scanAndDispatchReminders();
        int secondDispatched = healthRecordService.scanAndDispatchReminders();

        assertThat(firstDispatched).isGreaterThanOrEqualTo(1);
        assertThat(secondDispatched).isZero();

        Integer notificationCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_notification WHERE dedupe_key = ?",
                Integer.class, expectedDedupeKey
        );
        assertThat(notificationCount).isEqualTo(1);
    }

    // ==================== Helper Methods ====================

    private void authenticateAs(Long userId, String username, String nickname, UserRole role, Long groomerId) {
        LoginUser principal = new LoginUser(userId, username, nickname, role.name(), groomerId);
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                principal, null, List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))
        );
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private Long ensureWorkingSchedule(Long groomerId, LocalDate workDate,
                                       LocalTime start, LocalTime end,
                                       LocalTime breakStart, LocalTime breakEnd, int maxOrders) {
        GroomerSchedule existing = groomerScheduleMapper.selectRawByGroomerAndDate(groomerId, workDate);
        if (existing != null) {
            if (Integer.valueOf(1).equals(existing.getDeleted())
                    || !ScheduleStatus.WORKING.name().equals(existing.getStatus())) {
                jdbcTemplate.update(
                        "UPDATE groomer_schedule SET deleted = 0, status = 'WORKING', max_orders = ? WHERE id = ?",
                        maxOrders, existing.getId()
                );
            }
            return existing.getId();
        }
        GroomerSchedule schedule = new GroomerSchedule();
        schedule.setGroomerId(groomerId);
        schedule.setWorkDate(workDate);
        schedule.setStartTime(start);
        schedule.setEndTime(end);
        schedule.setBreakStartTime(breakStart);
        schedule.setBreakEndTime(breakEnd);
        schedule.setMaxOrders(maxOrders);
        schedule.setStatus(ScheduleStatus.WORKING.name());
        schedule.setRemark("Gate-3 IT temporary schedule");
        schedule.setVersion(0);
        groomerScheduleMapper.insert(schedule);
        createdScheduleIds.add(schedule.getId());
        return schedule.getId();
    }

    private Pet createTempDog(Long ownerId, String name, BigDecimal weightKg) {
        Pet pet = new Pet();
        pet.setOwnerId(ownerId);
        pet.setName(name);
        pet.setSpecies("DOG");
        pet.setBreed("泰迪");
        pet.setGender("FEMALE");
        pet.setWeightKg(weightKg);
        pet.setSizeLevel("SMALL");
        pet.setCoatType("LONG");
        pet.setNeutered(1);
        petMapper.insert(pet);
        createdPetIds.add(pet.getId());
        return pet;
    }

    private Appointment insertPreCheckAppointment(Long ownerId, Long petId, Long groomerId, Long scheduleId,
                                                  LocalDate date, LocalTime start, LocalTime end) {
        Appointment appt = new Appointment();
        appt.setOrderNo(OrderNoGenerator.nextOrderNo());
        appt.setOwnerId(ownerId);
        appt.setPetId(petId);
        appt.setGroomerId(groomerId);
        appt.setScheduleId(scheduleId);
        appt.setAppointmentDate(date);
        appt.setStartTime(start);
        appt.setEndTime(end);
        appt.setTotalDurationMinutes(60);
        appt.setTotalAmount(new BigDecimal("88.00"));
        appt.setStatus(AppointmentStatus.IN_SERVICE.name());
        appt.setServiceStage(ServiceStage.PRE_CHECK.name());
        appt.setPayStatus(PayStatus.PAID.name());
        appt.setPayTime(LocalDateTime.now().minusHours(1));
        appt.setVerifyCode(OrderNoGenerator.nextVerifyCode());
        appt.setRescheduleCount(0);
        appt.setCancelRequestStatus(CancelRequestStatus.NONE.name());
        appt.setReviewed(0);
        appointmentMapper.insert(appt);
        createdAppointmentIds.add(appt.getId());
        return appt;
    }

    private String placeholders(int count) {
        return Collections.nCopies(count, "?").stream().collect(Collectors.joining(","));
    }
}
