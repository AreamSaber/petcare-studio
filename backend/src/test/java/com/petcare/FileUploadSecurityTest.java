package com.petcare;

import com.petcare.common.api.ErrorCode;
import com.petcare.common.exception.BusinessException;
import com.petcare.service.impl.FileStorageServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FileUploadSecurityTest {

    @TempDir
    Path tempDir;

    private FileStorageServiceImpl fileStorageService;
    private String yearSegment;
    private String monthSegment;

    @BeforeEach
    void setUp() {
        fileStorageService = new FileStorageServiceImpl(tempDir.toString(), 5L);
        LocalDate today = LocalDate.now();
        yearSegment = today.format(DateTimeFormatter.ofPattern("yyyy"));
        monthSegment = today.format(DateTimeFormatter.ofPattern("MM"));
    }

    @Test
    @DisplayName("G2-A5: Valid PNG magic header succeeds, persists under {tempDir}/{bizType}/{yyyy}/{MM}/{uuid}.png, and returns /uploads URL")
    void validPngUploadSucceeds() throws IOException {
        byte[] pngBytes = new byte[]{
                (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
        };
        MockMultipartFile file = new MockMultipartFile("file", "puppy.png", "image/png", pngBytes);

        Map<String, Object> result = fileStorageService.storeImage(file, "pet");

        assertStoredImage(result, "pet", "png", pngBytes);
    }

    @Test
    @DisplayName("G2-A5: Valid JPEG magic header succeeds and stores normalized .jpg file")
    void validJpegUploadSucceeds() throws IOException {
        byte[] jpegBytes = new byte[]{
                (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0,
                0x00, 0x10, 0x4A, 0x46, 0x49, 0x46, 0x00, 0x01, 0x01, 0x00
        };
        MockMultipartFile file = new MockMultipartFile("file", "cat.jpeg", "image/jpeg", jpegBytes);

        Map<String, Object> result = fileStorageService.storeImage(file, "service");

        assertStoredImage(result, "service", "jpg", jpegBytes);
    }

    @Test
    @DisplayName("G2-A5: Valid WEBP magic header (RIFF....WEBP) succeeds and stores .webp file")
    void validWebpUploadSucceeds() throws IOException {
        byte[] webpBytes = new byte[]{
                'R', 'I', 'F', 'F',
                0x24, 0x00, 0x00, 0x00,
                'W', 'E', 'B', 'P',
                'V', 'P', '8', ' '
        };
        MockMultipartFile file = new MockMultipartFile("file", "owner.webp", "image/webp", webpBytes);

        Map<String, Object> result = fileStorageService.storeImage(file, "avatar");

        assertStoredImage(result, "avatar", "webp", webpBytes);
    }

    @Test
    @DisplayName("G2-A5: Spoofed shell script renamed to evil.jpg with image/jpeg MIME is rejected with FILE_TYPE_NOT_ALLOWED (60001)")
    void spoofedShellScriptRenamedToJpgIsRejected() throws IOException {
        byte[] scriptBytes = "#!/bin/sh\necho pwned && id\n".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile spoofed = new MockMultipartFile("file", "evil.jpg", "image/jpeg", scriptBytes);

        assertThatThrownBy(() -> fileStorageService.storeImage(spoofed, "pet"))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getErrorCode()).isEqualTo(ErrorCode.FILE_TYPE_NOT_ALLOWED);
                    assertThat(be.getErrorCode().getCode()).isEqualTo(60001);
                    assertThat(be.getErrorCode().getHttpStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                });

        assertTempDirIsEmpty();
    }

    @Test
    @DisplayName("G2-A5: Spoofed plain text renamed to fake.png with image/png MIME is rejected with FILE_TYPE_NOT_ALLOWED (60001)")
    void spoofedTextRenamedToPngIsRejected() throws IOException {
        byte[] textBytes = "not actually a png file payload".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile spoofed = new MockMultipartFile("file", "fake.png", "image/png", textBytes);

        assertThatThrownBy(() -> fileStorageService.storeImage(spoofed, "review"))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getErrorCode()).isEqualTo(ErrorCode.FILE_TYPE_NOT_ALLOWED);
                    assertThat(be.getErrorCode().getCode()).isEqualTo(60001);
                });

        assertTempDirIsEmpty();
    }

    @Test
    @DisplayName("G2-A5: File exceeding 5MB is rejected with FILE_SIZE_EXCEEDED (60002)")
    void fileExceedingFiveMegabytesIsRejected() throws IOException {
        byte[] oversized = new byte[5 * 1024 * 1024 + 1];
        // Put valid PNG header so rejection is strictly due to size limit
        oversized[0] = (byte) 0x89;
        oversized[1] = 0x50;
        oversized[2] = 0x4E;
        oversized[3] = 0x47;
        oversized[4] = 0x0D;
        oversized[5] = 0x0A;
        oversized[6] = 0x1A;
        oversized[7] = 0x0A;

        MockMultipartFile file = new MockMultipartFile("file", "huge.png", "image/png", oversized);

        assertThatThrownBy(() -> fileStorageService.storeImage(file, "pet"))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getErrorCode()).isEqualTo(ErrorCode.FILE_SIZE_EXCEEDED);
                    assertThat(be.getErrorCode().getCode()).isEqualTo(60002);
                    assertThat(be.getErrorCode().getHttpStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                });

        assertTempDirIsEmpty();
    }

    @Test
    @DisplayName("G2-A5: Path traversal or non-whitelisted bizType is rejected with VALIDATION_ERROR (10001)")
    void invalidBizTypeIsRejected() throws IOException {
        byte[] pngBytes = new byte[]{
                (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                0x00, 0x00, 0x00, 0x0D
        };
        MockMultipartFile file = new MockMultipartFile("file", "ok.png", "image/png", pngBytes);

        for (String badBizType : new String[]{"../etc", "../../windows", "system"}) {
            assertThatThrownBy(() -> fileStorageService.storeImage(file, badBizType))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        BusinessException be = (BusinessException) ex;
                        assertThat(be.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
                        assertThat(be.getErrorCode().getCode()).isEqualTo(10001);
                        assertThat(be.getErrorCode().getHttpStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    });
        }

        assertTempDirIsEmpty();
    }

    private void assertStoredImage(Map<String, Object> result, String bizType, String expectedExt, byte[] expectedBytes)
            throws IOException {
        String url = (String) result.get("url");
        String filename = (String) result.get("filename");

        assertThat(result.get("bizType")).isEqualTo(bizType);
        assertThat(result.get("size")).isEqualTo((long) expectedBytes.length);
        assertThat(filename).matches("^[0-9a-f]{32}\\." + expectedExt + "$");

        String expectedUrlPrefix = "/uploads/" + bizType + "/" + yearSegment + "/" + monthSegment + "/";
        assertThat(url).isEqualTo(expectedUrlPrefix + filename);

        Path storedFile = tempDir.resolve(bizType).resolve(yearSegment).resolve(monthSegment).resolve(filename);
        assertThat(storedFile).exists().isRegularFile();
        assertThat(Files.readAllBytes(storedFile)).isEqualTo(expectedBytes);
    }

    private void assertTempDirIsEmpty() throws IOException {
        try (Stream<Path> walk = Files.walk(tempDir)) {
            long fileCount = walk.filter(Files::isRegularFile).count();
            assertThat(fileCount).isZero();
        }
    }
}
