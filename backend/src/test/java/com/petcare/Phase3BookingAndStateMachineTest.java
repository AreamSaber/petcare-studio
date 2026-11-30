package com.petcare;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.petcare.common.api.ErrorCode;
import com.petcare.common.enums.AppointmentStatus;
import com.petcare.common.enums.CancelRequestStatus;
import com.petcare.common.enums.CoatType;
import com.petcare.common.enums.NotificationCategory;
import com.petcare.common.enums.PayStatus;
import com.petcare.common.enums.PetSizeLevel;
import com.petcare.common.enums.PetSpecies;
import com.petcare.common.enums.ScheduleStatus;
import com.petcare.common.enums.ServiceItemType;
import com.petcare.common.enums.ServiceStage;
import com.petcare.common.enums.UserRole;
import com.petcare.common.exception.BusinessException;
import com.petcare.dto.appointment.AppointmentDtos.AppointmentDetailVO;
import com.petcare.dto.appointment.AppointmentDtos.AvailableSlotsVO;
import com.petcare.dto.appointment.AppointmentDtos.CancelRequest;
import com.petcare.dto.appointment.AppointmentDtos.GroomerSlotsVO;
import com.petcare.dto.appointment.AppointmentDtos.QuoteRequest;
import com.petcare.dto.appointment.AppointmentDtos.QuoteVO;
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
import com.petcare.mapper.ServiceItemMapper;
import com.petcare.mapper.ServicePricingMapper;
import com.petcare.mapper.SysUserMapper;
import com.petcare.security.LoginUser;
import com.petcare.service.NotificationService;
import com.petcare.service.impl.AppointmentServiceImpl;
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
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class Phase3BookingAndStateMachineTest {

    @Mock
    private AppointmentMapper appointmentMapper;
    @Mock
    private AppointmentItemMapper appointmentItemMapper;
    @Mock
    private AppointmentStageLogMapper appointmentStageLogMapper;
    @Mock
    private AppointmentReviewMapper appointmentReviewMapper;
    @Mock
    private GroomingCheckupMapper groomingCheckupMapper;
    @Mock
    private GroomerScheduleMapper groomerScheduleMapper;
    @Mock
    private GroomerProfileMapper groomerProfileMapper;
    @Mock
    private PetMapper petMapper;
    @Mock
    private PetAlertTagMapper petAlertTagMapper;
    @Mock
    private ServiceItemMapper serviceItemMapper;
    @Mock
    private ServicePricingMapper servicePricingMapper;
    @Mock
    private SysUserMapper sysUserMapper;
    @Mock
    private NotificationService notificationService;

    private AppointmentServiceImpl appointmentService;

    @BeforeAll
    static void initMyBatisPlusLambdaCache() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, Appointment.class);
        TableInfoHelper.initTableInfo(assistant, AppointmentItem.class);
        TableInfoHelper.initTableInfo(assistant, AppointmentStageLog.class);
        TableInfoHelper.initTableInfo(assistant, AppointmentReview.class);
        TableInfoHelper.initTableInfo(assistant, GroomingCheckup.class);
        TableInfoHelper.initTableInfo(assistant, GroomerSchedule.class);
        TableInfoHelper.initTableInfo(assistant, GroomerProfile.class);
        TableInfoHelper.initTableInfo(assistant, Pet.class);
        TableInfoHelper.initTableInfo(assistant, PetAlertTag.class);
        TableInfoHelper.initTableInfo(assistant, ServiceItem.class);
        TableInfoHelper.initTableInfo(assistant, ServicePricing.class);
        TableInfoHelper.initTableInfo(assistant, SysUser.class);
    }

    @BeforeEach
    void setUp() {
        appointmentService = new AppointmentServiceImpl(
                appointmentMapper,
                appointmentItemMapper,
                appointmentStageLogMapper,
                appointmentReviewMapper,
                groomingCheckupMapper,
                groomerScheduleMapper,
                groomerProfileMapper,
                petMapper,
                petAlertTagMapper,
                serviceItemMapper,
                servicePricingMapper,
                sysUserMapper,
                notificationService
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    // ==================== Quote Calculation Tests ====================

    @Test
    @DisplayName("T3.1 Quote: DOG/SMALL/LONG + package + multiple addons computes exact total, duration, requiredSlots, and occupiedMinutes")
    void quoteCalculatesExactAmountDurationAndRequiredSlots() {
        authenticateAs(4L, "owner_su", UserRole.OWNER, null);

        Pet pet = buildPet(101L, 4L, "糯米", PetSpecies.DOG, PetSizeLevel.SMALL, CoatType.LONG);
        ServiceItem pkg = buildServiceItem(1L, "轻柔净护基础洗浴套餐", ServiceItemType.PACKAGE, "ALL", 1);
        ServiceItem addonEar = buildServiceItem(5L, "专业耳道深度清洁护理", ServiceItemType.ADDON, "ALL", 1);
        ServiceItem addonPaw = buildServiceItem(8L, "肉垫蜂蜡滋润修护", ServiceItemType.ADDON, "ALL", 1);

        ServicePricing pPkg = buildPricing(1L, "DOG", "SMALL", "LONG", "88.00", 60);
        ServicePricing pEar = buildPricing(5L, "DOG", "SMALL", "LONG", "28.00", 15);
        ServicePricing pPaw = buildPricing(8L, "DOG", "SMALL", "LONG", "25.00", 10);

        when(petMapper.selectById(101L)).thenReturn(pet);
        when(serviceItemMapper.selectById(1L)).thenReturn(pkg);
        when(serviceItemMapper.selectBatchIds(any())).thenReturn(List.of(addonEar, addonPaw));
        when(servicePricingMapper.selectList(any())).thenReturn(List.of(pPkg, pEar, pPaw));

        // Duplicate addon ID 5L should be deduplicated cleanly
        QuoteVO quote = appointmentService.quote(new QuoteRequest(101L, 1L, List.of(5L, 8L, 5L)));

        // 88.00 + 28.00 + 25.00 = 141.00; 60 + 15 + 10 = 85 min -> ceil(85/30) = 3 slots -> 90 occupiedMinutes
        assertThat(quote.petId()).isEqualTo(101L);
        assertThat(quote.species()).isEqualTo("DOG");
        assertThat(quote.sizeLevel()).isEqualTo("SMALL");
        assertThat(quote.coatType()).isEqualTo("LONG");
        assertThat(quote.items()).hasSize(3);
        assertThat(quote.totalAmount()).isEqualByComparingTo("141.00");
        assertThat(quote.totalDurationMinutes()).isEqualTo(85);
        assertThat(quote.requiredSlots()).isEqualTo(3);
        assertThat(quote.occupiedMinutes()).isEqualTo(90);
    }

    @Test
    @DisplayName("T3.1 Quote: Missing pricing or disabled/incompatible service throws SERVICE_UNAVAILABLE (40001)")
    void quoteMissingPricingOrUnavailableServiceThrows40001() {
        authenticateAs(4L, "owner_su", UserRole.OWNER, null);

        Pet dog = buildPet(101L, 4L, "糯米", PetSpecies.DOG, PetSizeLevel.SMALL, CoatType.LONG);
        when(petMapper.selectById(101L)).thenReturn(dog);

        // Case 1: Missing tier pricing for addon
        ServiceItem pkg = buildServiceItem(1L, "基础洗浴套餐", ServiceItemType.PACKAGE, "ALL", 1);
        ServiceItem addon = buildServiceItem(5L, "耳道清洁", ServiceItemType.ADDON, "ALL", 1);
        when(serviceItemMapper.selectById(1L)).thenReturn(pkg);
        when(serviceItemMapper.selectBatchIds(any())).thenReturn(List.of(addon));
        when(servicePricingMapper.selectList(any())).thenReturn(List.of(
                buildPricing(1L, "DOG", "SMALL", "LONG", "88.00", 60)
        ));

        assertBusinessError(
                () -> appointmentService.quote(new QuoteRequest(101L, 1L, List.of(5L))),
                ErrorCode.SERVICE_UNAVAILABLE, 40001, HttpStatus.BAD_REQUEST
        );

        // Case 2: Package is off-shelf (status = 0)
        ServiceItem disabledPkg = buildServiceItem(2L, "已下架套餐", ServiceItemType.PACKAGE, "DOG", 0);
        when(serviceItemMapper.selectById(2L)).thenReturn(disabledPkg);

        assertBusinessError(
                () -> appointmentService.quote(new QuoteRequest(101L, 2L, Collections.emptyList())),
                ErrorCode.SERVICE_UNAVAILABLE, 40001, HttpStatus.BAD_REQUEST
        );

        // Case 3: Package species incompatible (CAT package for DOG pet)
        ServiceItem catOnlyPkg = buildServiceItem(4L, "猫咪洗护", ServiceItemType.PACKAGE, "CAT", 1);
        when(serviceItemMapper.selectById(4L)).thenReturn(catOnlyPkg);

        assertBusinessError(
                () -> appointmentService.quote(new QuoteRequest(101L, 4L, Collections.emptyList())),
                ErrorCode.SERVICE_UNAVAILABLE, 40001, HttpStatus.BAD_REQUEST
        );
    }

    // ==================== 30-Minute Slot Grid Edge Case Tests ====================

    @Test
    @DisplayName("T3.1 Slots: Lunch break overlap, occupied active order, and maxOrders reached produce exact Chinese reasons")
    void availableSlotsHandlesBreakOverlapOccupiedOrderAndFullMaxOrders() {
        authenticateAs(4L, "owner_su", UserRole.OWNER, null);

        LocalDate futureDate = LocalDate.now().plusDays(3);
        Pet pet = buildPet(101L, 4L, "糯米", PetSpecies.DOG, PetSizeLevel.SMALL, CoatType.LONG);
        when(petMapper.selectById(101L)).thenReturn(pet);

        // Groomer 1: normal schedule 09:00-18:00, break 12:00-13:00, maxOrders=6, 1 active order at 10:00-11:30
        GroomerSchedule s1 = buildSchedule(10L, 1L, futureDate,
                LocalTime.of(9, 0), LocalTime.of(18, 0),
                LocalTime.of(12, 0), LocalTime.of(13, 0), 6);
        // Groomer 2: full schedule (maxOrders=2, 2 active orders)
        GroomerSchedule s2 = buildSchedule(11L, 2L, futureDate,
                LocalTime.of(10, 0), LocalTime.of(15, 0),
                LocalTime.of(12, 0), LocalTime.of(13, 0), 2);

        when(groomerScheduleMapper.selectList(any())).thenReturn(List.of(s1, s2));

        GroomerProfile gp1 = buildGroomer(1L, 2L, "ALL", 1);
        GroomerProfile gp2 = buildGroomer(2L, 3L, "DOG", 1);
        when(groomerProfileMapper.selectBatchIds(any())).thenReturn(List.of(gp1, gp2));

        SysUser u1 = buildUser(2L, "林小暖", UserRole.GROOMER, 1);
        SysUser u2 = buildUser(3L, "陈知远", UserRole.GROOMER, 1);
        when(sysUserMapper.selectBatchIds(any())).thenReturn(List.of(u1, u2));

        Appointment occupied1 = buildAppointment(2001L, 4L, 101L, 1L, 10L, futureDate,
                LocalTime.of(10, 0), LocalTime.of(11, 30), AppointmentStatus.CONFIRMED, PayStatus.PAID, 0);
        when(appointmentMapper.selectActiveByGroomerAndDate(1L, futureDate)).thenReturn(List.of(occupied1));

        Appointment g2Order1 = buildAppointment(2002L, 5L, 103L, 2L, 11L, futureDate,
                LocalTime.of(10, 0), LocalTime.of(11, 0), AppointmentStatus.CONFIRMED, PayStatus.PAID, 0);
        Appointment g2Order2 = buildAppointment(2003L, 5L, 103L, 2L, 11L, futureDate,
                LocalTime.of(13, 0), LocalTime.of(14, 0), AppointmentStatus.IN_SERVICE, PayStatus.PAID, 0);
        when(appointmentMapper.selectActiveByGroomerAndDate(2L, futureDate)).thenReturn(List.of(g2Order1, g2Order2));

        // 75 min -> requiredSlots = 3 -> occupiedMinutes = 90 min
        AvailableSlotsVO result = appointmentService.getAvailableSlots(futureDate, 101L, 75);

        assertThat(result.date()).isEqualTo(futureDate);
        assertThat(result.requiredSlots()).isEqualTo(3);
        assertThat(result.groomers()).hasSize(2);

        GroomerSlotsVO g1Slots = result.groomers().get(0);
        assertThat(g1Slots.remainingOrders()).isEqualTo(5);
        Map<String, TimeSlotVO> g1ByStart = g1Slots.slots().stream()
                .collect(Collectors.toMap(TimeSlotVO::startTime, Function.identity()));

        // 09:00-10:30 overlaps active order 10:00-11:30
        assertThat(g1ByStart.get("09:00").available()).isFalse();
        assertThat(g1ByStart.get("09:00").reason()).isEqualTo("时段已预约");
        assertThat(g1ByStart.get("10:00").available()).isFalse();
        assertThat(g1ByStart.get("10:00").reason()).isEqualTo("时段已预约");

        // 11:00-12:30 crosses lunch break 12:00-13:00 (checked before overlap!)
        assertThat(g1ByStart.get("11:00").available()).isFalse();
        assertThat(g1ByStart.get("11:00").reason()).isEqualTo("跨越午休时段");
        assertThat(g1ByStart.get("11:30").available()).isFalse();
        assertThat(g1ByStart.get("11:30").reason()).isEqualTo("跨越午休时段");
        assertThat(g1ByStart.get("12:30").available()).isFalse();
        assertThat(g1ByStart.get("12:30").reason()).isEqualTo("跨越午休时段");

        // 13:00-14:30 and 16:30-18:00 are available; 17:00 does not fit 90 min before 18:00
        assertThat(g1ByStart.get("13:00").available()).isTrue();
        assertThat(g1ByStart.get("13:00").reason()).isNull();
        assertThat(g1ByStart.get("16:30").available()).isTrue();
        assertThat(g1ByStart).doesNotContainKey("17:00");

        // Groomer 2 reached maxOrders (2/2): every slot marked "当日预约已满"
        GroomerSlotsVO g2Slots = result.groomers().get(1);
        assertThat(g2Slots.remainingOrders()).isZero();
        assertThat(g2Slots.slots()).isNotEmpty();
        assertThat(g2Slots.slots()).allSatisfy(slot -> {
            assertThat(slot.available()).isFalse();
            assertThat(slot.reason()).isEqualTo("当日预约已满");
        });
    }

    @Test
    @DisplayName("T3.1 Slots: Out-of-range date (past or > 14 days) throws INVALID_APPOINTMENT_DATE (40002)")
    void availableSlotsRejectsPastOrBeyond14Days() {
        authenticateAs(4L, "owner_su", UserRole.OWNER, null);

        LocalDate yesterday = LocalDate.now().minusDays(1);
        LocalDate day15 = LocalDate.now().plusDays(15);

        assertBusinessError(
                () -> appointmentService.getAvailableSlots(yesterday, 101L, 60),
                ErrorCode.INVALID_APPOINTMENT_DATE, 40002, HttpStatus.BAD_REQUEST
        );
        assertBusinessError(
                () -> appointmentService.getAvailableSlots(day15, 101L, 60),
                ErrorCode.INVALID_APPOINTMENT_DATE, 40002, HttpStatus.BAD_REQUEST
        );
    }

    // ==================== Self Cancel / Reschedule & State Machine Guard Tests ====================

    @Test
    @DisplayName("G3-B1: Self cancel within < 2h of start throws APPT_SELF_MODIFY_FORBIDDEN (40904)")
    void selfCancelWithinTwoHoursThrows40904() {
        authenticateAs(4L, "owner_su", UserRole.OWNER, null);

        LocalDateTime soonStart = LocalDateTime.now().plusMinutes(90);
        Appointment appt = buildAppointment(
                3001L, 4L, 101L, 1L, 10L,
                soonStart.toLocalDate(),
                soonStart.toLocalTime().withSecond(0).withNano(0),
                soonStart.toLocalTime().plusHours(1).withSecond(0).withNano(0),
                AppointmentStatus.CONFIRMED, PayStatus.PAID, 0
        );
        when(appointmentMapper.selectById(3001L)).thenReturn(appt);

        assertBusinessError(
                () -> appointmentService.cancelMyAppointment(3001L, new CancelRequest("临时有事")),
                ErrorCode.APPT_SELF_MODIFY_FORBIDDEN, 40904, HttpStatus.BAD_REQUEST
        );
        verify(appointmentMapper, never()).update(any(), any());
    }

    @Test
    @DisplayName("G3-B1: Self reschedule within < 2h OR 3rd reschedule (rescheduleCount == 2) throws APPT_SELF_MODIFY_FORBIDDEN (40904)")
    void selfRescheduleWithinTwoHoursOrThirdTimeThrows40904() {
        authenticateAs(4L, "owner_su", UserRole.OWNER, null);
        LocalDate newDate = LocalDate.now().plusDays(5);
        RescheduleRequest req = new RescheduleRequest(1L, newDate, LocalTime.of(15, 0));

        // Case 1: < 2h before original start
        LocalDateTime soonStart = LocalDateTime.now().plusMinutes(60);
        Appointment soonAppt = buildAppointment(
                3002L, 4L, 101L, 1L, 10L,
                soonStart.toLocalDate(),
                soonStart.toLocalTime().withSecond(0).withNano(0),
                soonStart.toLocalTime().plusHours(1).withSecond(0).withNano(0),
                AppointmentStatus.CONFIRMED, PayStatus.PAID, 0
        );
        when(appointmentMapper.selectById(3002L)).thenReturn(soonAppt);

        assertBusinessError(
                () -> appointmentService.reschedule(3002L, req),
                ErrorCode.APPT_SELF_MODIFY_FORBIDDEN, 40904, HttpStatus.BAD_REQUEST
        );

        // Case 2: rescheduleCount == 2 (3rd attempt), even though date is 4 days away
        Appointment maxedAppt = buildAppointment(
                3003L, 4L, 101L, 1L, 10L,
                LocalDate.now().plusDays(4),
                LocalTime.of(10, 0),
                LocalTime.of(11, 0),
                AppointmentStatus.CONFIRMED, PayStatus.PAID, 2
        );
        when(appointmentMapper.selectById(3003L)).thenReturn(maxedAppt);

        assertBusinessError(
                () -> appointmentService.reschedule(3003L, req),
                ErrorCode.APPT_SELF_MODIFY_FORBIDDEN, 40904, HttpStatus.BAD_REQUEST
        );

        verify(appointmentMapper, never()).update(any(), any());
    }

    @Test
    @DisplayName("G3-B1: Cancelling a COMPLETED appointment throws APPT_INVALID_TRANSITION (40903)")
    void cancelCompletedAppointmentThrows40903() {
        authenticateAs(4L, "owner_su", UserRole.OWNER, null);

        Appointment completed = buildAppointment(
                3004L, 4L, 101L, 1L, 10L,
                LocalDate.now().minusDays(1),
                LocalTime.of(10, 0),
                LocalTime.of(11, 0),
                AppointmentStatus.COMPLETED, PayStatus.PAID, 0
        );
        completed.setServiceStage(ServiceStage.FINISHED.name());
        when(appointmentMapper.selectById(3004L)).thenReturn(completed);

        assertBusinessError(
                () -> appointmentService.cancelMyAppointment(3004L, new CancelRequest("误操作")),
                ErrorCode.APPT_INVALID_TRANSITION, 40903, HttpStatus.CONFLICT
        );
        verify(appointmentMapper, never()).update(any(), any());
    }

    @Test
    @DisplayName("T3.1 Self Cancel: Cancelling CONFIRMED paid order >= 2h before start transitions to CANCELLED/REFUNDED and notifies owner & groomer")
    void selfCancelConfirmedOrderFarEnoughSucceedsWithRefund() {
        authenticateAs(4L, "owner_su", UserRole.OWNER, null);

        LocalDate futureDate = LocalDate.now().plusDays(3);
        Appointment confirmed = buildAppointment(
                3005L, 4L, 101L, 1L, 10L,
                futureDate, LocalTime.of(14, 0), LocalTime.of(15, 0),
                AppointmentStatus.CONFIRMED, PayStatus.PAID, 0
        );
        Appointment cancelledAfter = buildAppointment(
                3005L, 4L, 101L, 1L, 10L,
                futureDate, LocalTime.of(14, 0), LocalTime.of(15, 0),
                AppointmentStatus.CANCELLED, PayStatus.REFUNDED, 0
        );
        when(appointmentMapper.selectById(3005L)).thenReturn(confirmed, cancelledAfter);
        when(appointmentMapper.update(eq(null), any())).thenReturn(1);
        when(petMapper.selectById(101L)).thenReturn(buildPet(101L, 4L, "糯米", PetSpecies.DOG, PetSizeLevel.SMALL, CoatType.LONG));
        when(groomerProfileMapper.selectById(1L)).thenReturn(buildGroomer(1L, 2L, "ALL", 1));
        when(sysUserMapper.selectById(4L)).thenReturn(buildUser(4L, "苏晴", UserRole.OWNER, 1));
        when(sysUserMapper.selectById(2L)).thenReturn(buildUser(2L, "林小暖", UserRole.GROOMER, 1));
        when(appointmentItemMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(appointmentStageLogMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(groomingCheckupMapper.selectOne(any())).thenReturn(null);
        when(appointmentReviewMapper.selectOne(any())).thenReturn(null);

        AppointmentDetailVO detail = appointmentService.cancelMyAppointment(3005L, new CancelRequest("改天再洗"));

        assertThat(detail.status()).isEqualTo(AppointmentStatus.CANCELLED.name());
        assertThat(detail.payStatus()).isEqualTo(PayStatus.REFUNDED.name());

        ArgumentCaptor<AppointmentStageLog> logCaptor = ArgumentCaptor.forClass(AppointmentStageLog.class);
        verify(appointmentStageLogMapper, times(1)).insert(logCaptor.capture());
        assertThat(logCaptor.getValue().getFromStatus()).isEqualTo(AppointmentStatus.CONFIRMED.name());
        assertThat(logCaptor.getValue().getToStatus()).isEqualTo(AppointmentStatus.CANCELLED.name());
        verify(notificationService, times(1)).send(eq(4L), eq(NotificationCategory.APPOINTMENT), any(), any(), eq("APPOINTMENT"), eq(3005L), eq(null));
        verify(notificationService, times(1)).send(eq(2L), eq(NotificationCategory.APPOINTMENT), any(), any(), eq("APPOINTMENT"), eq(3005L), eq(null));
    }

    // ==================== Timeout Release Tests ====================

    @Test
    @DisplayName("G3-A5 Unit: releaseExpiredPendingOrders transitions expired PENDING_PAY order to CANCELLED and writes SYSTEM stage log")
    void releaseExpiredPendingOrdersCancelsAndWritesStageLog() {
        Appointment expired = buildAppointment(
                4001L, 4L, 101L, 1L, 10L,
                LocalDate.now().plusDays(2), LocalTime.of(10, 0), LocalTime.of(11, 0),
                AppointmentStatus.PENDING_PAY, PayStatus.UNPAID, 0
        );
        expired.setExpireAt(LocalDateTime.now().minusMinutes(5));

        when(appointmentMapper.selectExpiredPendingPay()).thenReturn(List.of(expired));
        when(appointmentMapper.update(eq(null), any())).thenReturn(1);

        int released = appointmentService.releaseExpiredPendingOrders();

        assertThat(released).isEqualTo(1);
        verify(appointmentMapper, times(1)).update(eq(null), any());

        ArgumentCaptor<AppointmentStageLog> logCaptor = ArgumentCaptor.forClass(AppointmentStageLog.class);
        verify(appointmentStageLogMapper, times(1)).insert(logCaptor.capture());
        AppointmentStageLog stageLog = logCaptor.getValue();
        assertThat(stageLog.getAppointmentId()).isEqualTo(4001L);
        assertThat(stageLog.getFromStatus()).isEqualTo(AppointmentStatus.PENDING_PAY.name());
        assertThat(stageLog.getToStatus()).isEqualTo(AppointmentStatus.CANCELLED.name());
        assertThat(stageLog.getOperatorId()).isNull();
        assertThat(stageLog.getOperatorRole()).isEqualTo("SYSTEM");
        assertThat(stageLog.getNote()).contains("超时未支付");
    }

    // ==================== Helpers ====================

    private void authenticateAs(Long userId, String username, UserRole role, Long groomerId) {
        LoginUser principal = new LoginUser(userId, username, username, role.name(), groomerId);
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

    private Pet buildPet(Long id, Long ownerId, String name, PetSpecies species, PetSizeLevel size, CoatType coat) {
        Pet p = new Pet();
        p.setId(id);
        p.setOwnerId(ownerId);
        p.setName(name);
        p.setSpecies(species.name());
        p.setBreed("泰迪");
        p.setGender("FEMALE");
        p.setWeightKg(new BigDecimal("4.50"));
        p.setSizeLevel(size.name());
        p.setCoatType(coat.name());
        p.setNeutered(1);
        return p;
    }

    private ServiceItem buildServiceItem(Long id, String name, ServiceItemType type, String species, int status) {
        ServiceItem s = new ServiceItem();
        s.setId(id);
        s.setName(name);
        s.setItemType(type.name());
        s.setApplicableSpecies(species);
        s.setStatus(status);
        return s;
    }

    private ServicePricing buildPricing(Long serviceId, String species, String size, String coat, String price, int duration) {
        ServicePricing sp = new ServicePricing();
        sp.setServiceId(serviceId);
        sp.setSpecies(species);
        sp.setSizeLevel(size);
        sp.setCoatType(coat);
        sp.setPrice(new BigDecimal(price));
        sp.setDurationMinutes(duration);
        sp.setEnabled(1);
        return sp;
    }

    private GroomerSchedule buildSchedule(Long id, Long groomerId, LocalDate workDate,
                                          LocalTime start, LocalTime end,
                                          LocalTime breakStart, LocalTime breakEnd, int maxOrders) {
        GroomerSchedule s = new GroomerSchedule();
        s.setId(id);
        s.setGroomerId(groomerId);
        s.setWorkDate(workDate);
        s.setStartTime(start);
        s.setEndTime(end);
        s.setBreakStartTime(breakStart);
        s.setBreakEndTime(breakEnd);
        s.setMaxOrders(maxOrders);
        s.setStatus(ScheduleStatus.WORKING.name());
        return s;
    }

    private GroomerProfile buildGroomer(Long id, Long userId, String specialty, int workStatus) {
        GroomerProfile gp = new GroomerProfile();
        gp.setId(id);
        gp.setUserId(userId);
        gp.setEmployeeNo("G00" + id);
        gp.setTitle("资深洗护师");
        gp.setSpecialtySpecies(specialty);
        gp.setAvgRating(new BigDecimal("4.95"));
        gp.setWorkStatus(workStatus);
        return gp;
    }

    private SysUser buildUser(Long id, String nickname, UserRole role, int status) {
        SysUser u = new SysUser();
        u.setId(id);
        u.setUsername("user_" + id);
        u.setNickname(nickname);
        u.setPhone("1390000000" + id);
        u.setRole(role.name());
        u.setStatus(status);
        return u;
    }

    private Appointment buildAppointment(Long id, Long ownerId, Long petId, Long groomerId, Long scheduleId,
                                         LocalDate date, LocalTime start, LocalTime end,
                                         AppointmentStatus status, PayStatus payStatus, int rescheduleCount) {
        Appointment a = new Appointment();
        a.setId(id);
        a.setOrderNo("PC20261201000" + id);
        a.setOwnerId(ownerId);
        a.setPetId(petId);
        a.setGroomerId(groomerId);
        a.setScheduleId(scheduleId);
        a.setAppointmentDate(date);
        a.setStartTime(start);
        a.setEndTime(end);
        a.setTotalDurationMinutes(60);
        a.setTotalAmount(new BigDecimal("88.00"));
        a.setStatus(status.name());
        a.setServiceStage(ServiceStage.NONE.name());
        a.setPayStatus(payStatus.name());
        a.setRescheduleCount(rescheduleCount);
        a.setCancelRequestStatus(CancelRequestStatus.NONE.name());
        a.setReviewed(0);
        return a;
    }
}
