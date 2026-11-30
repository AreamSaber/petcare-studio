package com.petcare.dto.schedule;

import com.petcare.common.enums.ScheduleStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public final class GroomerScheduleDtos {

    private GroomerScheduleDtos() {
    }

    public record GroomerCreateRequest(
            @NotBlank(message = "用户名不能为空")
            @Pattern(regexp = "^[a-zA-Z0-9_]{4,20}$", message = "用户名需为 4~20 位字母、数字或下划线")
            String username,

            @NotBlank(message = "手机号不能为空")
            @Pattern(regexp = "^1[3-9]\\d{9}$", message = "请输入有效的 11 位大陆手机号")
            String phone,

            @NotBlank(message = "密码不能为空")
            @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).{8,20}$", message = "密码需为 8~20 位且同时包含字母与数字")
            String password,

            @NotBlank(message = "昵称不能为空")
            @Size(max = 50, message = "昵称长度不能超过 50 个字符")
            String nickname,

            @Size(max = 255, message = "头像地址长度不能超过 255 个字符")
            String avatarUrl,

            @NotBlank(message = "员工工号不能为空")
            @Size(max = 32, message = "员工工号长度不能超过 32 个字符")
            String employeeNo,

            @Size(max = 50, message = "头衔长度不能超过 50 个字符")
            String title,

            @NotBlank(message = "擅长物种不能为空")
            String specialtySpecies,

            @Min(value = 0, message = "从业年限不能小于 0")
            @Max(value = 50, message = "从业年限不能超过 50")
            Integer experienceYears,

            @Size(max = 500, message = "个人简介长度不能超过 500 个字符")
            String bio
    ) {
    }

    public record GroomerUpdateRequest(
            @NotBlank(message = "昵称不能为空")
            @Size(max = 50, message = "昵称长度不能超过 50 个字符")
            String nickname,

            @Size(max = 255, message = "头像地址长度不能超过 255 个字符")
            String avatarUrl,

            @Size(max = 50, message = "头衔长度不能超过 50 个字符")
            String title,

            @NotBlank(message = "擅长物种不能为空")
            String specialtySpecies,

            @Min(value = 0, message = "从业年限不能小于 0")
            @Max(value = 50, message = "从业年限不能超过 50")
            Integer experienceYears,

            @Size(max = 500, message = "个人简介长度不能超过 500 个字符")
            String bio,

            @NotNull(message = "接单状态不能为空")
            @Min(value = 0, message = "接单状态仅支持 0 或 1")
            @Max(value = 1, message = "接单状态仅支持 0 或 1")
            Integer workStatus
    ) {
    }

    public record AdminGroomerVO(
            Long id,
            Long userId,
            String username,
            String phone,
            String nickname,
            String avatarUrl,
            Integer userStatus,
            String employeeNo,
            String title,
            String specialtySpecies,
            Integer experienceYears,
            String bio,
            BigDecimal avgRating,
            Integer completedOrders,
            Integer workStatus
    ) {
    }

    public record ScheduleSaveRequest(
            @NotNull(message = "洗护师 ID 不能为空")
            Long groomerId,

            @NotNull(message = "排班日期不能为空")
            LocalDate workDate,

            @NotNull(message = "上班开始时间不能为空")
            LocalTime startTime,

            @NotNull(message = "下班结束时间不能为空")
            LocalTime endTime,

            LocalTime breakStartTime,

            LocalTime breakEndTime,

            @NotNull(message = "最大接单上限不能为空")
            @Min(value = 1, message = "最大接单上限不能小于 1")
            @Max(value = 30, message = "最大接单上限不能超过 30")
            Integer maxOrders,

            @NotNull(message = "排班状态不能为空")
            ScheduleStatus status,

            @Size(max = 255, message = "排班备注长度不能超过 255 个字符")
            String remark
    ) {
    }

    public record ScheduleUpdateRequest(
            @NotNull(message = "上班开始时间不能为空")
            LocalTime startTime,

            @NotNull(message = "下班结束时间不能为空")
            LocalTime endTime,

            LocalTime breakStartTime,

            LocalTime breakEndTime,

            @NotNull(message = "最大接单上限不能为空")
            @Min(value = 1, message = "最大接单上限不能小于 1")
            @Max(value = 30, message = "最大接单上限不能超过 30")
            Integer maxOrders,

            @NotNull(message = "排班状态不能为空")
            ScheduleStatus status,

            @Size(max = 255, message = "排班备注长度不能超过 255 个字符")
            String remark
    ) {
    }

    public record ScheduleBatchRequest(
            @NotEmpty(message = "至少选择一位洗护师")
            List<Long> groomerIds,

            @NotNull(message = "开始日期不能为空")
            LocalDate startDate,

            @NotNull(message = "结束日期不能为空")
            LocalDate endDate,

            @NotNull(message = "上班开始时间不能为空")
            LocalTime startTime,

            @NotNull(message = "下班结束时间不能为空")
            LocalTime endTime,

            LocalTime breakStartTime,

            LocalTime breakEndTime,

            @NotNull(message = "最大接单上限不能为空")
            @Min(value = 1, message = "最大接单上限不能小于 1")
            @Max(value = 30, message = "最大接单上限不能超过 30")
            Integer maxOrders,

            @NotNull(message = "排班状态不能为空")
            ScheduleStatus status,

            Boolean overwriteExisting,

            @Size(max = 255, message = "排班备注长度不能超过 255 个字符")
            String remark
    ) {
    }

    public record ScheduleVO(
            Long id,
            Long groomerId,
            String groomerNickname,
            String employeeNo,
            LocalDate workDate,
            LocalTime startTime,
            LocalTime endTime,
            LocalTime breakStartTime,
            LocalTime breakEndTime,
            Integer maxOrders,
            int activeOrderCount,
            String status,
            String remark
    ) {
    }
}
