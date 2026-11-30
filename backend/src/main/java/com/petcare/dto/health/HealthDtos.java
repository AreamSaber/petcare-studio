package com.petcare.dto.health;

import com.petcare.common.enums.HealthRecordType;
import com.petcare.common.enums.ReminderStatus;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class HealthDtos {

    private HealthDtos() {
    }

    public record HealthRecordSaveRequest(
            @NotNull(message = "健康记录类型不能为空")
            HealthRecordType recordType,

            @NotBlank(message = "记录标题不能为空")
            @Size(max = 100, message = "记录标题不能超过 100 字")
            String title,

            @NotNull(message = "执行或检查日期不能为空")
            LocalDate recordDate,

            LocalDate nextDueDate,

            Long ruleId,

            @Size(max = 100, message = "机构名称不能超过 100 字")
            String institution,

            @Size(max = 100, message = "药品或产品名称不能超过 100 字")
            String productOrDrug,

            @DecimalMin(value = "0.10", message = "体重不能低于 0.10 kg")
            @DecimalMax(value = "120.00", message = "体重不能超过 120.00 kg")
            BigDecimal weightKg,

            Integer isAbnormal,

            @Size(max = 2000, message = "详细说明不能超过 2000 字")
            String details,

            @Size(max = 6, message = "附件凭证最多上传 6 张")
            List<String> attachmentUrls
    ) {
    }

    public record HealthRecordVO(
            Long id,
            Long petId,
            String recordType,
            String title,
            LocalDate recordDate,
            LocalDate nextDueDate,
            Long ruleId,
            String institution,
            String productOrDrug,
            BigDecimal weightKg,
            Integer isAbnormal,
            String details,
            List<String> attachmentUrls,
            Long sourceCheckupId,
            Long createdBy,
            String createdRole,
            LocalDateTime createdAt,
            LocalDateTime updatedAt,
            boolean readonlyForOwner
    ) {
        public HealthRecordVO(
                Long id,
                Long petId,
                String recordType,
                String title,
                LocalDate recordDate,
                LocalDate nextDueDate,
                String institution,
                String productOrDrug,
                BigDecimal weightKg,
                Integer isAbnormal,
                String details,
                List<String> attachmentUrls,
                Long sourceCheckupId,
                Long createdBy,
                String createdRole,
                LocalDateTime createdAt,
                LocalDateTime updatedAt,
                boolean readonlyForOwner
        ) {
            this(id, petId, recordType, title, recordDate, nextDueDate, null,
                    institution, productOrDrug, weightKg, isAbnormal, details, attachmentUrls,
                    sourceCheckupId, createdBy, createdRole, createdAt, updatedAt, readonlyForOwner);
        }
    }

    public record WeightPointVO(
            Long recordId,
            LocalDate date,
            BigDecimal weightKg,
            String source
    ) {
    }

    public record WeightTrendVO(
            Long petId,
            String petName,
            BigDecimal latestWeightKg,
            List<WeightPointVO> points
    ) {
    }

    public record ReminderRuleRequest(
            @NotBlank(message = "适用物种不能为空")
            String species,

            @NotNull(message = "记录类型不能为空")
            HealthRecordType recordType,

            @NotBlank(message = "标准项目名称不能为空")
            @Size(max = 80, message = "标准项目名称不能超过 80 字")
            String itemName,

            @NotNull(message = "推荐间隔天数不能为空")
            @Min(value = 1, message = "推荐间隔天数不能少于 1 天")
            @Max(value = 3650, message = "推荐间隔天数不能超过 3650 天")
            Integer intervalDays,

            @NotNull(message = "提前提醒天数不能为空")
            @Min(value = 0, message = "提前提醒天数不能小于 0 天")
            @Max(value = 90, message = "提前提醒天数不能超过 90 天")
            Integer advanceDays,

            @Size(max = 255, message = "科普与提醒说明不能超过 255 字")
            String description,

            Integer enabled
    ) {
    }

    public record ReminderStatusRequest(
            @NotNull(message = "目标提醒状态不能为空")
            ReminderStatus status
    ) {
    }

    public record HealthReminderVO(
            Long id,
            Long petId,
            String petName,
            String petSpecies,
            Long ownerId,
            Long sourceRecordId,
            Long ruleId,
            String recordType,
            String title,
            LocalDate dueDate,
            Integer advanceDays,
            String status,
            long daysUntilDue,
            LocalDateTime completedAt,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
    }
}
