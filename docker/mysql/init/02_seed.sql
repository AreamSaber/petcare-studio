-- =============================================================================
-- 宠悦家（PetCare Studio）演示种子数据脚本
-- 所有默认演示账号统一明文密码：PetCare@2026
-- =============================================================================
SET NAMES utf8mb4;
SET TIME_ZONE = '+08:00';
USE petcare_db;

-- 1. 默认演示账号（5 个：1 管理员 + 2 洗护师 + 2 宠物主）
INSERT INTO `sys_user` (`id`, `username`, `phone`, `password_hash`, `nickname`, `avatar_url`, `role`, `status`) VALUES
(1, 'admin',        '13800000001', '$2b$10$XzVmb32Aa6xr6hswYK729.NMVOWsNgVZRbLq0JqyetsgtN3w9t/zS', '店长小悦', NULL, 'ADMIN',   1),
(2, 'groomer_lin',  '13800000002', '$2b$10$XzVmb32Aa6xr6hswYK729.NMVOWsNgVZRbLq0JqyetsgtN3w9t/zS', '林小暖',   NULL, 'GROOMER', 1),
(3, 'groomer_chen', '13800000003', '$2b$10$XzVmb32Aa6xr6hswYK729.NMVOWsNgVZRbLq0JqyetsgtN3w9t/zS', '陈知远',   NULL, 'GROOMER', 1),
(4, 'owner_su',     '13900000001', '$2b$10$XzVmb32Aa6xr6hswYK729.NMVOWsNgVZRbLq0JqyetsgtN3w9t/zS', '苏晴',     NULL, 'OWNER',   1),
(5, 'owner_zhou',   '13900000002', '$2b$10$XzVmb32Aa6xr6hswYK729.NMVOWsNgVZRbLq0JqyetsgtN3w9t/zS', '周航',     NULL, 'OWNER',   1);

-- 2. 洗护师扩展档案（2 名）
INSERT INTO `groomer_profile` (`id`, `user_id`, `employee_no`, `title`, `specialty_species`, `experience_years`, `bio`, `avg_rating`, `completed_orders`, `work_status`) VALUES
(1, 2, 'G001', '首席犬猫美容师', 'ALL', 6, '国家高级宠物美容师认证，擅长猫咪低应激洗护与小型犬泰迪/比熊日系甜美造型，细致温柔。', 5.00, 128, 1),
(2, 3, 'G002', '资深犬类洗护师', 'DOG', 4, '专注中大型犬深度去浮毛与皮肤舒缓药浴，具备丰富的双层毛护理及应激安抚经验。', 4.88, 96, 1);

-- 3. 宠物基础档案（3 只）
INSERT INTO `pet` (`id`, `owner_id`, `name`, `species`, `breed`, `gender`, `birthday`, `weight_kg`, `size_level`, `coat_type`, `neutered`, `microchip_no`, `avatar_url`, `remark`) VALUES
(101, 4, '糯米', 'DOG', '泰迪',     'FEMALE', '2023-05-12', 4.50,  'SMALL', 'LONG',  1, 'CN900128001001', NULL, '性格粘人，但对高风速吹风机较敏感，吹干请调轻柔低噪档。'),
(102, 4, '汤圆', 'CAT', '英国短毛猫', 'MALE',   '2024-02-18', 4.80,  'SMALL', 'SHORT', 1, 'CN900128001002', NULL, '居家胆小，初次接触陌生人需要 2 分钟轻声安抚。'),
(103, 5, '大黄', 'DOG', '金毛寻回犬', 'MALE',   '2022-09-01', 29.50, 'LARGE', 'LONG',  1, 'CN900128002001', NULL, '非常温顺亲人，爱玩水，洗完澡喜欢吃冻干奖励。');

-- 4. 宠物洗护禁忌与健康警示标签（4 条）
INSERT INTO `pet_alert_tag` (`id`, `pet_id`, `tag_name`, `severity`, `description`, `created_by`) VALUES
(1, 101, '吹风应激',   'HIGH',   '高风速或强噪音会剧烈紧张发抖，必须使用低噪柔风烘干', 4),
(2, 101, '耳道易发炎', 'MEDIUM', '洗浴过程注意耳道防进水，洗后需彻底轻柔擦干',       4),
(3, 102, '皮肤敏感',   'MEDIUM', '换季易起皮屑，仅限使用低敏无香氨基酸沐浴露',         4),
(4, 103, '关节保护',   'LOW',    '大型犬进出浴缸需使用防滑坡道，避免跳跃损伤髋关节',   5);

