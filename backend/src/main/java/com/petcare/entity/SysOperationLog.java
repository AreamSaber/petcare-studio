package com.petcare.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_operation_log")
public class SysOperationLog {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long operatorId;
    private String operatorName;
    private String operatorRole;
    private String module;
    private String action;
    private String requestMethod;
    private String requestPath;
    private String requestSummary;
    private String clientIp;
    private Integer success;
    private Integer durationMs;
    private LocalDateTime createdAt;
}
