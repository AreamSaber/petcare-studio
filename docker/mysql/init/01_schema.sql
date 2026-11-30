-- =============================================================================
-- 宠悦家（PetCare Studio）数据库初始化建表脚本 (MySQL 8.0 / InnoDB / utf8mb4)
-- 严格对齐 docs/SPEC.md §3.3 全部 19 张核心表
-- =============================================================================
SET NAMES utf8mb4;
SET TIME_ZONE = '+08:00';
USE petcare_db;

-- 1. 用户账号表
CREATE TABLE IF NOT EXISTS `sys_user` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `username` VARCHAR(32) NOT NULL COMMENT '登录用户名（唯一）',
    `phone` VARCHAR(20) NOT NULL COMMENT '手机号（唯一）',
    `password_hash` VARCHAR(100) NOT NULL COMMENT 'BCrypt 加密密码',
    `nickname` VARCHAR(50) NOT NULL COMMENT '显示昵称',
    `avatar_url` VARCHAR(255) NULL DEFAULT NULL COMMENT '头像相对路径',
    `role` VARCHAR(16) NOT NULL DEFAULT 'OWNER' COMMENT '角色：OWNER/GROOMER/ADMIN',
    `status` TINYINT(1) NOT NULL DEFAULT 1 COMMENT '状态：1正常 0禁用',
    `login_fail_count` INT NOT NULL DEFAULT 0 COMMENT '连续登录失败次数',
    `lock_until` DATETIME NULL DEFAULT NULL COMMENT '账号锁定截止时间',
    `token_version` INT NOT NULL DEFAULT 1 COMMENT 'JWT会话版本号，改密/重置密码/登出时递增',
    `last_login_at` DATETIME NULL DEFAULT NULL COMMENT '最近登录时间',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删 1已删',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_username` (`username`),
    UNIQUE KEY `uk_phone` (`phone`),
    KEY `idx_role_status` (`role`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户账号表';

-- 2. 洗护师扩展档案表
CREATE TABLE IF NOT EXISTS `groomer_profile` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '洗护师档案 ID',
    `user_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 sys_user.id（唯一）',
    `employee_no` VARCHAR(32) NOT NULL COMMENT '员工工号（唯一）',
    `title` VARCHAR(50) NOT NULL DEFAULT '资深洗护师' COMMENT '头衔',
    `specialty_species` VARCHAR(32) NOT NULL DEFAULT 'ALL' COMMENT '擅长物种：DOG/CAT/ALL',
    `experience_years` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '从业年限',
    `bio` VARCHAR(500) NULL DEFAULT NULL COMMENT '个人简介与擅长风格',
    `avg_rating` DECIMAL(3,2) NOT NULL DEFAULT 5.00 COMMENT '综合评价平均分',
    `completed_orders` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '累计完成订单数',
    `work_status` TINYINT(1) NOT NULL DEFAULT 1 COMMENT '接单状态：1在职可接单 0停用/离职',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删 1已删',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_id` (`user_id`),
    UNIQUE KEY `uk_employee_no` (`employee_no`),
    KEY `idx_species_status` (`specialty_species`, `work_status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='洗护师扩展档案表';

-- 3. 宠物基础档案表
CREATE TABLE IF NOT EXISTS `pet` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '宠物 ID',
    `owner_id` BIGINT UNSIGNED NOT NULL COMMENT '所属宠物主 sys_user.id',
    `name` VARCHAR(50) NOT NULL COMMENT '宠物昵称',
    `species` VARCHAR(16) NOT NULL COMMENT '物种：DOG/CAT',
    `breed` VARCHAR(64) NOT NULL COMMENT '品种',
    `gender` VARCHAR(16) NOT NULL DEFAULT 'UNKNOWN' COMMENT '性别：MALE/FEMALE/UNKNOWN',
    `birthday` DATE NULL DEFAULT NULL COMMENT '出生日期',
    `weight_kg` DECIMAL(5,2) NOT NULL COMMENT '当前最新体重（kg）',
    `size_level` VARCHAR(16) NOT NULL COMMENT '体型：SMALL/MEDIUM/LARGE',
    `coat_type` VARCHAR(16) NOT NULL COMMENT '毛长：SHORT/LONG',
    `neutered` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否绝育：0否 1是',
    `microchip_no` VARCHAR(64) NULL DEFAULT NULL COMMENT '芯片编号',
    `avatar_url` VARCHAR(255) NULL DEFAULT NULL COMMENT '宠物头像路径',
    `remark` VARCHAR(500) NULL DEFAULT NULL COMMENT '性格与日常照顾备注',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删 1已删',
    PRIMARY KEY (`id`),
    KEY `idx_owner_deleted` (`owner_id`, `deleted`),
    KEY `idx_species_size` (`species`, `size_level`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='宠物基础档案表';

-- 4. 宠物洗护禁忌与健康警示标签表
CREATE TABLE IF NOT EXISTS `pet_alert_tag` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `pet_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 pet.id',
    `tag_name` VARCHAR(50) NOT NULL COMMENT '标签名',
    `severity` VARCHAR(16) NOT NULL DEFAULT 'MEDIUM' COMMENT '风险等级：HIGH/MEDIUM/LOW',
    `description` VARCHAR(255) NULL DEFAULT NULL COMMENT '详细注意事项或过敏原说明',
    `created_by` BIGINT UNSIGNED NOT NULL COMMENT '添加人 sys_user.id',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删 1已删',
    PRIMARY KEY (`id`),
    KEY `idx_pet_severity` (`pet_id`, `severity`, `deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='宠物洗护禁忌与健康警示标签表';

-- 5. 洗护服务分类表
CREATE TABLE IF NOT EXISTS `service_category` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '分类 ID',
    `name` VARCHAR(50) NOT NULL COMMENT '分类名称（唯一）',
    `icon` VARCHAR(50) NULL DEFAULT NULL COMMENT 'Lucide 图标标识',
    `sort_order` INT NOT NULL DEFAULT 0 COMMENT '排序权重（越小越靠前）',
    `status` TINYINT(1) NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删 1已删',
    `active_name` VARCHAR(64) GENERATED ALWAYS AS (IF(`deleted` = 0, `name`, NULL)) STORED COMMENT '活跃态唯一分类名（软删后置NULL以允许重建同名分类）',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_category_active_name` (`active_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='洗护服务分类表';

-- 6. 洗护服务项目表
CREATE TABLE IF NOT EXISTS `service_item` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '服务项目 ID',
    `category_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 service_category.id',
    `name` VARCHAR(80) NOT NULL COMMENT '服务名称',
    `item_type` VARCHAR(16) NOT NULL DEFAULT 'PACKAGE' COMMENT '类型：PACKAGE主套餐 / ADDON可选加项',
    `applicable_species` VARCHAR(16) NOT NULL DEFAULT 'ALL' COMMENT '适用物种：DOG/CAT/ALL',
    `cover_url` VARCHAR(255) NULL DEFAULT NULL COMMENT '封面图路径',
    `summary` VARCHAR(255) NULL DEFAULT NULL COMMENT '一句话卖点简介',
    `service_steps` JSON NULL DEFAULT NULL COMMENT '服务步骤字符串数组 JSON',
    `is_featured` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否首页推荐',
    `sort_order` INT NOT NULL DEFAULT 0 COMMENT '排序权重',
    `status` TINYINT(1) NOT NULL DEFAULT 1 COMMENT '1上架 0下架',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删 1已删',
    PRIMARY KEY (`id`),
    KEY `idx_cat_type_status` (`category_id`, `item_type`, `status`, `deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='洗护服务项目表';

-- 7. 服务阶梯定价与耗时表
CREATE TABLE IF NOT EXISTS `service_pricing` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `service_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 service_item.id',
    `species` VARCHAR(16) NOT NULL COMMENT '物种：DOG/CAT',
    `size_level` VARCHAR(16) NOT NULL COMMENT '体型：SMALL/MEDIUM/LARGE',
    `coat_type` VARCHAR(16) NOT NULL COMMENT '毛长：SHORT/LONG',
    `price` DECIMAL(10,2) NOT NULL COMMENT '售价（元）',
    `duration_minutes` INT UNSIGNED NOT NULL COMMENT '预计耗时（分钟）',
    `enabled` TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否开放该规格',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删 1已删',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_service_spec` (`service_id`, `species`, `size_level`, `coat_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='服务阶梯定价与耗时表';

-- 8. 洗护师每日排班表（并发预约行锁锚点）
CREATE TABLE IF NOT EXISTS `groomer_schedule` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '排班 ID',
    `groomer_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 groomer_profile.id',
    `work_date` DATE NOT NULL COMMENT '排班日期',
    `start_time` TIME NOT NULL DEFAULT '09:00:00' COMMENT '上班开始时间',
    `end_time` TIME NOT NULL DEFAULT '18:00:00' COMMENT '下班结束时间',
    `break_start_time` TIME NULL DEFAULT '12:00:00' COMMENT '午休开始时间',
    `break_end_time` TIME NULL DEFAULT '13:00:00' COMMENT '午休结束时间',
    `max_orders` INT UNSIGNED NOT NULL DEFAULT 6 COMMENT '当日最大接单上限',
    `status` VARCHAR(16) NOT NULL DEFAULT 'WORKING' COMMENT '状态：WORKING/REST/LEAVE',
    `remark` VARCHAR(255) NULL DEFAULT NULL COMMENT '排班备注',
    `version` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删 1已删',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_groomer_date` (`groomer_id`, `work_date`),
    KEY `idx_date_status` (`work_date`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='洗护师每日排班表';

-- 9. 洗护预约主订单表
CREATE TABLE IF NOT EXISTS `appointment` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '预约订单 ID',
    `order_no` VARCHAR(32) NOT NULL COMMENT '业务订单号（唯一）',
    `owner_id` BIGINT UNSIGNED NOT NULL COMMENT '下单宠物主 sys_user.id',
    `pet_id` BIGINT UNSIGNED NOT NULL COMMENT '预约宠物 pet.id',
    `groomer_id` BIGINT UNSIGNED NOT NULL COMMENT '指派洗护师 groomer_profile.id',
    `schedule_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 groomer_schedule.id',
    `appointment_date` DATE NOT NULL COMMENT '预约服务日期',
    `start_time` TIME NOT NULL COMMENT '预约开始时间（30 分钟粒度）',
    `end_time` TIME NOT NULL COMMENT '预约结束时间（按槽位数对齐）',
    `total_duration_minutes` INT UNSIGNED NOT NULL COMMENT '预计服务总耗时（分钟）',
    `total_amount` DECIMAL(10,2) NOT NULL COMMENT '订单总金额（元）',
    `status` VARCHAR(20) NOT NULL DEFAULT 'PENDING_PAY' COMMENT '主状态：PENDING_PAY/CONFIRMED/IN_SERVICE/COMPLETED/CANCELLED/NO_SHOW',
    `service_stage` VARCHAR(20) NOT NULL DEFAULT 'NONE' COMMENT '服务子阶段：NONE/CHECKED_IN/PRE_CHECK/WASHING/GROOMING/READY_PICKUP/FINISHED',
    `pay_status` VARCHAR(16) NOT NULL DEFAULT 'UNPAID' COMMENT '支付状态：UNPAID/PAID/REFUNDING/REFUNDED',
    `pay_time` DATETIME NULL DEFAULT NULL COMMENT '模拟支付时间',
    `expire_at` DATETIME NULL DEFAULT NULL COMMENT '待支付超时时间（创建+15min）',
    `verify_code` VARCHAR(8) NULL DEFAULT NULL COMMENT '6 位数字到店核销码',
    `alert_tags_snapshot` JSON NULL DEFAULT NULL COMMENT '下单时宠物禁忌标签快照 JSON',
    `owner_remark` VARCHAR(500) NULL DEFAULT NULL COMMENT '宠物主下单备注',
    `reschedule_count` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '自助改期次数（上限 2）',
    `cancel_request_status` VARCHAR(16) NOT NULL DEFAULT 'NONE' COMMENT '人工退单/中止申请状态：NONE/PENDING/APPROVED/REJECTED',
    `cancel_reason` VARCHAR(255) NULL DEFAULT NULL COMMENT '取消或中止原因',
    `cancelled_at` DATETIME NULL DEFAULT NULL COMMENT '取消时间',
    `completed_at` DATETIME NULL DEFAULT NULL COMMENT '交接完成时间',
    `reviewed` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否已评价：0否 1是',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删 1已删',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_order_no` (`order_no`),
    KEY `idx_groomer_date_status` (`groomer_id`, `appointment_date`, `status`, `start_time`, `end_time`),
    KEY `idx_pet_date_status` (`pet_id`, `appointment_date`, `status`),
    KEY `idx_owner_created` (`owner_id`, `created_at`),
    KEY `idx_status_expire` (`status`, `expire_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='洗护预约主订单表';

-- 10. 预约服务项目快照表
CREATE TABLE IF NOT EXISTS `appointment_item` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `appointment_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 appointment.id',
    `service_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 service_item.id',
    `service_name` VARCHAR(80) NOT NULL COMMENT '服务名称快照',
    `item_type` VARCHAR(16) NOT NULL COMMENT 'PACKAGE / ADDON',
    `unit_price` DECIMAL(10,2) NOT NULL COMMENT '匹配阶梯单价快照（元）',
    `duration_minutes` INT UNSIGNED NOT NULL COMMENT '预计耗时快照（分钟）',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    KEY `idx_appointment_id` (`appointment_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='预约服务项目快照表';

-- 11. 预约状态与服务进度流转日志表
CREATE TABLE IF NOT EXISTS `appointment_stage_log` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '日志 ID',
    `appointment_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 appointment.id',
    `from_status` VARCHAR(20) NULL DEFAULT NULL COMMENT '变更前主状态',
    `to_status` VARCHAR(20) NOT NULL COMMENT '变更后主状态',
    `from_stage` VARCHAR(20) NULL DEFAULT NULL COMMENT '变更前子阶段',
    `to_stage` VARCHAR(20) NOT NULL COMMENT '变更后子阶段',
    `operator_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '操作人 ID（系统任务为 NULL）',
    `operator_role` VARCHAR(16) NOT NULL DEFAULT 'SYSTEM' COMMENT 'OWNER/GROOMER/ADMIN/SYSTEM',
    `note` VARCHAR(255) NULL DEFAULT NULL COMMENT '变更说明',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '变更时间',
    PRIMARY KEY (`id`),
    KEY `idx_appt_created` (`appointment_id`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='预约状态与服务进度流转日志表';

-- 12. 洗护服务评价表
CREATE TABLE IF NOT EXISTS `appointment_review` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '评价 ID',
    `appointment_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 appointment.id（唯一，1单1评）',
    `owner_id` BIGINT UNSIGNED NOT NULL COMMENT '宠物主 sys_user.id',
    `groomer_id` BIGINT UNSIGNED NOT NULL COMMENT '洗护师 groomer_profile.id',
    `service_rating` TINYINT UNSIGNED NOT NULL COMMENT '整体服务评分（1~5）',
    `groomer_rating` TINYINT UNSIGNED NOT NULL COMMENT '洗护师专业评分（1~5）',
    `tags` JSON NULL DEFAULT NULL COMMENT '快捷标签数组 JSON',
    `content` VARCHAR(500) NULL DEFAULT NULL COMMENT '评价正文',
    `image_urls` JSON NULL DEFAULT NULL COMMENT '评价晒图路径数组 JSON',
    `merchant_reply` VARCHAR(500) NULL DEFAULT NULL COMMENT '门店官方回复',
    `replied_at` DATETIME NULL DEFAULT NULL COMMENT '回复时间',
    `visible` TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否前台可见：1可见 0管理员隐藏',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删 1已删',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_review_appt` (`appointment_id`),
    KEY `idx_groomer_visible` (`groomer_id`, `visible`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='洗护服务评价表';

-- 13. 洗护前健康初检记录表
CREATE TABLE IF NOT EXISTS `grooming_checkup` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '初检记录 ID',
    `appointment_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 appointment.id（唯一）',
    `pet_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 pet.id',
    `groomer_id` BIGINT UNSIGNED NOT NULL COMMENT '执行初检洗护师 groomer_profile.id',
    `alert_confirmed` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否已强制确认宠物禁忌标签：1已确认',
    `alert_confirmed_at` DATETIME NULL DEFAULT NULL COMMENT '禁忌确认时间戳',
    `skin_status` VARCHAR(20) NOT NULL DEFAULT 'NORMAL' COMMENT 'NORMAL/REDNESS/DANDRUFF/PARASITE/WOUND',
    `ear_status` VARCHAR(20) NOT NULL DEFAULT 'NORMAL' COMMENT 'NORMAL/DIRTY/INFLAMED',
    `coat_status` VARCHAR(20) NOT NULL DEFAULT 'NORMAL' COMMENT 'NORMAL/SLIGHT_MAT/SEVERE_MAT',
    `mood_status` VARCHAR(20) NOT NULL DEFAULT 'CALM' COMMENT 'CALM/NERVOUS/STRESSED',
    `weight_kg` DECIMAL(5,2) NULL DEFAULT NULL COMMENT '当次门店称重（kg）',
    `has_abnormality` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否存在任一异常：1异常 0正常',
    `suitable_for_grooming` TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否适宜继续洗护：1适宜 0建议中止',
    `findings` VARCHAR(500) NULL DEFAULT NULL COMMENT '初检异常描述与观察备注',
    `photo_urls` JSON NULL DEFAULT NULL COMMENT '初检实拍照片路径数组 JSON',
    `care_advice` VARCHAR(500) NULL DEFAULT NULL COMMENT '洗护后居家护理建议',
    `follow_up_status` VARCHAR(16) NOT NULL DEFAULT 'NONE' COMMENT '管理员异常跟进：NONE/PENDING/FOLLOWED',
    `follow_up_note` VARCHAR(500) NULL DEFAULT NULL COMMENT '管理员回访跟进记录',
    `followed_by` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '跟进管理员 sys_user.id',
    `followed_at` DATETIME NULL DEFAULT NULL COMMENT '跟进时间',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删 1已删',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_checkup_appt` (`appointment_id`),
    KEY `idx_pet_created` (`pet_id`, `created_at`),
    KEY `idx_abnormal_followup` (`has_abnormality`, `follow_up_status`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='洗护前健康初检记录表';

-- 14. 宠物全生命周期健康记录表
CREATE TABLE IF NOT EXISTS `health_record` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '健康记录 ID',
    `pet_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 pet.id',
    `record_type` VARCHAR(24) NOT NULL COMMENT 'VACCINE/DEWORM_INTERNAL/DEWORM_EXTERNAL/CHECKUP/WEIGHT/GROOMING_CHECK',
    `title` VARCHAR(100) NOT NULL COMMENT '记录标题',
    `record_date` DATE NOT NULL COMMENT '执行/检查日期',
    `next_due_date` DATE NULL DEFAULT NULL COMMENT '下次到期/复诊日期',
    `institution` VARCHAR(100) NULL DEFAULT NULL COMMENT '接种机构/医院/门店名称',
    `product_or_drug` VARCHAR(100) NULL DEFAULT NULL COMMENT '疫苗名称/驱虫药名/用药说明',
    `weight_kg` DECIMAL(5,2) NULL DEFAULT NULL COMMENT '体重数值（kg）',
    `is_abnormal` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否健康异常标红',
    `details` TEXT NULL DEFAULT NULL COMMENT '症状、诊断、初检结构化摘要与护理建议',
    `attachment_urls` JSON NULL DEFAULT NULL COMMENT '凭证/病历/初检照片路径数组 JSON',
    `source_checkup_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '洗护初检来源 grooming_checkup.id',
    `created_by` BIGINT UNSIGNED NOT NULL COMMENT '创建人 sys_user.id',
    `created_role` VARCHAR(16) NOT NULL COMMENT '创建来源角色：OWNER/GROOMER/ADMIN',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删 1已删',
    PRIMARY KEY (`id`),
    KEY `idx_pet_type_date` (`pet_id`, `record_type`, `record_date`),
    KEY `idx_source_checkup` (`source_checkup_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='宠物全生命周期健康记录表';

-- 15. 健康提醒标准周期模板表
CREATE TABLE IF NOT EXISTS `health_reminder_rule` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '规则模板 ID',
    `species` VARCHAR(16) NOT NULL DEFAULT 'ALL' COMMENT '适用物种：DOG/CAT/ALL',
    `record_type` VARCHAR(24) NOT NULL COMMENT 'VACCINE/DEWORM_INTERNAL/DEWORM_EXTERNAL',
    `item_name` VARCHAR(80) NOT NULL COMMENT '标准项目名',
    `interval_days` INT UNSIGNED NOT NULL COMMENT '推荐间隔天数',
    `advance_days` INT UNSIGNED NOT NULL DEFAULT 7 COMMENT '提前提醒天数',
    `description` VARCHAR(255) NULL DEFAULT NULL COMMENT '科普与提醒说明',
    `enabled` TINYINT(1) NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删 1已删',
    PRIMARY KEY (`id`),
    KEY `idx_species_type_enabled` (`species`, `record_type`, `enabled`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='健康提醒标准周期模板表';

-- 16. 宠物健康到期提醒任务表
CREATE TABLE IF NOT EXISTS `health_reminder` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '提醒任务 ID',
    `pet_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 pet.id',
    `owner_id` BIGINT UNSIGNED NOT NULL COMMENT '冗余宠物主 sys_user.id',
    `source_record_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '触发来源 health_record.id',
    `rule_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '匹配模板 health_reminder_rule.id',
    `record_type` VARCHAR(24) NOT NULL COMMENT 'VACCINE/DEWORM_INTERNAL/DEWORM_EXTERNAL/CHECKUP',
    `title` VARCHAR(100) NOT NULL COMMENT '提醒标题',
    `due_date` DATE NOT NULL COMMENT '到期日期',
    `advance_days` INT UNSIGNED NOT NULL DEFAULT 7 COMMENT '提前提醒天数',
    `status` VARCHAR(16) NOT NULL DEFAULT 'UPCOMING' COMMENT 'UPCOMING/DUE_SOON/OVERDUE/DONE/IGNORED',
    `completed_at` DATETIME NULL DEFAULT NULL COMMENT '标记完成时间',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删 1已删',
    PRIMARY KEY (`id`),
    KEY `idx_owner_status_due` (`owner_id`, `status`, `due_date`),
    KEY `idx_status_due` (`status`, `due_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='宠物健康到期提醒任务表';

-- 17. 站内消息通知表
CREATE TABLE IF NOT EXISTS `sys_notification` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '通知 ID',
    `user_id` BIGINT UNSIGNED NOT NULL COMMENT '接收用户 sys_user.id',
    `category` VARCHAR(24) NOT NULL COMMENT 'APPOINTMENT/HEALTH_REMINDER/HEALTH_ALERT/SYSTEM',
    `title` VARCHAR(120) NOT NULL COMMENT '通知标题',
    `content` VARCHAR(500) NOT NULL COMMENT '通知正文',
    `biz_type` VARCHAR(32) NULL DEFAULT NULL COMMENT '关联业务类型',
    `biz_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '关联业务主键 ID',
    `is_read` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否已读：0未读 1已读',
    `read_at` DATETIME NULL DEFAULT NULL COMMENT '已读时间',
    `dedupe_key` VARCHAR(120) NULL DEFAULT NULL COMMENT '幂等去重键（非空唯一）',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_dedupe_key` (`dedupe_key`),
    KEY `idx_user_read_created` (`user_id`, `is_read`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='站内消息通知表';

-- 18. 首页轮播图与门店公告表
CREATE TABLE IF NOT EXISTS `sys_banner_notice` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `content_type` VARCHAR(16) NOT NULL COMMENT 'BANNER轮播图 / NOTICE门店公告',
    `title` VARCHAR(100) NOT NULL COMMENT '标题',
    `image_url` VARCHAR(255) NULL DEFAULT NULL COMMENT '轮播图片路径',
    `content` TEXT NULL DEFAULT NULL COMMENT '公告正文',
    `link_url` VARCHAR(255) NULL DEFAULT NULL COMMENT '点击跳转站内路由',
    `is_pinned` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否置顶',
    `sort_order` INT NOT NULL DEFAULT 0 COMMENT '排序权重',
    `status` TINYINT(1) NOT NULL DEFAULT 1 COMMENT '1已发布 0草稿/下线',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删 1已删',
    PRIMARY KEY (`id`),
    KEY `idx_type_status_sort` (`content_type`, `status`, `sort_order`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='首页轮播图与门店公告表';

-- 19. 系统关键操作审计日志表
CREATE TABLE IF NOT EXISTS `sys_operation_log` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '日志 ID',
    `operator_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '操作人 ID',
    `operator_name` VARCHAR(50) NULL DEFAULT NULL COMMENT '操作人用户名/昵称',
    `operator_role` VARCHAR(16) NULL DEFAULT NULL COMMENT '操作人角色',
    `module` VARCHAR(32) NOT NULL COMMENT '业务模块',
    `action` VARCHAR(64) NOT NULL COMMENT '操作动作说明',
    `request_method` VARCHAR(10) NOT NULL COMMENT 'HTTP Method',
    `request_path` VARCHAR(200) NOT NULL COMMENT '请求 URI',
    `request_summary` VARCHAR(1000) NULL DEFAULT NULL COMMENT '脱敏后请求参数摘要',
    `client_ip` VARCHAR(45) NULL DEFAULT NULL COMMENT '客户端 IP',
    `success` TINYINT(1) NOT NULL DEFAULT 1 COMMENT '1成功 0失败',
    `duration_ms` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '耗时（毫秒）',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
    PRIMARY KEY (`id`),
    KEY `idx_module_created` (`module`, `created_at`),
    KEY `idx_operator_created` (`operator_id`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='系统关键操作审计日志表';
