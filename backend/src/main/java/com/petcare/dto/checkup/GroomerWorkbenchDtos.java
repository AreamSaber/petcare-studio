package com.petcare.dto.checkup;

import com.petcare.common.enums.CheckupCoatStatus;
import com.petcare.common.enums.CheckupEarStatus;
import com.petcare.common.enums.CheckupMoodStatus;
import com.petcare.common.enums.CheckupSkinStatus;
import com.petcare.common.enums.ServiceStage;
import com.petcare.entity.GroomingCheckup;
import com.petcare.entity.PetAlertTag;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

public final class GroomerWorkbenchDtos {

    private GroomerWorkbenchDtos() {
    }

    public record CheckInRequest(
            @NotBlank(message = "到店核销码不能为空")
            @Size(min = 6, max = 8, message = "到店核销码长度需为 6~8 位")
            String verifyCode
    ) {
    }

    public record CheckupSubmitRequest(
            @NotNull(message = "请确认已阅读宠物健康禁忌标签")
            Boolean alertConfirmed,

            @NotNull(message = "皮肤状态不能为空")
            CheckupSkinStatus skinStatus,

            @NotNull(message = "耳道状态不能为空")
            CheckupEarStatus earStatus,

            @NotNull(message = "毛发状态不能为空")
            CheckupCoatStatus coatStatus,

            @NotNull(message = "情绪状态不能为空")
            CheckupMoodStatus moodStatus,

            @DecimalMin(value = "0.10", message = "体重不能低于 0.10 kg")
            @DecimalMax(value = "120.00", message = "体重不能超过 120.00 kg")
            BigDecimal weightKg,

            @NotNull(message = "是否适宜洗护不能为空")
            Boolean suitableForGrooming,

            @Size(max = 500, message = "初检描述长度不能超过 500 个字符")
            String findings,

            @Size(max = 6, message = "初检照片最多上传 6 张")
            List<String> photoUrls
    ) {
    }

    public record CheckupSubmitVO(
            Long checkupId,
            Long appointmentId,
            boolean hasAbnormality,
            Long syncedHealthRecordId,
            Long syncedWeightRecordId,
            String nextServiceStage,
            boolean alertDispatched
    ) {
    }

    public record StageAdvanceRequest(
            @NotNull(message = "目标服务阶段不能为空")
            ServiceStage targetStage,

            @Size(max = 500, message = "居家护理建议长度不能超过 500 个字符")
            String careAdvice,

            @Size(max = 255, message = "流转备注长度不能超过 255 个字符")
            String note
    ) {
    }

    public record FollowUpRequest(
            @NotBlank(message = "回访跟进记录不能为空")
            @Size(max = 500, message = "回访跟进记录长度不能超过 500 个字符")
            String followUpNote
    ) {
    }

    public record GroomerQueueItemVO(
            Long id,
            String orderNo,
            LocalDate appointmentDate,
            LocalTime startTime,
            LocalTime endTime,
            Integer totalDurationMinutes,
            String status,
            String serviceStage,
            String cancelRequestStatus,
            String ownerNickname,
            String ownerPhoneMasked,
            Long petId,
            String petName,
            String petSpecies,
            String petBreed,
            String petSizeLevel,
            String petCoatType,
            String petAvatarUrl,
            boolean petDeleted,
            List<PetAlertTag> alertTags,
            List<String> itemNames,
            String ownerRemark,
            GroomingCheckup checkup
    ) {
        public GroomerQueueItemVO(
                Long id,
                String orderNo,
                LocalDate appointmentDate,
                LocalTime startTime,
                LocalTime endTime,
                Integer totalDurationMinutes,
                String status,
                String serviceStage,
                String cancelRequestStatus,
                String ownerNickname,
                String ownerPhoneMasked,
                Long petId,
                String petName,
                String petSpecies,
                String petBreed,
                String petSizeLevel,
                String petCoatType,
                String petAvatarUrl,
                List<PetAlertTag> alertTags,
                List<String> itemNames,
                String ownerRemark,
                GroomingCheckup checkup
        ) {
            this(id, orderNo, appointmentDate, startTime, endTime, totalDurationMinutes,
                    status, serviceStage, cancelRequestStatus, ownerNickname, ownerPhoneMasked,
                    petId, petName, petSpecies, petBreed, petSizeLevel, petCoatType, petAvatarUrl,
                    false, alertTags, itemNames, ownerRemark, checkup);
        }
    }

    public record GroomerDashboardVO(
            long todayPendingCount,
            long todayInServiceCount,
            long todayCompletedCount,
            BigDecimal avgRating,
            Integer totalCompletedOrders,
            List<GroomerQueueItemVO> todayQueue
    ) {
    }

    public record AbnormalCheckupVO(
            Long id,
            Long appointmentId,
            String orderNo,
            LocalDate appointmentDate,
            Long petId,
            String petName,
            String petSpecies,
            String petBreed,
            String ownerNickname,
            String ownerPhone,
            Long groomerId,
            String groomerNickname,
            Integer alertConfirmed,
            LocalDateTime alertConfirmedAt,
            String skinStatus,
            String earStatus,
            String coatStatus,
            String moodStatus,
            BigDecimal weightKg,
            Integer hasAbnormality,
            Integer suitableForGrooming,
            String findings,
            List<String> photoUrls,
            String careAdvice,
            String followUpStatus,
            String followUpNote,
            Long followedBy,
            LocalDateTime followedAt,
            LocalDateTime createdAt
    ) {
    }
}
