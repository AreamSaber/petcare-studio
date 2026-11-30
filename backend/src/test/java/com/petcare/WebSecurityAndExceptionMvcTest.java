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
import com.petcare.controller.AdminScheduleController;
import com.petcare.controller.AdminServiceController;
import com.petcare.controller.AuthController;
import com.petcare.controller.PetController;
import com.petcare.entity.GroomerProfile;
import com.petcare.entity.SysUser;
import com.petcare.mapper.GroomerProfileMapper;
import com.petcare.mapper.SysUserMapper;
import com.petcare.security.JwtAuthenticationFilter;
import com.petcare.security.RestAccessDeniedHandler;
import com.petcare.security.RestAuthenticationEntryPoint;
import com.petcare.service.AdminServiceCatalogService;
import com.petcare.service.AuthService;
import com.petcare.service.PetService;
import com.petcare.service.ScheduleService;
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
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {
        AdminServiceController.class,
        AdminScheduleController.class,
        PetController.class,
        AuthController.class
})
@ContextConfiguration(classes = {
        WebSecurityAndExceptionMvcTest.MinimalMvcSecurityApp.class,
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        GlobalExceptionHandler.class,
        JacksonConfig.class,
        AdminServiceController.class,
        AdminScheduleController.class,
        PetController.class,
        AuthController.class
})
class WebSecurityAndExceptionMvcTest {

    private static final String TEST_JWT_SECRET =
            "PetCareStudioMvcSecurityTestSecretKeyAtLeast32Chars2026!";

    @SpringBootConfiguration
    @EnableAutoConfiguration(exclude = {DataSourceAutoConfiguration.class})
    static class MinimalMvcSecurityApp {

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
    private AdminServiceCatalogService adminServiceCatalogService;

    @MockBean
    private ScheduleService scheduleService;

    @MockBean
    private PetService petService;

    @MockBean
    private AuthService authService;

