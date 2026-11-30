package com.petcare;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.petcare.aspect.AuditLog;
import com.petcare.aspect.OperationLogAspect;
import com.petcare.common.api.ErrorCode;
import com.petcare.common.enums.UserRole;
import com.petcare.common.exception.BusinessException;
import com.petcare.common.util.JwtUtils;
import com.petcare.dto.auth.LoginRequest;
import com.petcare.dto.auth.RefreshTokenRequest;
import com.petcare.dto.auth.RegisterRequest;
import com.petcare.entity.GroomerProfile;
import com.petcare.entity.SysOperationLog;
import com.petcare.entity.SysUser;
import com.petcare.mapper.GroomerProfileMapper;
import com.petcare.mapper.SysOperationLogMapper;
import com.petcare.mapper.SysUserMapper;
import com.petcare.security.LoginUser;
import com.petcare.service.impl.AuthServiceImpl;
import com.petcare.vo.auth.AuthTokenVO;
import io.jsonwebtoken.Claims;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.aspectj.lang.ProceedingJoinPoint;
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
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthAndSecurityTest {

    private static final String TEST_JWT_SECRET =
            "PetCareStudioUnitTestSecretKeyAtLeast32BytesLong2026!";

    @Mock
    private SysUserMapper sysUserMapper;

    @Mock
    private GroomerProfileMapper groomerProfileMapper;

    @Mock
    private SysOperationLogMapper operationLogMapper;

    private PasswordEncoder passwordEncoder;
    private JwtUtils jwtUtils;
    private AuthServiceImpl authService;
    private OperationLogAspect operationLogAspect;

    @BeforeAll
    static void initMyBatisPlusLambdaCache() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, SysUser.class);
        TableInfoHelper.initTableInfo(assistant, GroomerProfile.class);
    }

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder(4);
        jwtUtils = new JwtUtils(TEST_JWT_SECRET, 7200L, 604800L);
        authService = new AuthServiceImpl(sysUserMapper, groomerProfileMapper, passwordEncoder, jwtUtils);
        operationLogAspect = new OperationLogAspect(operationLogMapper, new ObjectMapper());
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    @DisplayName("G2-A3: Register rejects duplicate username or phone with USER_ALREADY_EXISTS (20007)")
    void registerDuplicateUsernameOrPhoneThrowsUserAlreadyExists() {
        when(sysUserMapper.selectCount(any())).thenReturn(1L);

        RegisterRequest request = new RegisterRequest();
        request.setUsername("owner_dup");
        request.setPhone("13800138001");
        request.setPassword("PetCare2026");
        request.setNickname("重名用户");

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getErrorCode()).isEqualTo(ErrorCode.USER_ALREADY_EXISTS);
                    assertThat(be.getErrorCode().getCode()).isEqualTo(20007);
                    assertThat(be.getErrorCode().getHttpStatus()).isEqualTo(HttpStatus.CONFLICT);
                });

        verify(sysUserMapper, never()).insert(any(SysUser.class));
    }

    @Test
    @DisplayName("G2-A3: Register creates enabled OWNER user and returns valid JWT token pair")
    void registerSuccessCreatesOwnerAndIssuesTokens() {
        when(sysUserMapper.selectCount(any())).thenReturn(0L);
        when(sysUserMapper.insert(any(SysUser.class))).thenAnswer(inv -> {
            SysUser u = inv.getArgument(0);
            u.setId(101L);
            return 1;
        });

        RegisterRequest request = new RegisterRequest();
        request.setUsername("new_owner");
        request.setPhone("13900139001");
        request.setPassword("PetCare2026");
        request.setNickname("新宠物主");

        AuthTokenVO vo = authService.register(request);

        ArgumentCaptor<SysUser> userCaptor = ArgumentCaptor.forClass(SysUser.class);
        verify(sysUserMapper).insert(userCaptor.capture());
        SysUser saved = userCaptor.getValue();
        assertThat(saved.getRole()).isEqualTo(UserRole.OWNER.name());
        assertThat(saved.getStatus()).isEqualTo(1);
        assertThat(passwordEncoder.matches("PetCare2026", saved.getPasswordHash())).isTrue();

        assertThat(vo.getAccessToken()).isNotBlank();
        assertThat(vo.getRefreshToken()).isNotBlank();
        assertThat(vo.getExpiresIn()).isEqualTo(7200L);
        assertThat(jwtUtils.parseClaims(vo.getAccessToken()).get("tokenType", String.class))
                .isEqualTo(JwtUtils.TOKEN_TYPE_ACCESS);
        assertThat(jwtUtils.parseClaims(vo.getRefreshToken()).get("tokenType", String.class))
                .isEqualTo(JwtUtils.TOKEN_TYPE_REFRESH);
    }

    @Test
    @DisplayName("G2-A3: Wrong password 5 times throws INVALID_CREDENTIALS (20004) 4 times then ACCOUNT_LOCKED (20005, HTTP 423)")
    @SuppressWarnings("unchecked")
    void loginWrongPasswordFiveTimesLocksAccountOnFifthAttempt() {
        SysUser user = buildActiveOwner(10L, "owner_lock", "CorrectPass1");
        when(sysUserMapper.selectOne(any())).thenReturn(user);

        // Simulate DB persisting loginFailCount and lockUntil on each failed attempt
        when(sysUserMapper.update(isNull(), any(LambdaUpdateWrapper.class))).thenAnswer(inv -> {
            LambdaUpdateWrapper<SysUser> wrapper = inv.getArgument(1);
            Integer updatedFailCount = (Integer) extractSetParam(wrapper, "login_fail_count");
            LocalDateTime updatedLockUntil = (LocalDateTime) extractSetParam(wrapper, "lock_until");
            user.setLoginFailCount(updatedFailCount);
            user.setLockUntil(updatedLockUntil);
            return 1;
        });

        LoginRequest wrongReq = new LoginRequest();
        wrongReq.setAccount("owner_lock");
        wrongReq.setPassword("WrongPass999");

        // Attempts 1 through 4: INVALID_CREDENTIALS (20004) and lockUntil remains null
        for (int attempt = 1; attempt <= 4; attempt++) {
            int expectedFailCount = attempt;
            assertThatThrownBy(() -> authService.login(wrongReq))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        BusinessException be = (BusinessException) ex;
                        assertThat(be.getErrorCode()).isEqualTo(ErrorCode.INVALID_CREDENTIALS);
                        assertThat(be.getErrorCode().getCode()).isEqualTo(20004);
                        assertThat(be.getErrorCode().getHttpStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    });
            assertThat(user.getLoginFailCount()).isEqualTo(expectedFailCount);
            assertThat(user.getLockUntil()).isNull();
        }

        // 5th attempt: sets lockUntil ~10 minutes ahead and throws ACCOUNT_LOCKED (20005, HTTP 423)
        LocalDateTime beforeFifthAttempt = LocalDateTime.now();
        assertThatThrownBy(() -> authService.login(wrongReq))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getErrorCode()).isEqualTo(ErrorCode.ACCOUNT_LOCKED);
                    assertThat(be.getErrorCode().getCode()).isEqualTo(20005);
                    assertThat(be.getErrorCode().getHttpStatus()).isEqualTo(HttpStatus.LOCKED);
                });
        LocalDateTime afterFifthAttempt = LocalDateTime.now();

        assertThat(user.getLoginFailCount()).isEqualTo(5);
        assertThat(user.getLockUntil())
                .isNotNull()
                .isAfter(beforeFifthAttempt.plusMinutes(9))
                .isBefore(afterFifthAttempt.plusMinutes(11));

        verify(sysUserMapper, times(5)).update(isNull(), any(LambdaUpdateWrapper.class));
    }

    @Test
    @DisplayName("G2-A3: Login rejects account already locked with future lockUntil (20005, HTTP 423)")
    void loginWhenAccountAlreadyLockedThrowsAccountLocked() {
        SysUser lockedUser = buildActiveOwner(11L, "locked_user", "CorrectPass1");
        lockedUser.setLoginFailCount(5);
        lockedUser.setLockUntil(LocalDateTime.now().plusMinutes(8));
        when(sysUserMapper.selectOne(any())).thenReturn(lockedUser);

        LoginRequest req = new LoginRequest();
        req.setAccount("locked_user");
        req.setPassword("CorrectPass1");

        assertThatThrownBy(() -> authService.login(req))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getErrorCode()).isEqualTo(ErrorCode.ACCOUNT_LOCKED);
                    assertThat(be.getErrorCode().getCode()).isEqualTo(20005);
                    assertThat(be.getErrorCode().getHttpStatus()).isEqualTo(HttpStatus.LOCKED);
                });

        verify(sysUserMapper, never()).update(any(), any());
    }

    @Test
    @DisplayName("G2-A3: Login rejects disabled user (status = 0) with ACCOUNT_DISABLED (20006, HTTP 403)")
    void loginWhenAccountDisabledThrowsAccountDisabled() {
        SysUser disabledUser = buildActiveOwner(12L, "disabled_user", "CorrectPass1");
        disabledUser.setStatus(0);
        when(sysUserMapper.selectOne(any())).thenReturn(disabledUser);

        LoginRequest req = new LoginRequest();
        req.setAccount("disabled_user");
        req.setPassword("CorrectPass1");

        assertThatThrownBy(() -> authService.login(req))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getErrorCode()).isEqualTo(ErrorCode.ACCOUNT_DISABLED);
                    assertThat(be.getErrorCode().getCode()).isEqualTo(20006);
                    assertThat(be.getErrorCode().getHttpStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                });

        verify(sysUserMapper, never()).update(any(), any());
    }

    @Test
    @DisplayName("G2-A3: Refresh with valid REFRESH token succeeds and issues new token pair")
    void refreshWithValidRefreshTokenSucceeds() {
        SysUser activeUser = buildActiveOwner(20L, "owner_refresh", "CorrectPass1");
        when(sysUserMapper.selectById(20L)).thenReturn(activeUser);

        String validRefreshToken = jwtUtils.generateRefreshToken(20L, "owner_refresh", UserRole.OWNER.name());
        RefreshTokenRequest req = new RefreshTokenRequest();
        req.setRefreshToken(validRefreshToken);

        AuthTokenVO vo = authService.refresh(req);

        assertThat(vo.getAccessToken()).isNotBlank();
        assertThat(vo.getRefreshToken()).isNotBlank();
        assertThat(vo.getExpiresIn()).isEqualTo(7200L);
        assertThat(vo.getUser().getId()).isEqualTo(20L);

        Claims newAccessClaims = jwtUtils.parseClaims(vo.getAccessToken());
        Claims newRefreshClaims = jwtUtils.parseClaims(vo.getRefreshToken());
        assertThat(newAccessClaims.getSubject()).isEqualTo("20");
        assertThat(newAccessClaims.get("tokenType", String.class)).isEqualTo(JwtUtils.TOKEN_TYPE_ACCESS);
        assertThat(newRefreshClaims.getSubject()).isEqualTo("20");
        assertThat(newRefreshClaims.get("tokenType", String.class)).isEqualTo(JwtUtils.TOKEN_TYPE_REFRESH);
    }

    @Test
    @DisplayName("G2-A3: Refresh with ACCESS token fails with REFRESH_TOKEN_INVALID (20002, HTTP 401)")
    void refreshWithAccessTokenThrowsRefreshTokenInvalid() {
        String accessToken = jwtUtils.generateAccessToken(20L, "owner_refresh", UserRole.OWNER.name());
        RefreshTokenRequest req = new RefreshTokenRequest();
        req.setRefreshToken(accessToken);

        assertThatThrownBy(() -> authService.refresh(req))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getErrorCode()).isEqualTo(ErrorCode.REFRESH_TOKEN_INVALID);
                    assertThat(be.getErrorCode().getCode()).isEqualTo(20002);
                    assertThat(be.getErrorCode().getHttpStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                });

        verify(sysUserMapper, never()).selectById(any());
    }

    @Test
    @DisplayName("G2-A3: Refresh for disabled user fails with ACCOUNT_DISABLED (20006, HTTP 403)")
    void refreshForDisabledUserThrowsAccountDisabled() {
        SysUser disabledUser = buildActiveOwner(21L, "owner_disabled", "CorrectPass1");
        disabledUser.setStatus(0);
        when(sysUserMapper.selectById(21L)).thenReturn(disabledUser);

        String validRefreshToken = jwtUtils.generateRefreshToken(21L, "owner_disabled", UserRole.OWNER.name());
        RefreshTokenRequest req = new RefreshTokenRequest();
        req.setRefreshToken(validRefreshToken);

        assertThatThrownBy(() -> authService.refresh(req))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getErrorCode()).isEqualTo(ErrorCode.ACCOUNT_DISABLED);
                    assertThat(be.getErrorCode().getCode()).isEqualTo(20006);
                    assertThat(be.getErrorCode().getHttpStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                });
    }

    @Test
    @DisplayName("G2-B4: OperationLogAspect masks password, newPassword, refreshToken as '***' and inserts audit log")
    void operationLogAspectMasksSensitiveFieldsAndInsertsAuditLog() throws Throwable {
        LoginUser admin = new LoginUser(1L, "admin", "系统管理员", UserRole.ADMIN.name(), null);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(admin, null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")))
        );

        MockHttpServletRequest httpRequest = new MockHttpServletRequest("PUT", "/api/v1/users/me/password");
        httpRequest.addHeader("X-Forwarded-For", "203.0.113.55, 10.0.0.1");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(httpRequest));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("username", "owner_alice");
        payload.put("password", "PlainSecret123");
        payload.put("newPassword", "SuperNewPass456");
        payload.put("refreshToken", "eyJhbGciOiJIUzI1NiJ9.sensitiveRefreshPayload.sig");

        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
        when(joinPoint.getArgs()).thenReturn(new Object[]{payload, httpRequest});
        when(joinPoint.proceed()).thenReturn("OK");

        AuditLog auditLog = mock(AuditLog.class);
        when(auditLog.module()).thenReturn("AUTH");
        when(auditLog.action()).thenReturn("UPDATE_CREDENTIALS");

        Object result = operationLogAspect.around(joinPoint, auditLog);
        assertThat(result).isEqualTo("OK");

        ArgumentCaptor<SysOperationLog> logCaptor = ArgumentCaptor.forClass(SysOperationLog.class);
        verify(operationLogMapper, times(1)).insert(logCaptor.capture());

        SysOperationLog inserted = logCaptor.getValue();
        assertThat(inserted.getOperatorId()).isEqualTo(1L);
        assertThat(inserted.getOperatorName()).isEqualTo("admin");
        assertThat(inserted.getOperatorRole()).isEqualTo(UserRole.ADMIN.name());
        assertThat(inserted.getModule()).isEqualTo("AUTH");
        assertThat(inserted.getAction()).isEqualTo("UPDATE_CREDENTIALS");
        assertThat(inserted.getRequestMethod()).isEqualTo("PUT");
        assertThat(inserted.getRequestPath()).isEqualTo("/api/v1/users/me/password");
        assertThat(inserted.getClientIp()).isEqualTo("203.0.113.55");
        assertThat(inserted.getSuccess()).isEqualTo(1);
        assertThat(inserted.getDurationMs()).isGreaterThanOrEqualTo(0);

        String summary = inserted.getRequestSummary();
        assertThat(summary)
                .contains("\"username\":\"owner_alice\"")
                .contains("\"password\":\"***\"")
                .contains("\"newPassword\":\"***\"")
                .contains("\"refreshToken\":\"***\"")
                .doesNotContain("PlainSecret123")
                .doesNotContain("SuperNewPass456")
                .doesNotContain("sensitiveRefreshPayload");
    }

    @Test
    @DisplayName("G2-B4: OperationLogAspect records failed invocations with success=0 and masked secrets")
    void operationLogAspectLogsFailureWhenProceedThrows() throws Throwable {
        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
        Map<String, Object> payload = Map.of("password", "TopSecret999", "newPassword", "OtherSecret888");
        when(joinPoint.getArgs()).thenReturn(new Object[]{payload});
        when(joinPoint.proceed()).thenThrow(new BusinessException(ErrorCode.INVALID_CREDENTIALS));
        org.aspectj.lang.Signature sig = mock(org.aspectj.lang.Signature.class);
        when(sig.toShortString()).thenReturn("UserController.changePassword(..)");
        when(joinPoint.getSignature()).thenReturn(sig);

        AuditLog auditLog = mock(AuditLog.class);
        when(auditLog.module()).thenReturn("USER");
        when(auditLog.action()).thenReturn("CHANGE_PASSWORD");

        assertThatThrownBy(() -> operationLogAspect.around(joinPoint, auditLog))
                .isInstanceOf(BusinessException.class);

        ArgumentCaptor<SysOperationLog> logCaptor = ArgumentCaptor.forClass(SysOperationLog.class);
        verify(operationLogMapper, times(1)).insert(logCaptor.capture());

        SysOperationLog inserted = logCaptor.getValue();
        assertThat(inserted.getSuccess()).isEqualTo(0);
        assertThat(inserted.getRequestMethod()).isEqualTo("INTERNAL");
        assertThat(inserted.getRequestSummary())
                .contains("\"password\":\"***\"")
                .contains("\"newPassword\":\"***\"")
                .doesNotContain("TopSecret999")
                .doesNotContain("OtherSecret888");
    }

    private SysUser buildActiveOwner(Long id, String username, String rawPassword) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setUsername(username);
        user.setPhone("1380000" + String.format("%04d", id));
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        user.setNickname("测试宠物主" + id);
        user.setRole(UserRole.OWNER.name());
        user.setStatus(1);
        user.setLoginFailCount(0);
        user.setLockUntil(null);
        return user;
    }

    private Object extractSetParam(LambdaUpdateWrapper<SysUser> wrapper, String columnName) {
        String sqlSet = wrapper.getSqlSet();
        Pattern pattern = Pattern.compile(Pattern.quote(columnName) + "=#\\{ew\\.paramNameValuePairs\\.([^}]+)}");
        Matcher matcher = pattern.matcher(sqlSet);
        assertThat(matcher.find())
                .as("Expected SET clause for column '%s' in '%s'", columnName, sqlSet)
                .isTrue();
        String paramKey = matcher.group(1);
        return wrapper.getParamNameValuePairs().get(paramKey);
    }
}
