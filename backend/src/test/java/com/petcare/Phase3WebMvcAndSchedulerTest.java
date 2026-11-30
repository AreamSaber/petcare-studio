package com.petcare;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.petcare.common.api.ErrorCode;
import com.petcare.common.enums.UserRole;
import com.petcare.common.exception.BusinessException;
import com.petcare.common.exception.GlobalExceptionHandler;
import com.petcare.common.util.JwtUtils;
import com.petcare.config.JacksonConfig;
import com.petcare.config.SecurityConfig;
import com.petcare.controller.AdminDashboardController;
import com.petcare.controller.AppointmentController;
import com.petcare.controller.GroomerWorkbenchController;
import com.petcare.controller.HealthRecordController;
import com.petcare.controller.ReviewController;
import com.petcare.dto.checkup.GroomerWorkbenchDtos.GroomerDashboardVO;
import com.petcare.dto.ops.ReviewAndAdminDtos.DashboardOverviewVO;
import com.petcare.entity.GroomerProfile;
import com.petcare.entity.SysUser;
import com.petcare.mapper.GroomerProfileMapper;
import com.petcare.mapper.SysUserMapper;
import com.petcare.scheduler.AppointmentTimeoutScheduler;
import com.petcare.scheduler.HealthReminderScheduler;
import com.petcare.security.JwtAuthenticationFilter;
import com.petcare.security.RestAccessDeniedHandler;
import com.petcare.security.RestAuthenticationEntryPoint;
import com.petcare.service.AppointmentService;
import com.petcare.service.GroomingCheckupService;
import com.petcare.service.HealthRecordService;
import com.petcare.service.ReviewAndAdminService;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {
        AppointmentController.class,
        GroomerWorkbenchController.class,
        HealthRecordController.class,
        ReviewController.class,
        AdminDashboardController.class
})
@ContextConfiguration(classes = {
        Phase3WebMvcAndSchedulerTest.MinimalPhase3MvcApp.class,
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        GlobalExceptionHandler.class,
        JacksonConfig.class,
        AppointmentController.class,
        GroomerWorkbenchController.class,
        HealthRecordController.class,
        ReviewController.class,
        AdminDashboardController.class
})
class Phase3WebMvcAndSchedulerTest {

    private static final String TEST_JWT_SECRET =
            "PetCareStudioPhase3MvcTestSecretKeyAtLeast32Chars2026!";

    @SpringBootConfiguration
    @EnableAutoConfiguration(exclude = {DataSourceAutoConfiguration.class})
    static class MinimalPhase3MvcApp {
        @Bean
        JwtUtils jwtUtils() {
            return new JwtUtils(TEST_JWT_SECRET, 7200L, 604800L);
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtUtils jwtUtils;

    @MockBean
    private SysUserMapper sysUserMapper;
    @MockBean
    private GroomerProfileMapper groomerProfileMapper;
    @MockBean
    private AppointmentService appointmentService;
    @MockBean
    private GroomingCheckupService groomingCheckupService;
    @MockBean
    private HealthRecordService healthRecordService;
    @MockBean
    private ReviewAndAdminService reviewAndAdminService;

    @BeforeAll
    static void initMyBatisPlusLambdaCache() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, GroomerProfile.class);
    }

    // ==================== G3-B2: Checkup Health Record Readonly HTTP Contract ====================

    @Test
    @DisplayName("G3-B2: OWNER PUT/DELETE on checkup-synced health record returns HTTP 403 and code 50003")
    void ownerModifyOrDeleteCheckupHealthRecordReturns403AndCode50003() throws Exception {
        String ownerToken = stubUserAndIssueAccessToken(4L, "owner_su", UserRole.OWNER);

        when(healthRecordService.updateHealthRecord(eq(101L), eq(807L), any()))
                .thenThrow(new BusinessException(ErrorCode.HEALTH_RECORD_READONLY));
        doThrow(new BusinessException(ErrorCode.HEALTH_RECORD_READONLY))
                .when(healthRecordService).deleteHealthRecord(101L, 807L);

        String validBody = """
                {
                  "recordType": "GROOMING_CHECK",
                  "title": "尝试修改门店初检",
                  "recordDate": "2026-11-30"
                }
                """;

        mockMvc.perform(put("/api/v1/pets/101/health-records/807")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(50003));

        mockMvc.perform(delete("/api/v1/pets/101/health-records/807")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(50003));
    }

    // ==================== G3-B1: ErrorCode -> HTTP Status Contract ====================

