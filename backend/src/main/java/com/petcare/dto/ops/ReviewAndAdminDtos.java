package com.petcare.dto.ops;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class ReviewAndAdminDtos {

    private ReviewAndAdminDtos() {
    }

    public record CreateReviewRequest(
            @NotNull(message = "整体服务评分不能为空")
            @Min(value = 1, message = "评分范围为 1~5 星")
            @Max(value = 5, message = "评分范围为 1~5 星")
            Integer serviceRating,

            @NotNull(message = "洗护师专业评分不能为空")
            @Min(value = 1, message = "评分范围为 1~5 星")
            @Max(value = 5, message = "评分范围为 1~5 星")
            Integer groomerRating,

            List<String> tags,

            @Size(max = 500, message = "评价正文不能超过 500 字")
            String content,

            @Size(max = 6, message = "评价晒图最多上传 6 张")
            List<String> imageUrls
    ) {
    }

    public record ReviewReplyRequest(
            @NotBlank(message = "门店回复内容不能为空")
            @Size(max = 500, message = "门店回复内容不能超过 500 字")
            String merchantReply
    ) {
    }

    public record ReviewVisibilityRequest(
            @NotNull(message = "前台可见状态不能为空")
            @Min(value = 0, message = "可见状态仅支持 0 或 1")
            @Max(value = 1, message = "可见状态仅支持 0 或 1")
            Integer visible
    ) {
    }

    public record BannerNoticeRequest(
            @NotBlank(message = "内容类型不能为空")
            String contentType,

            @NotBlank(message = "标题不能为空")
            @Size(max = 100, message = "标题不能超过 100 字")
            String title,

            @Size(max = 255, message = "图片路径不能超过 255 字符")
            String imageUrl,

            String content,

            @Size(max = 255, message = "跳转链接不能超过 255 字符")
            String linkUrl,

            Integer isPinned,
            Integer sortOrder,
            Integer status
    ) {
    }

    public record UserStatusRequest(
            @NotNull(message = "账号状态不能为空")
            @Min(value = 0, message = "账号状态仅支持 0 或 1")
            @Max(value = 1, message = "账号状态仅支持 0 或 1")
            Integer status
    ) {
    }

    public record ResetPasswordRequest(
            @NotBlank(message = "新密码不能为空")
            @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).{8,20}$", message = "新密码需为 8~20 位且同时包含字母与数字")
            String newPassword
    ) {
    }

    public record AdminReviewVO(
            Long id,
            Long appointmentId,
            String orderNo,
            Long ownerId,
            String ownerNickname,
            String ownerAvatarUrl,
            Long petId,
            String petName,
            String petBreed,
            Long groomerId,
            String groomerNickname,
            Integer serviceRating,
            Integer groomerRating,
            List<String> tags,
            String content,
            List<String> imageUrls,
            String merchantReply,
            LocalDateTime repliedAt,
            Integer visible,
            LocalDateTime createdAt
    ) {
    }

    public record AdminUserVO(
            Long id,
            String username,
            String phone,
            String nickname,
            String avatarUrl,
            String role,
            Integer status,
            Integer loginFailCount,
            LocalDateTime lockUntil,
            LocalDateTime lastLoginAt,
            LocalDateTime createdAt
    ) {
    }

    public record DailyTrendItem(
            LocalDate date,
            long appointmentCount,
            BigDecimal revenue
    ) {
    }

    public record TopServiceItem(
            Long serviceId,
            String serviceName,
            String itemType,
            long bookingCount,
            BigDecimal totalRevenue
    ) {
    }

    public record GroomerWorkloadItem(
            Long groomerId,
            String groomerNickname,
            String employeeNo,
            long scheduledMinutes,
            long bookedMinutes,
            BigDecimal loadRate,
            long orderCount
    ) {
    }

    public record StatusDistributionItem(
            String status,
            long count
    ) {
    }

    public record AbnormalCheckupBrief(
            Long checkupId,
            Long appointmentId,
            String orderNo,
            Long petId,
            String petName,
            String petSpecies,
            String ownerNickname,
            String ownerPhone,
            String groomerNickname,
            String skinStatus,
            String earStatus,
            String coatStatus,
            String moodStatus,
            Integer suitableForGrooming,
            String findings,
            String followUpStatus,
            LocalDateTime createdAt
    ) {
    }

    public record DashboardOverviewVO(
            long todayAppointmentCount,
            long todayCompletedCount,
            BigDecimal todayRevenue,
            long pendingAbnormalCheckups,
            long overdueHealthPetsCount,
            List<DailyTrendItem> dailyTrends,
            List<TopServiceItem> topServices,
            List<GroomerWorkloadItem> groomerWorkloads,
            List<StatusDistributionItem> statusDistribution,
            List<AbnormalCheckupBrief> recentAbnormalCheckups
    ) {
    }
}