-- 5. 洗护服务分类（4 个）
INSERT INTO `service_category` (`id`, `name`, `icon`, `sort_order`, `status`) VALUES
(1, '基础洗护', 'Droplets', 1, 1),
(2, '精致造型', 'Scissors', 2, 1),
(3, '舒缓SPA',  'Sparkles', 3, 1),
(4, '单项加购', 'PlusCircle', 4, 1);

-- 6. 洗护服务项目（4 主套餐 PACKAGE + 4 可选加项 ADDON）
INSERT INTO `service_item` (`id`, `category_id`, `name`, `item_type`, `applicable_species`, `cover_url`, `summary`, `service_steps`, `is_featured`, `sort_order`, `status`) VALUES
(1, 1, '轻柔净护基础洗浴套餐', 'PACKAGE', 'ALL', NULL, '温和氨基酸洁净 + 健康初检 + 眼耳指甲脚底基础护理',
 '["洗护前健康初检","梳理开结与浮毛清理","温水氨基酸双遍洗浴","低噪柔风烘干拉毛","耳道清洁/修剪指甲/脚底毛修剪"]', 1, 1, 1),
(2, 2, '日系精致全身造型套餐', 'PACKAGE', 'DOG', NULL, '基础净护洗浴 + 资深美容师一对一全身精剪造型',
 '["洗护前健康初检","深度洗浴与护毛素滋养","拉直吹干与蓬松定型","全身手工精剪造型","面部微调与香氛定型"]', 1, 2, 1),
(3, 3, '草本低敏舒缓 SPA 护理套餐', 'PACKAGE', 'ALL', NULL, '针对换季敏感肌、皮屑与干枯毛发定制碳酸泉 SPA 护理',
 '["洗护前皮肤与耳道初检","温润低敏洁肤","碳酸泉气泡恒温 SPA 泡浴","天然燕麦舒缓保湿精华导入","低温柔风吹护"]', 1, 3, 1),
(4, 1, '猫咪专属零应激静音洗护', 'PACKAGE', 'CAT', NULL, '独立安静猫咪房 + 费洛蒙安抚 + 去油去黑下巴深度净护',
 '["费洛蒙环境安抚与健康初检","去油膏与下巴深层清洁","无香低敏洗浴","静音烘干箱温控烘干","剪指甲与梳毛"]', 1, 4, 1),
(5, 4, '专业耳道深度清洁护理', 'ADDON', 'ALL', NULL, '温和植物洁耳液深度溶解耳垢，预防耳螨与异味', '["耳道检查","温和洁耳液滴入按摩","无菌棉片轻柔擦拭"]', 0, 10, 1),
(6, 4, '口腔清新洁牙护理', 'ADDON', 'ALL', NULL, '宠物专用酶解牙膏轻柔刷牙，减少牙垢与口气', '["口腔状态观察","宠物指套软毛刷清洁","口腔清新喷雾"]', 0, 11, 1),
(7, 4, '轻度局部开结护理', 'ADDON', 'ALL', NULL, '配合柔顺开结喷雾温和解开耳后、腋下局部毛结', '["定位局部毛结","喷涂植物柔顺剂","针梳逐层无痛开结"]', 0, 12, 1),
(8, 4, '肉垫蜂蜡滋润修护', 'ADDON', 'ALL', NULL, '天然蜂蜡深层滋养干裂脚掌肉垫，柔嫩防滑', '["脚底温水洁净","修剪脚底杂毛","涂抹天然蜂蜡按摩吸收"]', 0, 13, 1);

