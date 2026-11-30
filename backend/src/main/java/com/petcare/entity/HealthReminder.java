package com.petcare.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("health_reminder")
public class HealthReminder {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long petId;
    private Long ownerId;
    private Long sourceRecordId;
    private Long ruleId;
    private String recordType;
    private String title;
    private LocalDate dueDate;
    private Integer advanceDays;
    private String status;
    private LocalDateTime completedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleted;
}
