package com.petcare.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("service_pricing")
public class ServicePricing {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long serviceId;
    private String species;
    private String sizeLevel;
    private String coatType;
    private BigDecimal price;
    private Integer durationMinutes;
    private Integer enabled;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleted;
}