-- 7. 服务阶梯定价与耗时矩阵（DOG/CAT × SMALL/MEDIUM/LARGE × SHORT/LONG）
INSERT INTO `service_pricing` (`service_id`, `species`, `size_level`, `coat_type`, `price`, `duration_minutes`, `enabled`) VALUES
-- 套餐 1：轻柔净护基础洗浴套餐 (ALL)
(1, 'DOG', 'SMALL',  'SHORT', 68.00,  45, 1),
(1, 'DOG', 'SMALL',  'LONG',  88.00,  60, 1),
(1, 'DOG', 'MEDIUM', 'SHORT', 98.00,  60, 1),
(1, 'DOG', 'MEDIUM', 'LONG',  128.00, 75, 1),
(1, 'DOG', 'LARGE',  'SHORT', 148.00, 75, 1),
(1, 'DOG', 'LARGE',  'LONG',  188.00, 90, 1),
(1, 'CAT', 'SMALL',  'SHORT', 88.00,  60, 1),
(1, 'CAT', 'SMALL',  'LONG',  118.00, 75, 1),
(1, 'CAT', 'MEDIUM', 'SHORT', 108.00, 60, 1),
(1, 'CAT', 'MEDIUM', 'LONG',  138.00, 90, 1),
(1, 'CAT', 'LARGE',  'SHORT', 128.00, 90, 1),
(1, 'CAT', 'LARGE',  'LONG',  168.00, 120, 1),
-- 套餐 2：日系精致全身造型套餐 (DOG)
(2, 'DOG', 'SMALL',  'SHORT', 158.00, 90,  1),
(2, 'DOG', 'SMALL',  'LONG',  188.00, 120, 1),
(2, 'DOG', 'MEDIUM', 'SHORT', 218.00, 120, 1),
(2, 'DOG', 'MEDIUM', 'LONG',  258.00, 150, 1),
(2, 'DOG', 'LARGE',  'SHORT', 288.00, 150, 1),
(2, 'DOG', 'LARGE',  'LONG',  338.00, 180, 1),
-- 套餐 3：草本低敏舒缓 SPA 护理套餐 (ALL)
(3, 'DOG', 'SMALL',  'SHORT', 128.00, 60,  1),
(3, 'DOG', 'SMALL',  'LONG',  148.00, 75,  1),
(3, 'DOG', 'MEDIUM', 'SHORT', 168.00, 75,  1),
(3, 'DOG', 'MEDIUM', 'LONG',  198.00, 90,  1),
(3, 'DOG', 'LARGE',  'SHORT', 228.00, 90,  1),
(3, 'DOG', 'LARGE',  'LONG',  268.00, 120, 1),
(3, 'CAT', 'SMALL',  'SHORT', 148.00, 75,  1),
(3, 'CAT', 'SMALL',  'LONG',  178.00, 90,  1),
(3, 'CAT', 'MEDIUM', 'SHORT', 168.00, 75,  1),
(3, 'CAT', 'MEDIUM', 'LONG',  198.00, 90,  1),
(3, 'CAT', 'LARGE',  'SHORT', 198.00, 90,  1),
(3, 'CAT', 'LARGE',  'LONG',  228.00, 120, 1),
-- 套餐 4：猫咪专属零应激静音洗护 (CAT)
(4, 'CAT', 'SMALL',  'SHORT', 118.00, 60,  1),
(4, 'CAT', 'SMALL',  'LONG',  148.00, 90,  1),
(4, 'CAT', 'MEDIUM', 'SHORT', 138.00, 75,  1),
(4, 'CAT', 'MEDIUM', 'LONG',  168.00, 90,  1),
(4, 'CAT', 'LARGE',  'SHORT', 158.00, 90,  1),
(4, 'CAT', 'LARGE',  'LONG',  198.00, 120, 1),
-- 加项 5：专业耳道深度清洁护理 (ALL)
(5, 'DOG', 'SMALL',  'SHORT', 28.00, 15, 1), (5, 'DOG', 'SMALL',  'LONG', 28.00, 15, 1),
(5, 'DOG', 'MEDIUM', 'SHORT', 32.00, 15, 1), (5, 'DOG', 'MEDIUM', 'LONG', 32.00, 15, 1),
(5, 'DOG', 'LARGE',  'SHORT', 38.00, 15, 1), (5, 'DOG', 'LARGE',  'LONG', 38.00, 15, 1),
(5, 'CAT', 'SMALL',  'SHORT', 28.00, 15, 1), (5, 'CAT', 'SMALL',  'LONG', 28.00, 15, 1),
(5, 'CAT', 'MEDIUM', 'SHORT', 28.00, 15, 1), (5, 'CAT', 'MEDIUM', 'LONG', 28.00, 15, 1),
(5, 'CAT', 'LARGE',  'SHORT', 32.00, 15, 1), (5, 'CAT', 'LARGE',  'LONG', 32.00, 15, 1),
-- 加项 6：口腔清新洁牙护理 (ALL)
(6, 'DOG', 'SMALL',  'SHORT', 30.00, 15, 1), (6, 'DOG', 'SMALL',  'LONG', 30.00, 15, 1),
(6, 'DOG', 'MEDIUM', 'SHORT', 35.00, 15, 1), (6, 'DOG', 'MEDIUM', 'LONG', 35.00, 15, 1),
(6, 'DOG', 'LARGE',  'SHORT', 40.00, 15, 1), (6, 'DOG', 'LARGE',  'LONG', 40.00, 15, 1),
(6, 'CAT', 'SMALL',  'SHORT', 30.00, 15, 1), (6, 'CAT', 'SMALL',  'LONG', 30.00, 15, 1),
(6, 'CAT', 'MEDIUM', 'SHORT', 30.00, 15, 1), (6, 'CAT', 'MEDIUM', 'LONG', 30.00, 15, 1),
(6, 'CAT', 'LARGE',  'SHORT', 35.00, 15, 1), (6, 'CAT', 'LARGE',  'LONG', 35.00, 15, 1),
-- 加项 7：轻度局部开结护理 (ALL)
(7, 'DOG', 'SMALL',  'SHORT', 35.00, 15, 1), (7, 'DOG', 'SMALL',  'LONG', 45.00, 20, 1),
(7, 'DOG', 'MEDIUM', 'SHORT', 45.00, 20, 1), (7, 'DOG', 'MEDIUM', 'LONG', 58.00, 30, 1),
(7, 'DOG', 'LARGE',  'SHORT', 58.00, 25, 1), (7, 'DOG', 'LARGE',  'LONG', 78.00, 30, 1),
(7, 'CAT', 'SMALL',  'SHORT', 35.00, 15, 1), (7, 'CAT', 'SMALL',  'LONG', 48.00, 20, 1),
(7, 'CAT', 'MEDIUM', 'SHORT', 38.00, 15, 1), (7, 'CAT', 'MEDIUM', 'LONG', 55.00, 25, 1),
(7, 'CAT', 'LARGE',  'SHORT', 48.00, 20, 1), (7, 'CAT', 'LARGE',  'LONG', 68.00, 30, 1),
-- 加项 8：肉垫蜂蜡滋润修护 (ALL)
(8, 'DOG', 'SMALL',  'SHORT', 25.00, 10, 1), (8, 'DOG', 'SMALL',  'LONG', 25.00, 10, 1),
(8, 'DOG', 'MEDIUM', 'SHORT', 28.00, 10, 1), (8, 'DOG', 'MEDIUM', 'LONG', 28.00, 10, 1),
(8, 'DOG', 'LARGE',  'SHORT', 32.00, 15, 1), (8, 'DOG', 'LARGE',  'LONG', 32.00, 15, 1),
(8, 'CAT', 'SMALL',  'SHORT', 25.00, 10, 1), (8, 'CAT', 'SMALL',  'LONG', 25.00, 10, 1),
(8, 'CAT', 'MEDIUM', 'SHORT', 25.00, 10, 1), (8, 'CAT', 'MEDIUM', 'LONG', 25.00, 10, 1),
(8, 'CAT', 'LARGE',  'SHORT', 28.00, 15, 1), (8, 'CAT', 'LARGE',  'LONG', 28.00, 15, 1);

