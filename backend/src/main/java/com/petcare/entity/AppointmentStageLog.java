package com.petcare.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("appointment_stage_log")
public class AppointmentStageLog {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long appointmentId;
    private String fromStatus;
    private String toStatus;
    private String fromStage;
    private String toStage;
    private Long operatorId;
    private String operatorRole;
    private String note;
    private LocalDateTime createdAt;
}