    @Test
    @DisplayName("G3-B1: Phase 3 business error codes map to exact HTTP statuses (50001/50002/40903/40904/50004)")
    void phase3BusinessExceptionsMapToExactHttpStatuses() throws Exception {
        String ownerToken = stubUserAndIssueAccessToken(4L, "owner_su", UserRole.OWNER);
        String groomerToken = stubGroomerAndIssueAccessToken(2L, "groomer_lin", 1L);

        // 40904 -> HTTP 400
        when(appointmentService.cancelMyAppointment(eq(3001L), any()))
                .thenThrow(new BusinessException(ErrorCode.APPT_SELF_MODIFY_FORBIDDEN));
        mockMvc.perform(post("/api/v1/appointments/3001/cancel")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"临时取消\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40904));

        // 50004 -> HTTP 409
        when(reviewAndAdminService.submitReview(eq(1001L), any()))
                .thenThrow(new BusinessException(ErrorCode.REVIEW_ALREADY_SUBMITTED));
        mockMvc.perform(post("/api/v1/appointments/1001/review")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"serviceRating\":5,\"groomerRating\":5,\"content\":\"好评\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(50004));

        // 50001 -> HTTP 400
        when(groomingCheckupService.advanceStage(eq(5010L), any()))
                .thenThrow(new BusinessException(ErrorCode.CHECKUP_ALERT_UNCONFIRMED));
        mockMvc.perform(post("/api/v1/groomer/appointments/5010/stage")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + groomerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetStage\":\"WASHING\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(50001));

        // 50002 -> HTTP 409
        when(groomingCheckupService.advanceStage(eq(5011L), any()))
                .thenThrow(new BusinessException(ErrorCode.CHECKUP_UNSUITABLE_FOR_WASH));
        mockMvc.perform(post("/api/v1/groomer/appointments/5011/stage")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + groomerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetStage\":\"WASHING\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(50002));

        // 40903 -> HTTP 409
        when(groomingCheckupService.advanceStage(eq(5012L), any()))
                .thenThrow(new BusinessException(ErrorCode.APPT_INVALID_TRANSITION));
        mockMvc.perform(post("/api/v1/groomer/appointments/5012/stage")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + groomerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetStage\":\"READY_PICKUP\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(40903));
    }

    // ==================== Phase 3 RBAC Isolation ====================

    @Test
    @DisplayName("Phase 3 RBAC: Role boundaries enforced across groomer workbench, admin dashboard, and owner booking")
    void phase3RoleBoundariesEnforced() throws Exception {
        String ownerToken = stubUserAndIssueAccessToken(4L, "owner_su", UserRole.OWNER);
        String groomerToken = stubGroomerAndIssueAccessToken(2L, "groomer_lin", 1L);
        String adminToken = stubUserAndIssueAccessToken(1L, "admin", UserRole.ADMIN);

        // OWNER cannot access groomer workbench or admin dashboard
        mockMvc.perform(get("/api/v1/groomer/dashboard")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(20003));

        mockMvc.perform(get("/api/v1/admin/dashboard/overview")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(20003));

        // GROOMER cannot access admin dashboard, CAN access groomer dashboard
        mockMvc.perform(get("/api/v1/admin/dashboard/overview")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + groomerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(20003));

        when(groomingCheckupService.getGroomerDashboard()).thenReturn(
                new GroomerDashboardVO(1, 0, 2, new BigDecimal("4.95"), 128, Collections.emptyList())
        );
        mockMvc.perform(get("/api/v1/groomer/dashboard")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + groomerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.todayPendingCount").value(1));

        // ADMIN can access admin dashboard overview
        when(reviewAndAdminService.getDashboardOverview()).thenReturn(
                new DashboardOverviewVO(2, 1, new BigDecimal("188.00"), 1, 1,
                        Collections.emptyList(), Collections.emptyList(), Collections.emptyList(),
                        Collections.emptyList(), Collections.emptyList())
        );
        mockMvc.perform(get("/api/v1/admin/dashboard/overview")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.todayAppointmentCount").value(2));
    }

    // ==================== Scheduler Delegation & Resilience Tests ====================

    @Test
    @DisplayName("G3-A5 Unit: AppointmentTimeoutScheduler and HealthReminderScheduler delegate cleanly and isolate errors")
    void schedulersDelegateAndIsolateExceptions() {
        AppointmentService mockApptService = mock(AppointmentService.class);
        AppointmentTimeoutScheduler timeoutScheduler = new AppointmentTimeoutScheduler(mockApptService);

        when(mockApptService.releaseExpiredPendingOrders()).thenReturn(2);
        timeoutScheduler.releaseExpiredPendingOrders();
        verify(mockApptService, times(1)).releaseExpiredPendingOrders();

        when(mockApptService.releaseExpiredPendingOrders()).thenThrow(new RuntimeException("DB transient glitch"));
        assertThatCode(timeoutScheduler::releaseExpiredPendingOrders).doesNotThrowAnyException();

        HealthRecordService mockHealthService = mock(HealthRecordService.class);
        HealthReminderScheduler reminderScheduler = new HealthReminderScheduler(mockHealthService);

        when(mockHealthService.scanAndDispatchReminders()).thenReturn(3);
        reminderScheduler.scheduledDailyScan();
        reminderScheduler.onApplicationReady();
        verify(mockHealthService, times(2)).scanAndDispatchReminders();

        when(mockHealthService.scanAndDispatchReminders()).thenThrow(new RuntimeException("Transient DB error"));
        assertThat(reminderScheduler.runSweep("TEST_FAILURE")).isZero();
    }

    private String stubUserAndIssueAccessToken(Long userId, String username, UserRole role) {
        SysUser user = new SysUser();
        user.setId(userId);
        user.setUsername(username);
        user.setNickname(username);
        user.setRole(role.name());
        user.setStatus(1);
        when(sysUserMapper.selectById(userId)).thenReturn(user);
        return jwtUtils.generateAccessToken(userId, username, role.name());
    }

    private String stubGroomerAndIssueAccessToken(Long userId, String username, Long groomerId) {
        String token = stubUserAndIssueAccessToken(userId, username, UserRole.GROOMER);
        GroomerProfile gp = new GroomerProfile();
        gp.setId(groomerId);
        gp.setUserId(userId);
        when(groomerProfileMapper.selectOne(any())).thenReturn(gp);
        return token;
    }
}
