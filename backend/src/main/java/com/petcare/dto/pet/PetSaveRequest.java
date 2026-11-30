package com.petcare.dto.pet;

import com.petcare.common.enums.CoatType;
import com.petcare.common.enums.PetSizeLevel;
import com.petcare.common.enums.PetSpecies;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class PetSaveRequest {

    @NotBlank(message = "宠物昵称不能为空")
    @Size(max = 50, message = "宠物昵称不能超过 50 字")
    private String name;

    @NotNull(message = "物种不能为空")
    private PetSpecies species;

    @NotBlank(message = "品种不能为空")
    @Size(max = 64, message = "品种不能超过 64 字")
    private String breed;

    @Pattern(regexp = "^$|^(?i)(MALE|FEMALE|UNKNOWN)$", message = "宠物性别仅支持 MALE、FEMALE 或 UNKNOWN")
    @Size(max = 16, message = "宠物性别格式不正确")
    private String gender;
    private LocalDate birthday;

    @NotNull(message = "体重不能为空")
    @DecimalMin(value = "0.10", message = "体重需大于 0.1kg")
    @DecimalMax(value = "120.00", message = "体重不能超过 120kg")
    private BigDecimal weightKg;

    private PetSizeLevel sizeLevel;

    @NotNull(message = "毛发长度不能为空")
    private CoatType coatType;

    private Integer neutered;

    @Size(max = 64, message = "芯片号不能超过 64 字符")
    private String microchipNo;

    @Size(max = 255, message = "头像路径不能超过 255 字符")
    private String avatarUrl;

    @Size(max = 500, message = "备注不能超过 500 字")
    private String remark;
}
