package com.petcare.aspect;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.petcare.common.util.SecurityUtils;
import com.petcare.entity.SysOperationLog;
import com.petcare.mapper.SysOperationLogMapper;
import com.petcare.security.LoginUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class OperationLogAspect {

    private static final Pattern SENSITIVE_JSON_FIELD = Pattern.compile(
            "\"([^\"]*(?:password|secret|token|hash)[^\"]*)\"\\s*:\\s*\"[^\"]*\"",
            Pattern.CASE_INSENSITIVE
    );

    private final SysOperationLogMapper operationLogMapper;
    private final ObjectMapper objectMapper;

    @Around("@annotation(auditLog)")
    public Object around(ProceedingJoinPoint joinPoint, AuditLog auditLog) throws Throwable {
        long start = System.currentTimeMillis();
        boolean success = true;
        try {
            return joinPoint.proceed();
        } catch (Throwable ex) {
            success = false;
            throw ex;
        } finally {
            long duration = System.currentTimeMillis() - start;
            saveLogSafely(joinPoint, auditLog, success, (int) Math.min(duration, Integer.MAX_VALUE));
        }
    }

    private void saveLogSafely(ProceedingJoinPoint joinPoint, AuditLog auditLog, boolean success, int durationMs) {
        try {
            SysOperationLog record = new SysOperationLog();
            LoginUser user = SecurityUtils.getCurrentUserOrNull();
            if (user != null) {
                record.setOperatorId(user.getUserId());
                record.setOperatorName(user.getUsername());
                record.setOperatorRole(user.getRole());
            }
            record.setModule(auditLog.module());
            record.setAction(auditLog.action());
            record.setSuccess(success ? 1 : 0);
            record.setDurationMs(durationMs);

            ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attrs != null) {
                HttpServletRequest req = attrs.getRequest();
                record.setRequestMethod(req.getMethod());
                record.setRequestPath(truncate(req.getRequestURI(), 200));
                record.setClientIp(resolveClientIp(req));
            } else {
                record.setRequestMethod("INTERNAL");
                record.setRequestPath(joinPoint.getSignature().toShortString());
            }
            record.setRequestSummary(buildSanitizedSummary(joinPoint.getArgs()));
            operationLogMapper.insert(record);
        } catch (Exception ex) {
            log.warn("Failed to record operation audit log: {}", ex.getMessage());
        }
    }

    private String buildSanitizedSummary(Object[] args) {
        if (args == null || args.length == 0) {
            return "{}";
        }
        List<Object> filtered = new ArrayList<>();
        for (Object arg : args) {
            if (arg == null
                    || arg instanceof HttpServletRequest
                    || arg instanceof HttpServletResponse
                    || arg instanceof MultipartFile) {
                continue;
            }
            filtered.add(arg);
        }
        try {
            String raw = objectMapper.writeValueAsString(filtered.size() == 1 ? filtered.get(0) : filtered);
            String masked = SENSITIVE_JSON_FIELD.matcher(raw).replaceAll("\"$1\":\"***\"");
            return truncate(masked, 1000);
        } catch (Exception ex) {
            return "[unserializable]";
        }
    }

    private String resolveClientIp(HttpServletRequest req) {
        String forwarded = req.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return truncate(forwarded.split(",")[0].trim(), 45);
        }
        String realIp = req.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return truncate(realIp.trim(), 45);
        }
        return truncate(req.getRemoteAddr(), 45);
    }

    private String truncate(String s, int maxLen) {
        if (s == null) {
            return null;
        }
        return s.length() <= maxLen ? s : s.substring(0, maxLen);
    }
}
