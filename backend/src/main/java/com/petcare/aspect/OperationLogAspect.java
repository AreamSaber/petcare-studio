package com.petcare.aspect;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.petcare.common.util.SecurityUtils;
import com.petcare.entity.SysOperationLog;
import com.petcare.mapper.SysOperationLogMapper;
import com.petcare.security.LoginUser;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;
import org.springframework.validation.BindingResult;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class OperationLogAspect {

    private static final List<String> SENSITIVE_KEY_WORDS = List.of(
            "password", "secret", "token", "hash", "credential"
    );
    private static final String MASK_VALUE = "***";
    private static final int MAX_SUMMARY_LENGTH = 1000;
    private static final int MAX_TEXT_NODE_LENGTH = 500;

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
                    || arg instanceof ServletRequest
                    || arg instanceof ServletResponse
                    || arg instanceof MultipartFile
                    || arg instanceof BindingResult
                    || arg instanceof InputStream
                    || arg instanceof OutputStream) {
                continue;
            }
            filtered.add(arg);
        }
        if (filtered.isEmpty()) {
            return "{}";
        }
        try {
            Object target = filtered.size() == 1 ? filtered.get(0) : filtered;
            String rawJson = objectMapper.writeValueAsString(target);
            JsonNode tree = objectMapper.readTree(rawJson);
            JsonNode sanitized = sanitizeNode(tree);
            return truncate(objectMapper.writeValueAsString(sanitized), MAX_SUMMARY_LENGTH);
        } catch (Exception ex) {
            return "[unserializable]";
        }
    }

    private JsonNode sanitizeNode(JsonNode node) {
        if (node == null || node.isNull()) {
            return node;
        }
        if (node.isObject()) {
            ObjectNode obj = (ObjectNode) node;
            List<String> fieldNames = new ArrayList<>();
            obj.fieldNames().forEachRemaining(fieldNames::add);
            for (String fieldName : fieldNames) {
                if (isSensitiveKey(fieldName)) {
                    obj.put(fieldName, MASK_VALUE);
                } else {
                    obj.set(fieldName, sanitizeNode(obj.get(fieldName)));
                }
            }
            return obj;
        }
        if (node.isArray()) {
            ArrayNode arr = (ArrayNode) node;
            for (int i = 0; i < arr.size(); i++) {
                arr.set(i, sanitizeNode(arr.get(i)));
            }
            return arr;
        }
        if (node.isTextual()) {
            String value = node.asText();
            if (value.length() > MAX_TEXT_NODE_LENGTH) {
                return TextNode.valueOf(value.substring(0, MAX_TEXT_NODE_LENGTH) + "...(truncated)");
            }
        }
        return node;
    }

    private boolean isSensitiveKey(String fieldName) {
        if (fieldName == null) {
            return false;
        }
        String lower = fieldName.toLowerCase(Locale.ROOT);
        for (String keyword : SENSITIVE_KEY_WORDS) {
            if (lower.contains(keyword)) {
                return true;
            }
        }
        return false;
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
