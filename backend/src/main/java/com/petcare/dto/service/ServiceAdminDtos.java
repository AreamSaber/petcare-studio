package com.petcare.dto.service;

import com.petcare.common.enums.CoatType;
import com.petcare.common.enums.PetSizeLevel;
import com.petcare.common.enums.PetSpecies;
import com.petcare.common.enums.ServiceItemType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public final class ServiceAdminDtos {

    private ServiceAdminDtos() {
    }

    public record CategoryRequest(
            @NotBlank(message = "分类名称不能为空")
            @Size(max = 50, message = "分类名称不能超过 50 字")
            String name,

            @Size(max = 50, message = "图标标识不能超过 50 字符")
            String icon,

            Integer sortOrder,
            Integer status
    ) {
    }

    public record ServiceItemRequest(
            @NotNull(message = "所属分类不能为空")
            Long categoryId,

            @NotBlank(message = "服务名称不能为空")
            @Size(max = 80, message = "服务名称不能超过 80 字")
            String name,

            @NotNull(message = "服务类型不能为空")
            ServiceItemType itemType,

            @NotBlank(message = "适用物种不能为空")
            String applicableSpecies,

            @Size(max = 255, message = "封面图路径不能超过 255 字符")
            String coverUrl,

            @Size(max = 255, message = "服务简介不能超过 255 字")
            String summary,

            List<String> serviceSteps,
            Integer isFeatured,
            Integer sortOrder,
            Integer status
    ) {
    }

    public record PricingEntry(
            @NotNull(message = "物种不能为空")
            PetSpecies species,

            @NotNull(message = "体型不能为空")
            PetSizeLevel sizeLevel,

            @NotNull(message = "毛长不能为空")
            CoatType coatType,

            @NotNull(message = "售价不能为空")
            @DecimalMin(value = "0.01", message = "售价必须大于等于 0.01 元")
            BigDecimal price,

            @NotNull(message = "预计耗时不能为空")
            @Min(value = 5, message = "预计耗时不能少于 5 分钟")
            @Max(value = 480, message = "预计耗时不能超过 480 分钟")
            Integer durationMinutes,

            Integer enabled
    ) {
    }

    public record PricingMatrixRequest(
            @NotEmpty(message = "定价矩阵不能为空")
            List<@NotNull(message = "定价项不能为空") @Valid PricingEntry> pricings
    ) {
    }
}
