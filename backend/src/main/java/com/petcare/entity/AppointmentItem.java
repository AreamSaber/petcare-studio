package com.petcare.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("appointment_item")
public class AppointmentItem {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long appointmentId;
    private Long serviceId;
    private String serviceName;
    private String itemType;
    private BigDecimal unitPrice;
    private Integer durationMinutes;
    private LocalDateTime createdAt;
}
