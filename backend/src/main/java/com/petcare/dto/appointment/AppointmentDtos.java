package com.petcare.dto.appointment;

import com.petcare.common.typehandler.AlertTagSnapshot;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

public final class AppointmentDtos {

    private AppointmentDtos() {
    }

    public record QuoteRequest(
            @NotNull(message = "宠物 ID 不能为空")
            Long petId,

            @NotNull(message = "主套餐服务 ID 不能为空")
            Long packageServiceId,

            List<Long> addonServiceIds
    ) {
    }

    public record QuoteItemVO(
            Long serviceId,
            String serviceName,
            String itemType,
            BigDecimal unitPrice,
            Integer durationMinutes
    ) {
    }

    public record QuoteVO(
            Long petId,
            String petName,
            String species,
            String sizeLevel,
            String coatType,
            List<QuoteItemVO> items,
            BigDecimal totalAmount,
            Integer totalDurationMinutes,
            Integer requiredSlots,
            Integer occupiedMinutes
    ) {
    }

    public record TimeSlotVO(
            String startTime,
            String endTime,
            boolean available,
            String reason
    ) {
    }

    public record GroomerSlotsVO(
            Long groomerId,
            Long scheduleId,
            String nickname,
            String title,
            String avatarUrl,
            BigDecimal avgRating,
            int remainingOrders,
            List<TimeSlotVO> slots
    ) {
    }

    public record AvailableSlotsVO(
            LocalDate date,
            int requiredSlots,
            List<GroomerSlotsVO> groomers
    ) {
    }

    public record CreateAppointmentRequest(
            @NotNull(message = "宠物 ID 不能为空")
            Long petId,

            @NotNull(message = "洗护师 ID 不能为空")
            Long groomerId,

            @NotNull(message = "预约日期不能为空")
            LocalDate appointmentDate,

            @NotNull(message = "预约开始时间不能为空")
            LocalTime startTime,

            @NotNull(message = "主套餐服务 ID 不能为空")
            Long packageServiceId,

            List<Long> addonServiceIds,

            @Size(max = 500, message = "预约备注长度不能超过 500 个字符")
            String ownerRemark
    ) {
    }

    public record RescheduleRequest(
            @NotNull(message = "洗护师 ID 不能为空")
            Long groomerId,

            @NotNull(message = "预约日期不能为空")
            LocalDate appointmentDate,

            @NotNull(message = "预约开始时间不能为空")
            LocalTime startTime
    ) {
    }

    public record CancelRequest(
            @Size(max = 255, message = "取消原因长度不能超过 255 个字符")
            String reason
    ) {
    }

    public record ReassignRequest(
            @NotNull(message = "目标洗护师 ID 不能为空")
            Long targetGroomerId,

            @Size(max = 255, message = "改派备注长度不能超过 255 个字符")
            String note
    ) {
    }

    public record CancelAuditRequest(
            @NotNull(message = "审批结果不能为空")
            Boolean approved,

            @Size(max = 255, message = "审批备注长度不能超过 255 个字符")
            String note
    ) {
    }

    public record ForceCancelRequest(
            @NotBlank(message = "请填写强制取消原因")
            @Size(max = 255, message = "强制取消原因长度不能超过 255 个字符")
            String reason
    ) {
    }

    public record AppointmentItemVO(
            Long id,
            Long serviceId,
            String serviceName,
            String itemType,
            BigDecimal unitPrice,
            Integer durationMinutes
    ) {
    }

    public record AppointmentStageLogVO(
            Long id,
            String fromStatus,
            String toStatus,
            String fromStage,
            String toStage,
            Long operatorId,
            String operatorRole,
            String note,
            LocalDateTime createdAt
    ) {
    }

    public record AppointmentPetInfoVO(
            Long id,
            String name,
            String species,
            String breed,
            String gender,
            BigDecimal weightKg,
            String sizeLevel,
            String coatType,
            String avatarUrl,
            String remark,
            boolean deleted
    ) {
        public AppointmentPetInfoVO(
                Long id,
                String name,
                String species,
                String breed,
                String gender,
                BigDecimal weightKg,
                String sizeLevel,
                String coatType,
                String avatarUrl,
                String remark
        ) {
            this(id, name, species, breed, gender, weightKg, sizeLevel, coatType, avatarUrl, remark, false);
        }
    }

    public record AppointmentGroomerInfoVO(
            Long groomerId,
            Long userId,
            String employeeNo,
            String nickname,
            String title,
            String avatarUrl,
            String specialtySpecies,
            BigDecimal avgRating
    ) {
    }

    public record AppointmentCheckupVO(
            Long id,
            boolean alertConfirmed,
            LocalDateTime alertConfirmedAt,
            String skinStatus,
            String earStatus,
            String coatStatus,
            String moodStatus,
            BigDecimal weightKg,
            boolean hasAbnormality,
            boolean suitableForGrooming,
            String findings,
            List<String> photoUrls,
            String careAdvice,
            String followUpStatus,
            String followUpNote,
            LocalDateTime followedAt,
            LocalDateTime createdAt
    ) {
    }

    public record AppointmentReviewVO(
            Long id,
            Integer serviceRating,
            Integer groomerRating,
            List<String> tags,
            String content,
            List<String> imageUrls,
            String merchantReply,
            LocalDateTime repliedAt,
            boolean visible,
            LocalDateTime createdAt
    ) {
    }

    public record AppointmentListVO(
            Long id,
            String orderNo,
            Long ownerId,
            String ownerNickname,
            String ownerPhone,
            Long petId,
            String petName,
            String petSpecies,
            String petBreed,
            String petAvatarUrl,
            Long groomerId,
            String groomerNickname,
            String groomerTitle,
            Long scheduleId,
            LocalDate appointmentDate,
            LocalTime startTime,
            LocalTime endTime,
            Integer totalDurationMinutes,
            BigDecimal totalAmount,
            String status,
            String serviceStage,
            String payStatus,
            String cancelRequestStatus,
            String cancelReason,
            String verifyCode,
            LocalDateTime expireAt,
            boolean reviewed,
            Integer rescheduleCount,
            String itemsSummary,
            List<AppointmentItemVO> items,
            LocalDateTime createdAt
    ) {
    }

    public record AppointmentDetailVO(
            Long id,
            String orderNo,
            Long ownerId,
            String ownerNickname,
            String ownerPhone,
            Long petId,
            Long groomerId,
            Long scheduleId,
            LocalDate appointmentDate,
            LocalTime startTime,
            LocalTime endTime,
            Integer totalDurationMinutes,
            BigDecimal totalAmount,
            String status,
            String serviceStage,
            String payStatus,
            LocalDateTime payTime,
            LocalDateTime expireAt,
            String verifyCode,
            String ownerRemark,
            Integer rescheduleCount,
            String cancelRequestStatus,
            String cancelReason,
            LocalDateTime cancelledAt,
            LocalDateTime completedAt,
            boolean reviewed,
            LocalDateTime createdAt,
            List<AlertTagSnapshot> alertTagsSnapshot,
            AppointmentPetInfoVO petInfo,
            AppointmentGroomerInfoVO groomerInfo,
            List<AppointmentItemVO> items,
            List<AppointmentStageLogVO> stageLogs,
            AppointmentCheckupVO checkup,
            AppointmentReviewVO review,
            boolean canSelfCancel,
            boolean canSelfReschedule
    ) {
    }
}
