package com.petcare.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.petcare.common.typehandler.StringListTypeHandler;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@TableName(value = "appointment_review", autoResultMap = true)
public class AppointmentReview {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long appointmentId;
    private Long ownerId;
    private Long groomerId;
    private Integer serviceRating;
    private Integer groomerRating;

    @TableField(typeHandler = StringListTypeHandler.class)
    private List<String> tags;

    private String content;

    @TableField(typeHandler = StringListTypeHandler.class)
    private List<String> imageUrls;

    private String merchantReply;
    private LocalDateTime repliedAt;
    private Integer visible;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleted;
}