-- 8. 洗护师未来 14 天动态排班（2 人 × 14 天 = 28 条 + 1 条 5 天前历史排班用于演示已完成订单）
INSERT INTO `groomer_schedule` (`id`, `groomer_id`, `work_date`, `start_time`, `end_time`, `break_start_time`, `break_end_time`, `max_orders`, `status`, `remark`) VALUES
(1,  1, CURDATE() - INTERVAL 5 DAY, '09:00:00', '18:00:00', '12:00:00', '13:00:00', 6, 'WORKING', '历史排班（演示）'),
(2,  1, CURDATE() + INTERVAL 0 DAY, '09:00:00', '18:00:00', '12:00:00', '13:00:00', 6, 'WORKING', NULL),
(3,  1, CURDATE() + INTERVAL 1 DAY, '09:00:00', '18:00:00', '12:00:00', '13:00:00', 6, 'WORKING', NULL),
(4,  1, CURDATE() + INTERVAL 2 DAY, '09:00:00', '18:00:00', '12:00:00', '13:00:00', 6, 'WORKING', NULL),
(5,  1, CURDATE() + INTERVAL 3 DAY, '09:00:00', '18:00:00', '12:00:00', '13:00:00', 6, 'WORKING', NULL),
(6,  1, CURDATE() + INTERVAL 4 DAY, '09:00:00', '18:00:00', '12:00:00', '13:00:00', 6, 'WORKING', NULL),
(7,  1, CURDATE() + INTERVAL 5 DAY, '09:00:00', '18:00:00', '12:00:00', '13:00:00', 6, 'WORKING', NULL),
(8,  1, CURDATE() + INTERVAL 6 DAY, '09:00:00', '18:00:00', '12:00:00', '13:00:00', 6, 'WORKING', NULL),
(9,  1, CURDATE() + INTERVAL 7 DAY, '09:00:00', '18:00:00', '12:00:00', '13:00:00', 6, 'WORKING', NULL),
(10, 1, CURDATE() + INTERVAL 8 DAY, '09:00:00', '18:00:00', '12:00:00', '13:00:00', 6, 'WORKING', NULL),
(11, 1, CURDATE() + INTERVAL 9 DAY, '09:00:00', '18:00:00', '12:00:00', '13:00:00', 6, 'WORKING', NULL),
(12, 1, CURDATE() + INTERVAL 10 DAY,'09:00:00', '18:00:00', '12:00:00', '13:00:00', 6, 'WORKING', NULL),
(13, 1, CURDATE() + INTERVAL 11 DAY,'09:00:00', '18:00:00', '12:00:00', '13:00:00', 6, 'WORKING', NULL),
(14, 1, CURDATE() + INTERVAL 12 DAY,'09:00:00', '18:00:00', '12:00:00', '13:00:00', 6, 'WORKING', NULL),
(15, 1, CURDATE() + INTERVAL 13 DAY,'09:00:00', '18:00:00', '12:00:00', '13:00:00', 6, 'WORKING', NULL),
(16, 2, CURDATE() + INTERVAL 0 DAY, '10:00:00', '19:00:00', '12:30:00', '13:30:00', 6, 'WORKING', NULL),
(17, 2, CURDATE() + INTERVAL 1 DAY, '10:00:00', '19:00:00', '12:30:00', '13:30:00', 6, 'WORKING', NULL),
(18, 2, CURDATE() + INTERVAL 2 DAY, '10:00:00', '19:00:00', '12:30:00', '13:30:00', 6, 'WORKING', NULL),
(19, 2, CURDATE() + INTERVAL 3 DAY, '10:00:00', '19:00:00', '12:30:00', '13:30:00', 6, 'WORKING', NULL),
(20, 2, CURDATE() + INTERVAL 4 DAY, '10:00:00', '19:00:00', '12:30:00', '13:30:00', 6, 'WORKING', NULL),
(21, 2, CURDATE() + INTERVAL 5 DAY, '10:00:00', '19:00:00', '12:30:00', '13:30:00', 6, 'WORKING', NULL),
(22, 2, CURDATE() + INTERVAL 6 DAY, '10:00:00', '19:00:00', '12:30:00', '13:30:00', 6, 'WORKING', NULL),
(23, 2, CURDATE() + INTERVAL 7 DAY, '10:00:00', '19:00:00', '12:30:00', '13:30:00', 6, 'WORKING', NULL),
(24, 2, CURDATE() + INTERVAL 8 DAY, '10:00:00', '19:00:00', '12:30:00', '13:30:00', 6, 'WORKING', NULL),
(25, 2, CURDATE() + INTERVAL 9 DAY, '10:00:00', '19:00:00', '12:30:00', '13:30:00', 6, 'WORKING', NULL),
(26, 2, CURDATE() + INTERVAL 10 DAY,'10:00:00', '19:00:00', '12:30:00', '13:30:00', 6, 'WORKING', NULL),
(27, 2, CURDATE() + INTERVAL 11 DAY,'10:00:00', '19:00:00', '12:30:00', '13:30:00', 6, 'WORKING', NULL),
(28, 2, CURDATE() + INTERVAL 12 DAY,'10:00:00', '19:00:00', '12:30:00', '13:30:00', 6, 'WORKING', NULL),
(29, 2, CURDATE() + INTERVAL 13 DAY,'10:00:00', '19:00:00', '12:30:00', '13:30:00', 6, 'WORKING', NULL);