    @BeforeAll
    static void initMyBatisPlusLambdaCache() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, GroomerProfile.class);
    }

    // ==================== GlobalExceptionHandler Tests (G2-B5) ====================

    @Test
    @DisplayName("G2-B5: Malformed JSON returns HTTP 400, code 10001, and leaks no stack/framework class names")
    void malformedJsonReturns400AndCode10001WithoutStackLeak() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"account\": \"owner01\", invalid-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(10001))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andReturn();

        assertNoFrameworkLeak(result);
    }

    @Test
    @DisplayName("G2-B5: Missing required fields return HTTP 400, code 10001, and leak no stack/framework class names")
    void missingRequiredFieldsReturns400AndCode10001WithoutStackLeak() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(10001))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andReturn();

        assertNoFrameworkLeak(result);
    }

    @Test
    @DisplayName("G2-B5: Invalid enum value returns HTTP 400, code 10001, and leaks no stack/framework class names")
    void invalidEnumValueReturns400AndCode10001WithoutStackLeak() throws Exception {
        String ownerToken = stubUserAndIssueAccessToken(100L, "owner01", UserRole.OWNER);

        String invalidEnumJson = """
                {
                  "name": "小黑",
                  "species": "DRAGON",
                  "breed": "中华田园犬",
                  "weightKg": 8.50,
                  "coatType": "SHORT"
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/v1/pets")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidEnumJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(10001))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andReturn();

        assertNoFrameworkLeak(result);
    }

    @Test
    @DisplayName("G2-B5: Unhandled runtime exception returns HTTP 500, code 99999, without leaking exception details")
    void unhandledExceptionReturns500WithoutStackLeak() throws Exception {
        when(authService.login(any()))
                .thenThrow(new RuntimeException("java.sql.SQLException: org.springframework.jdbc failure"));

        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"account\":\"owner01\",\"password\":\"PetCare@2026\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value(99999))
                .andReturn();

        assertNoFrameworkLeak(result);
    }

    // ==================== RBAC & SecurityConfig @PreAuthorize Tests (G2-A4) ====================

    @Test
    @DisplayName("G2-A4: OWNER calling GET /api/v1/admin/services is rejected with HTTP 403 and code 20003")
    void ownerCannotAccessAdminServices() throws Exception {
        String ownerToken = stubUserAndIssueAccessToken(100L, "owner01", UserRole.OWNER);

        MvcResult result = mockMvc.perform(get("/api/v1/admin/services")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(20003))
                .andReturn();

        assertNoFrameworkLeak(result);
    }

    @Test
    @DisplayName("G2-A4: OWNER calling GET /api/v1/admin/schedules is rejected with HTTP 403 and code 20003")
    void ownerCannotAccessAdminSchedules() throws Exception {
        String ownerToken = stubUserAndIssueAccessToken(100L, "owner01", UserRole.OWNER);

        MvcResult result = mockMvc.perform(get("/api/v1/admin/schedules")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(20003))
                .andReturn();

        assertNoFrameworkLeak(result);
    }

    @Test
    @DisplayName("G2-A4: GROOMER calling GET /api/v1/admin/services is rejected with HTTP 403 and code 20003")
    void groomerCannotAccessAdminServices() throws Exception {
        String groomerToken = stubUserAndIssueAccessToken(200L, "groomer01", UserRole.GROOMER);
        GroomerProfile gp = new GroomerProfile();
        gp.setId(10L);
        gp.setUserId(200L);
        when(groomerProfileMapper.selectOne(any())).thenReturn(gp);

        MvcResult result = mockMvc.perform(get("/api/v1/admin/services")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + groomerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(20003))
                .andReturn();

        assertNoFrameworkLeak(result);
    }

    @Test
    @DisplayName("G2-A4: ADMIN calling /api/v1/admin/services and /api/v1/admin/schedules succeeds with HTTP 200 and code 0")
    void adminCanAccessAdminEndpoints() throws Exception {
        String adminToken = stubUserAndIssueAccessToken(1L, "admin", UserRole.ADMIN);
        when(adminServiceCatalogService.listServices(any(), any(), any(), any())).thenReturn(Collections.emptyList());
        when(scheduleService.listAdminSchedules(any(), any(), any())).thenReturn(Collections.emptyList());

        mockMvc.perform(get("/api/v1/admin/services")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(get("/api/v1/admin/schedules")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
    }

    @Test
    @DisplayName("G2-A4: Unauthenticated request or REFRESH token on protected endpoint returns HTTP 401 and code 20001")
    void unauthenticatedOrRefreshTokenReturns401AndCode20001() throws Exception {
        mockMvc.perform(get("/api/v1/admin/services"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(20001));

        String refreshToken = jwtUtils.generateRefreshToken(1L, "admin", UserRole.ADMIN.name());
        mockMvc.perform(get("/api/v1/admin/services")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + refreshToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(20001));
    }

    @Test
    @DisplayName("G2-A4 & G2-A3: BusinessException FORBIDDEN (20003) and ACCOUNT_LOCKED (20005/423) map to exact HTTP statuses")
    void businessExceptionsMapToExactHttpStatuses() throws Exception {
        String ownerToken = stubUserAndIssueAccessToken(100L, "owner01", UserRole.OWNER);
        when(petService.getPetDetail(999L)).thenThrow(new BusinessException(ErrorCode.FORBIDDEN));

        mockMvc.perform(get("/api/v1/pets/999")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(20003));

        when(authService.login(any())).thenThrow(new BusinessException(ErrorCode.ACCOUNT_LOCKED));
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"account\":\"owner01\",\"password\":\"WrongPass123\"}"))
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.code").value(20005));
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

    private void assertNoFrameworkLeak(MvcResult result) throws Exception {
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(body)
                .doesNotContain("java.")
                .doesNotContain("org.springframework")
                .doesNotContain("com.fasterxml");
    }
}
