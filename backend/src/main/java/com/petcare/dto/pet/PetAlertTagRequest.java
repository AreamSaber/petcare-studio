package com.petcare.dto.pet;

import com.petcare.common.enums.AlertSeverity;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class PetAlertTagRequest {

    @NotBlank(message = "禁忌标签名称不能为空")
    @Size(max = 50, message = "标签名称不能超过 50 字")
    private String tagName;

    @NotNull(message = "风险等级不能为空")
    private AlertSeverity severity;

    @Size(max = 255, message = "详细说明不能超过 255 字")
    private String description;
}