-- 9. 演示预约订单（1 笔已完成带初检与评价 + 1 笔今日待核销）
INSERT INTO `appointment` (
    `id`, `order_no`, `owner_id`, `pet_id`, `groomer_id`, `schedule_id`,
    `appointment_date`, `start_time`, `end_time`, `total_duration_minutes`, `total_amount`,
    `status`, `service_stage`, `pay_status`, `pay_time`, `expire_at`, `verify_code`,
    `alert_tags_snapshot`, `owner_remark`, `reschedule_count`, `cancel_request_status`,
    `completed_at`, `reviewed`
) VALUES
(1001, 'PC202611250001', 4, 101, 1, 1,
 CURDATE() - INTERVAL 5 DAY, '10:00:00', '11:30:00', 75, 116.00,
 'COMPLETED', 'FINISHED', 'PAID', NOW() - INTERVAL 6 DAY, NULL, '661209',
 '[{"tagName":"吹风应激","severity":"HIGH","description":"高风速或强噪音会剧烈紧张发抖，必须使用低噪柔风烘干"},{"tagName":"耳道易发炎","severity":"MEDIUM","description":"洗浴过程注意耳道防进水，洗后需彻底轻柔擦干"}]',
 '麻烦柔风慢吹，重点清理一下耳道。', 0, 'NONE', NOW() - INTERVAL 5 DAY, 1),
