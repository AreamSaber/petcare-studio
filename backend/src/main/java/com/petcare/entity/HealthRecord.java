package com.petcare.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.petcare.common.typehandler.StringListTypeHandler;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
@TableName(value = "health_record", autoResultMap = true)
public class HealthRecord {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long petId;
    private String recordType;
    private String title;
    private LocalDate recordDate;
    private LocalDate nextDueDate;
    private String institution;
    private String productOrDrug;
    private BigDecimal weightKg;
    private Integer isAbnormal;
    private String details;

    @TableField(typeHandler = StringListTypeHandler.class)
    private List<String> attachmentUrls;

    private Long sourceCheckupId;
    private Long createdBy;
    private String createdRole;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleted;
}
