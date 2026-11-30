package com.petcare.service.impl;

import com.petcare.common.api.ErrorCode;
import com.petcare.common.enums.UserRole;
import com.petcare.common.exception.BusinessException;
import com.petcare.common.util.FileMagicUtils;
import com.petcare.common.util.SecurityUtils;
import com.petcare.security.LoginUser;
import com.petcare.service.FileStorageService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
public class FileStorageServiceImpl implements FileStorageService {

    private static final Set<String> ALLOWED_BIZ_TYPES = Set.of(
            "avatar", "pet", "service", "checkup", "health", "review", "banner", "general"
    );
    private static final Set<String> ADMIN_ONLY_BIZ_TYPES = Set.of("banner", "service");
    private static final Set<String> STAFF_ONLY_BIZ_TYPES = Set.of("checkup");
    private static final DateTimeFormatter YEAR_FMT = DateTimeFormatter.ofPattern("yyyy");
    private static final DateTimeFormatter MONTH_FMT = DateTimeFormatter.ofPattern("MM");

    private final Path baseDir;
    private final long maxSizeBytes;

    public FileStorageServiceImpl(
            @Value("${app.upload.base-dir:./uploads}") String baseDirStr,
            @Value("${app.upload.max-size-mb:5}") long maxSizeMb) {
        this.baseDir = Paths.get(baseDirStr).toAbsolutePath().normalize();
        this.maxSizeBytes = maxSizeMb * 1024L * 1024L;
    }

    @Override
    public Map<String, Object> storeImage(MultipartFile file, String bizType) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "上传文件不能为空");
        }
        String safeBiz = bizType == null ? "pet" : bizType.trim().toLowerCase(Locale.ROOT);
        if (!ALLOWED_BIZ_TYPES.contains(safeBiz)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "不支持的业务文件分类：" + safeBiz);
        }
        assertBizTypeRoleAllowed(safeBiz);
        if (file.getSize() > maxSizeBytes) {
            throw new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED);
        }

        byte[] header;
        try (InputStream is = file.getInputStream()) {
            header = FileMagicUtils.readMagicHeader(is);
        } catch (IOException ex) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "读取上传文件失败");
        }
        if (header.length < FileMagicUtils.MAGIC_HEADER_LENGTH) {
            throw new BusinessException(ErrorCode.FILE_TYPE_NOT_ALLOWED);
        }

        String ext = FileMagicUtils.validateImageAndGetExtension(
                file.getOriginalFilename(), file.getContentType(), header);

        LocalDate today = LocalDate.now();
        String year = today.format(YEAR_FMT);
        String month = today.format(MONTH_FMT);
        String filename = UUID.randomUUID().toString().replace("-", "") + "." + ext;

        Path targetDir = baseDir.resolve(safeBiz).resolve(year).resolve(month).normalize();
        if (!targetDir.startsWith(baseDir)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "非法存储路径");
        }
        Path targetFile = targetDir.resolve(filename).normalize();

        try {
            Files.createDirectories(targetDir);
            try (InputStream is = file.getInputStream()) {
                Files.copy(is, targetFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            log.error("Failed to store uploaded file to {}", targetFile, ex);
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "文件保存失败");
        }

        String url = "/uploads/" + safeBiz + "/" + year + "/" + month + "/" + filename;
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("url", url);
        data.put("filename", filename);
        data.put("size", file.getSize());
        data.put("bizType", safeBiz);
        return data;
    }

    private void assertBizTypeRoleAllowed(String safeBiz) {
        LoginUser currentUser = SecurityUtils.getCurrentUserOrNull();
        if (currentUser == null) {
            return;
        }
        String role = currentUser.getRole();
        if (ADMIN_ONLY_BIZ_TYPES.contains(safeBiz) && !UserRole.ADMIN.name().equals(role)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "仅管理员可上传该业务分类图片：" + safeBiz);
        }
        if (STAFF_ONLY_BIZ_TYPES.contains(safeBiz)
                && !UserRole.GROOMER.name().equals(role)
                && !UserRole.ADMIN.name().equals(role)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "仅洗护师或管理员可上传初检图片");
        }
    }
}