(1002, 'PC202611300002', 4, 101, 1, 2,
 CURDATE(), '14:00:00', '16:00:00', 120, 188.00,
 'CONFIRMED', 'NONE', 'PAID', NOW() - INTERVAL 1 DAY, NULL, '882016',
 '[{"tagName":"吹风应激","severity":"HIGH","description":"高风速或强噪音会剧烈紧张发抖，必须使用低噪柔风烘干"},{"tagName":"耳道易发炎","severity":"MEDIUM","description":"洗浴过程注意耳道防进水，洗后需彻底轻柔擦干"}]',
 '本次修剪圆圆泰迪头，注意耳朵防进水。', 0, 'NONE', NULL, 0);

-- 10. 预约服务项目快照
INSERT INTO `appointment_item` (`appointment_id`, `service_id`, `service_name`, `item_type`, `unit_price`, `duration_minutes`) VALUES
(1001, 1, '轻柔净护基础洗浴套餐', 'PACKAGE', 88.00, 60),
(1001, 5, '专业耳道深度清洁护理', 'ADDON',   28.00, 15),
(1002, 2, '日系精致全身造型套餐', 'PACKAGE', 188.00, 120);

-- 11. 预约状态流转日志
INSERT INTO `appointment_stage_log` (`appointment_id`, `from_status`, `to_status`, `from_stage`, `to_stage`, `operator_id`, `operator_role`, `note`) VALUES
(1001, NULL, 'PENDING_PAY', NULL, 'NONE', 4, 'OWNER', '创建洗护预约单'),
(1001, 'PENDING_PAY', 'CONFIRMED', 'NONE', 'NONE', 4, 'OWNER', '模拟在线支付成功'),
(1001, 'CONFIRMED', 'IN_SERVICE', 'NONE', 'CHECKED_IN', 2, 'GROOMER', '核销码验证通过，宠物已到店'),
(1001, 'IN_SERVICE', 'IN_SERVICE', 'CHECKED_IN', 'PRE_CHECK', 2, 'GROOMER', '开始洗护前健康初检'),
(1001, 'IN_SERVICE', 'IN_SERVICE', 'PRE_CHECK', 'WASHING', 2, 'GROOMER', '已确认禁忌标签并提交初检单，进入洗浴'),
(1001, 'IN_SERVICE', 'IN_SERVICE', 'WASHING', 'GROOMING', 2, 'GROOMER', '洗浴完成，低噪柔风吹干造型'),
(1001, 'IN_SERVICE', 'IN_SERVICE', 'GROOMING', 'READY_PICKUP', 2, 'GROOMER', '洗护完成，已发送接回通知'),
(1001, 'IN_SERVICE', 'COMPLETED', 'READY_PICKUP', 'FINISHED', 2, 'GROOMER', '宠物主核对满意并安全接回'),
(1002, NULL, 'PENDING_PAY', NULL, 'NONE', 4, 'OWNER', '创建洗护预约单'),
(1002, 'PENDING_PAY', 'CONFIRMED', 'NONE', 'NONE', 4, 'OWNER', '模拟在线支付成功，已签发到店核销码');

-- 12. 洗护前健康初检演示记录（含 1 条异常记录用于管理员待跟进看板演示）
INSERT INTO `grooming_checkup` (
    `id`, `appointment_id`, `pet_id`, `groomer_id`, `alert_confirmed`, `alert_confirmed_at`,
    `skin_status`, `ear_status`, `coat_status`, `mood_status`, `weight_kg`,
    `has_abnormality`, `suitable_for_grooming`, `findings`, `photo_urls`, `care_advice`, `follow_up_status`
) VALUES
(501, 1001, 101, 1, 1, NOW() - INTERVAL 5 DAY,
 'NORMAL', 'DIRTY', 'SLIGHT_MAT', 'NERVOUS', 4.50,
 1, 1, '左耳道分泌物偏多且耳后有轻微毛结，洗护全程采用低噪柔风模式安抚。',
 '[]', '建议未来 1 周保持耳道干爽，隔天使用排梳轻梳耳后防止再次打结。', 'PENDING');

