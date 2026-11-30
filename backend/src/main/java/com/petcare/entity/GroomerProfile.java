package com.petcare.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("groomer_profile")
public class GroomerProfile {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String employeeNo;
    private String title;
    private String specialtySpecies;
    private Integer experienceYears;
    private String bio;
    private BigDecimal avgRating;
    private Integer completedOrders;
    private Integer workStatus;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleted;
}
