package com.petcare.common.util;

import com.petcare.common.api.ErrorCode;
import com.petcare.common.exception.BusinessException;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class FileMagicUtils {

    public static final int MAGIC_HEADER_LENGTH = 12;

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp");
    private static final Map<String, Set<String>> EXT_TO_MIME = Map.of(
            "jpg", Set.of("image/jpeg", "image/jpg"),
            "jpeg", Set.of("image/jpeg", "image/jpg"),
            "png", Set.of("image/png"),
            "webp", Set.of("image/webp")
    );

    private FileMagicUtils() {
    }

    /**
     * 完整读取前 12 字节文件头，避免分段输入流短读导致 WEBP 等格式误判。
     */
    public static byte[] readMagicHeader(InputStream inputStream) throws IOException {
        if (inputStream == null) {
            return new byte[0];
        }
        return inputStream.readNBytes(MAGIC_HEADER_LENGTH);
    }

    /**
     * 三重校验：扩展名白名单 + MIME 白名单 + 文件头魔数校验，返回规范小写扩展名。
     */
    public static String validateImageAndGetExtension(String originalFilename, String contentType, byte[] headerBytes) {
        if (originalFilename == null || !originalFilename.contains(".")) {
            throw new BusinessException(ErrorCode.FILE_TYPE_NOT_ALLOWED);
        }
        String ext = originalFilename.substring(originalFilename.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw new BusinessException(ErrorCode.FILE_TYPE_NOT_ALLOWED);
        }
        if (contentType != null && !contentType.isBlank()) {
            String normalizedMime = contentType.toLowerCase(Locale.ROOT).split(";")[0].trim();
            Set<String> allowedMimes = EXT_TO_MIME.get(ext);
            if (allowedMimes == null || !allowedMimes.contains(normalizedMime)) {
                throw new BusinessException(ErrorCode.FILE_TYPE_NOT_ALLOWED);
            }
        }
        if (headerBytes == null || headerBytes.length < 12) {
            throw new BusinessException(ErrorCode.FILE_TYPE_NOT_ALLOWED);
        }
        boolean magicMatches = switch (ext) {
            case "jpg", "jpeg" -> isJpeg(headerBytes);
            case "png" -> isPng(headerBytes);
            case "webp" -> isWebp(headerBytes);
            default -> false;
        };
        if (!magicMatches) {
            throw new BusinessException(ErrorCode.FILE_TYPE_NOT_ALLOWED);
        }
        return "jpeg".equals(ext) ? "jpg" : ext;
    }

    private static boolean isJpeg(byte[] b) {
        return (b[0] & 0xFF) == 0xFF
                && (b[1] & 0xFF) == 0xD8
                && (b[2] & 0xFF) == 0xFF;
    }

    private static boolean isPng(byte[] b) {
        return (b[0] & 0xFF) == 0x89
                && (b[1] & 0xFF) == 0x50
                && (b[2] & 0xFF) == 0x4E
                && (b[3] & 0xFF) == 0x47
                && (b[4] & 0xFF) == 0x0D
                && (b[5] & 0xFF) == 0x0A
                && (b[6] & 0xFF) == 0x1A
                && (b[7] & 0xFF) == 0x0A;
    }

    private static boolean isWebp(byte[] b) {
        return b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P';
    }
}