-- 13. 服务评价演示记录
INSERT INTO `appointment_review` (
    `id`, `appointment_id`, `owner_id`, `groomer_id`, `service_rating`, `groomer_rating`,
    `tags`, `content`, `image_urls`, `merchant_reply`, `replied_at`, `visible`
) VALUES
(1, 1001, 4, 1, 5, 5,
 '["初检细致","温柔耐心","吹干蓬松"]',
 '林老师非常细心！进门先仔细核对了糯米的吹风应激禁忌，还把耳道污垢情况同步到健康档案里了，洗完香喷喷又蓬松。',
 '[]', '感谢苏女士认可，糯米非常乖巧！后续记得每周留意耳道清爽哦～', NOW() - INTERVAL 4 DAY, 1);

-- 14. 健康提醒标准周期模板（5 条）
INSERT INTO `health_reminder_rule` (`id`, `species`, `record_type`, `item_name`, `interval_days`, `advance_days`, `description`, `enabled`) VALUES
(1, 'DOG', 'VACCINE',         '犬六联/八联核心疫苗', 365, 7, '成年犬建议每年加强接种 1 次核心联苗，维持抗体水平。', 1),
(2, 'DOG', 'VACCINE',         '狂犬病疫苗',          365, 7, '犬类法定年度免疫项目，保障人宠健康安全。', 1),
(3, 'CAT', 'VACCINE',         '猫三联核心疫苗',      365, 7, '预防猫瘟、猫鼻支、猫杯状病毒，建议每年加强。', 1),
(4, 'ALL', 'DEWORM_INTERNAL', '体内广谱驱虫',        90,  5, '建议每 3 个月定期执行一次体内驱虫，守护肠道健康。', 1),
(5, 'ALL', 'DEWORM_EXTERNAL', '体外驱虫滴剂/项圈',   30,  3, '草地外出高频接触寄生虫，建议每月定期执行体外驱虫。', 1);

-- 15. 全生命周期健康记录（6 个体重成长点 + 疫苗 + 驱虫 + 洗护初检同步记录）
INSERT INTO `health_record` (
    `id`, `pet_id`, `record_type`, `title`, `record_date`, `next_due_date`,
    `institution`, `product_or_drug`, `weight_kg`, `is_abnormal`, `details`,
    `attachment_urls`, `source_checkup_id`, `created_by`, `created_role`
) VALUES
(801, 101, 'WEIGHT',          '日常称重记录',       CURDATE() - INTERVAL 150 DAY, NULL, '居家记录', NULL, 3.80, 0, '精神食欲良好。', '[]', NULL, 4, 'OWNER'),
(802, 101, 'WEIGHT',          '日常称重记录',       CURDATE() - INTERVAL 120 DAY, NULL, '居家记录', NULL, 4.00, 0, '换粮过渡完成，体重稳步增长。', '[]', NULL, 4, 'OWNER'),
(803, 101, 'WEIGHT',          '日常称重记录',       CURDATE() - INTERVAL 90 DAY,  NULL, '居家记录', NULL, 4.15, 0, '体态匀称。', '[]', NULL, 4, 'OWNER'),
(804, 101, 'WEIGHT',          '日常称重记录',       CURDATE() - INTERVAL 60 DAY,  NULL, '居家记录', NULL, 4.30, 0, '运动量充足。', '[]', NULL, 4, 'OWNER'),
(805, 101, 'WEIGHT',          '日常称重记录',       CURDATE() - INTERVAL 30 DAY,  NULL, '居家记录', NULL, 4.40, 0, '维持标准小型犬体重。', '[]', NULL, 4, 'OWNER'),
(806, 101, 'WEIGHT',          '门店洗护称重同步',   CURDATE() - INTERVAL 5 DAY,   NULL, '宠悦家 PetCare Studio', NULL, 4.50, 0, '洗护前健康初检自动同步体重。', '[]', 501, 2, 'GROOMER'),
(807, 101, 'GROOMING_CHECK',  '门店洗护健康初检',   CURDATE() - INTERVAL 5 DAY,   NULL, '宠悦家 PetCare Studio', NULL, 4.50, 1, '皮肤：正常；耳道：污垢偏多；毛发：轻微打结；情绪：紧张。备注：左耳道分泌物偏多且耳后有轻微毛结。护理建议：未来1周保持耳道干爽，隔天轻梳耳后。', '[]', 501, 2, 'GROOMER'),
(808, 101, 'DEWORM_EXTERNAL', '大宠爱体外驱虫',     CURDATE() - INTERVAL 28 DAY,  CURDATE() + INTERVAL 2 DAY, '居家执行', '大宠爱滴剂 (2.6-5kg)', NULL, 0, '滴于颈后皮肤，无不良反应。', '[]', NULL, 4, 'OWNER'),
(809, 102, 'VACCINE',         '猫三联年度加强针',   CURDATE() - INTERVAL 368 DAY, CURDATE() - INTERVAL 3 DAY, '瑞鹏宠物医院', '妙三多猫三联', NULL, 0, '接种后留观 30 分钟正常。', '[]', NULL, 4, 'OWNER'),
(810, 103, 'WEIGHT',          '金毛体检称重',       CURDATE() - INTERVAL 10 DAY,  NULL, '爱诺动物医院', NULL, 29.50, 0, '体况评分 5/9 理想体态。', '[]', NULL, 5, 'OWNER');

