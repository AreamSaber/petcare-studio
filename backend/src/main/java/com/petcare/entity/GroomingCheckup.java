package com.petcare.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.petcare.common.typehandler.StringListTypeHandler;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@TableName(value = "grooming_checkup", autoResultMap = true)
public class GroomingCheckup {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long appointmentId;
    private Long petId;
    private Long groomerId;
    private Integer alertConfirmed;
    private LocalDateTime alertConfirmedAt;
    private String skinStatus;
    private String earStatus;
    private String coatStatus;
    private String moodStatus;
    private BigDecimal weightKg;
    private Integer hasAbnormality;
    private Integer suitableForGrooming;
    private String findings;

    @TableField(typeHandler = StringListTypeHandler.class)
    private List<String> photoUrls;

    private String careAdvice;
    private String followUpStatus;
    private String followUpNote;
    private Long followedBy;
    private LocalDateTime followedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleted;
}
