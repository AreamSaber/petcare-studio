package com.petcare.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.petcare.common.typehandler.AlertTagSnapshot;
import com.petcare.common.typehandler.AlertTagSnapshotListTypeHandler;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

@Data
@TableName(value = "appointment", autoResultMap = true)
public class Appointment {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String orderNo;
    private Long ownerId;
    private Long petId;
    private Long groomerId;
    private Long scheduleId;
    private LocalDate appointmentDate;
    private LocalTime startTime;
    private LocalTime endTime;
    private Integer totalDurationMinutes;
    private BigDecimal totalAmount;
    private String status;
    private String serviceStage;
    private String payStatus;
    private LocalDateTime payTime;
    private LocalDateTime expireAt;
    private String verifyCode;

    @TableField(typeHandler = AlertTagSnapshotListTypeHandler.class)
    private List<AlertTagSnapshot> alertTagsSnapshot;

    private String ownerRemark;
    private Integer rescheduleCount;
    private String cancelRequestStatus;
    private String cancelReason;
    private LocalDateTime cancelledAt;
    private LocalDateTime completedAt;
    private Integer reviewed;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleted;
}