-- 16. 健康到期提醒任务（1 条即将到期 DUE_SOON + 1 条已逾期 OVERDUE）
INSERT INTO `health_reminder` (`id`, `pet_id`, `owner_id`, `source_record_id`, `rule_id`, `record_type`, `title`, `due_date`, `advance_days`, `status`) VALUES
(1, 101, 4, 808, 5, 'DEWORM_EXTERNAL', '糯米 - 体外驱虫滴剂/项圈', CURDATE() + INTERVAL 2 DAY, 3, 'DUE_SOON'),
(2, 102, 4, 809, 3, 'VACCINE',         '汤圆 - 猫三联核心疫苗',     CURDATE() - INTERVAL 3 DAY, 7, 'OVERDUE');

-- 17. 站内通知演示数据（健康到期提醒通知由后端启动恢复任务按统一 dedupe_key 幂等生成）
INSERT INTO `sys_notification` (`user_id`, `category`, `title`, `content`, `biz_type`, `biz_id`, `is_read`, `dedupe_key`) VALUES
(4, 'HEALTH_ALERT',    '洗护初检发现健康提醒：糯米', '洗护师林小暖在洗护前初检中发现糯米左耳道污垢偏多、耳后轻微打结，已同步记录至健康档案，请查看护理建议。', 'CHECKUP', 501, 0, 'SEED:CHECKUP:501:OWNER'),
(1, 'HEALTH_ALERT',    '待跟进初检异常：糯米',       '订单 PC202611250001 初检标记异常（耳道污垢偏多），请在健康异常台账中安排回访跟进。', 'CHECKUP', 501, 0, 'SEED:CHECKUP:501:ADMIN');

-- 18. 首页轮播图与门店公告
INSERT INTO `sys_banner_notice` (`content_type`, `title`, `image_url`, `content`, `link_url`, `is_pinned`, `sort_order`, `status`) VALUES
('BANNER', '冬季温和低敏洗护季 · 全线升级初检联动档案', NULL, '每次洗护前标配 4 维健康初检，自动沉淀爱宠全生命周期成长与健康轨迹。', '/booking', 1, 1, 1),
('BANNER', '猫咪独立静音洗护房 · 拒绝高分贝应激',       NULL, '全程费洛蒙环境安抚与静音控温烘干，让胆小猫咪安心变干净。',         '/services', 0, 2, 1),
('NOTICE', '营业时间与退改规则温馨提示',                 NULL, '本店每日营业时间 09:00–20:00。距预约开始前 2 小时以上支持在线免费自助改期或取消退款；请到店前确认爱宠健康禁忌标签已更新。', NULL, 1, 1, 1),
('NOTICE', '换季皮肤护理建议：关注耳道与腹部防潮',       NULL, '秋冬室内外温差大，长毛犬猫洗浴后建议配合低噪彻底吹干并定期记录体重及驱虫周期。', NULL, 0, 2, 1);

-- 19. 初始系统操作审计日志
INSERT INTO `sys_operation_log` (`operator_id`, `operator_name`, `operator_role`, `module`, `action`, `request_method`, `request_path`, `request_summary`, `client_ip`, `success`, `duration_ms`) VALUES
(1, 'admin', 'ADMIN', 'SYSTEM', '初始化演示基础数据', 'POST', '/api/v1/system/init', '{"seedVersion":"v1.0.0"}', '127.0.0.1', 1, 15);
