# Phase 3 开发文档与质量门禁：后端核心业务闭环（并发预约、洗护初检联动、健康提醒与看板）

> **阶段编号**：Phase 3  
> **前置门禁**：必须通过 [Gate-2](./PHASE-02-backend-core-auth-master.md)  
> **上游依据**：[PRD.md §3/§4.2.3-4.2.5/§4.3/§4.4.1/§4.4.4-4.4.6](../PRD.md) · [SPEC.md §4.4-4.5/§5.1-5.3/§8.1](../SPEC.md)  
> **本阶段门禁代号**：`Gate-3`

---

## 1. 阶段目标与范围边界

### 1.1 阶段目标
完整实现系统最具技术含金量与业务特色的后端闭环：防超卖并发预约引擎、6 阶段洗护作业流转、洗护前健康初检与健康档案事务同步、全生命周期健康档案与幂等定时提醒调度，以及服务评价、站内通知、经营健康看板与运营管理后端接口。阶段结束后，整个后端 API 进入 **功能冻结（Feature Freeze）** 状态。

### 1.2 范围边界
- **包含**：全部剩余业务 Controller、Service、MyBatis XML（带锁查询与多表看板统计）、两大定时任务（`AppointmentTimeoutScheduler`、`HealthReminderScheduler`）及全套单元测试与并发集成测试。
- **不包含**：前端业务页面开发（归属 Phase 4 & Phase 5）。

---

## 2. 详细开发任务拆解（WBS）

### T3.1 实时算价、30 分钟网格时段算法与并发预约引擎
- **交付模块**：
  - `controller/AppointmentController.java`、`controller/AdminAppointmentController.java`
  - `service/AppointmentService.java` & `service/impl/AppointmentServiceImpl.java`
  - `resources/mapper/GroomerScheduleMapper.xml`（`selectByGroomerAndDateForUpdate`、`selectByIdsOrderedForUpdate`）
  - `resources/mapper/AppointmentMapper.xml`（重叠区间统计、订单多条件联表分页、超时批量取消）
  - `scheduler/AppointmentTimeoutScheduler.java`
- **关键实现要求**：
  1. **动态算价（`POST /api/v1/appointments/quote`）**：校验主套餐为 `PACKAGE` 且上架、全部加项为 `ADDON` 且上架、均匹配宠物 `(species, size_level, coat_type)` 阶梯定价（缺失报 `40001`）；返回分项明细、`totalAmount`、`totalDurationMinutes`、`requiredSlots = ceil(total/30)`。
  2. **时段网格（`GET /api/v1/appointments/available-slots`）**：严格按 [SPEC.md §5.1.1](../SPEC.md) 计算今日（距当前 ≥ 30min）至未来 14 天内的连续可用槽位（排除午休、已占用有效订单、超过 `max_orders` 的排班，并给出中文不可用原因）。
  3. **高并发下单（`POST /api/v1/appointments`）**：
     - `@Transactional(rollbackFor = Exception.class)` 内先锁 `groomer_schedule` 唯一索引行（`FOR UPDATE`），二次校验状态/午休/接单上限/时间重叠（冲突抛 `40901`）；
     - 再锁 `pet` 行（`FOR UPDATE`）校验同宠同时间段无重叠有效订单（冲突抛 `40902`）；
     - 快照当前 `pet_alert_tag` 至 `appointment.alert_tags_snapshot`，批量写入 `appointment_item`，设置 `expire_at = NOW() + 15min`，记录首条 `appointment_stage_log`。
  4. **模拟支付、自助退改与管理员调度**：
     - `POST /{id}/mock-pay`：仅 `PENDING_PAY` 且未过 `expire_at` 可支付，置为 `CONFIRMED` + `pay_status=PAID` 并生成 6 位数字 `verify_code`；
     - `PUT /{id}/reschedule`：校验 `CONFIRMED`、距原开始时间 ≥ 2h、`reschedule_count < 2`（否则抛 `40904`）；涉及原排班与新排班两行时**按 `scheduleId ASC` 加行锁防止死锁**，校验新时段冲突后更新订单并递增 `reschedule_count`；
     - `POST /{id}/cancel` 与 `POST /{id}/cancel-request`：满足自助规则立即取消并模拟退款（`REFUNDED`），临期 `< 2h` 写入 `cancel_request_status=PENDING`；
     - 管理员 `PUT /admin/appointments/{id}/reassign`（按 `scheduleId ASC` 双锁改派 + 推送三方通知）与 `POST /admin/appointments/{id}/cancel-audit`（审批退单/初检中止并退款，标注 `@AuditLog`）。
  5. **超时释放调度（`AppointmentTimeoutScheduler`）**：每 60 秒扫描 `status='PENDING_PAY' AND expire_at <= NOW()`，批量置 `CANCELLED` 并写日志；同时提供超时 30 分钟未到店提醒/扫描逻辑。

### T3.2 洗护师作业流转与健康初检事务联动（核心特色）
- **交付模块**：
  - `controller/GroomerWorkbenchController.java`、`controller/AdminCheckupController.java`
  - `service/GroomingCheckupService.java` & `service/impl/GroomingCheckupServiceImpl.java`
- **关键实现要求**：
  1. `GET /api/v1/groomer/dashboard`、`GET /api/v1/groomer/appointments`：返回当日指标与按时间升序排列的待服务队列（直接附带宠物完整禁忌标签数组）。
  2. `POST /api/v1/groomer/appointments/{id}/check-in`：校验订单指派给当前洗护师、状态为 `CONFIRMED`、核销码一致（错误报 `40905`），流转至 `IN_SERVICE / CHECKED_IN`。
  3. `POST /api/v1/groomer/appointments/{id}/start-checkup`：`CHECKED_IN -> PRE_CHECK`。
  4. `POST /api/v1/groomer/appointments/{id}/checkup`（原子事务，严格对齐 [SPEC.md §5.2](../SPEC.md)）：
     - 强制校验 `alertConfirmed == true`（否则报 `50001`）；
     - 任一检查项偏离正常即 `hasAbnormality = true` 且 `followUpStatus = PENDING`；
     - 同一事务内写入 `grooming_checkup` + 同步写入 `health_record(GROOMING_CHECK, source_checkup_id)` + 可选写入 `health_record(WEIGHT)` 并刷新 `pet.weight_kg`；
     - `suitableForGrooming == true` 自动推进至 `WASHING`，否则挂起 `cancel_request_status = PENDING`（禁止推进洗护，报 `50002`）；
     - 有异常或不适宜洗护时自动向宠物主与全部在职管理员发送 `HEALTH_ALERT` 通知。
  5. `POST /api/v1/groomer/appointments/{id}/stage`：严格校验单向阶段迁移（`WASHING -> GROOMING -> READY_PICKUP -> FINISHED`）；进入 `READY_PICKUP` 时同步保存 `care_advice`（同步追加至对应健康记录摘要）并推送「待接回」通知；进入 `FINISHED` 时主状态变更为 `COMPLETED`，刷新 `groomer_profile.completed_orders + 1`。
  6. `POST /api/v1/groomer/appointments/{id}/no-show`：校验已超过预约开始时间 30 分钟且为 `CONFIRMED`，标记 `NO_SHOW`。
  7. 管理员 `GET /api/v1/admin/checkups/abnormal` 与 `PUT /api/v1/admin/checkups/{id}/follow-up`（登记回访备注并置 `FOLLOWED`）。

### T3.3 全生命周期健康档案、智能提醒调度与站内通知
- **交付模块**：
  - `controller/HealthRecordController.java`、`controller/ReminderController.java`、`controller/AdminReminderRuleController.java`、`controller/NotificationController.java`
  - `scheduler/HealthReminderScheduler.java`
- **关键实现要求**：
  1. `GET /api/v1/pets/{petId}/health-timeline`、`GET /api/v1/pets/{petId}/weight-trend`、`POST/PUT/DELETE /api/v1/pets/{petId}/health-records`：
     - 禁止宠物主修改或删除 `source_checkup_id != null` 的洗护初检记录（报 `50003`）；
     - 录入 `WEIGHT` 时如日期 ≥ 最新记录，同步更新 `pet.weight_kg`；
     - 录入 `VACCINE`/`DEWORM_INTERNAL`/`DEWORM_EXTERNAL`/`CHECKUP` 时，自动关闭该宠物同类型未完成旧提醒为 `DONE`，并根据 `nextDueDate`（或 `ruleId` 自动推算）生成新一轮 `health_reminder`，立即评估其处于 `UPCOMING`/`DUE_SOON`/`OVERDUE`（若已临期/逾期当即推送幂等通知）。
  2. `HealthReminderScheduler`：每日 `08:00` 定时 + `ApplicationReadyEvent` 启动补偿扫描；使用 `REMINDER:{id}:DUE_SOON:{dueDate}` 与 `REMINDER:{id}:OVERDUE:{yyyy-Www}`（逾期当日用 `yyyy-MM-dd`）配合 `sys_notification.uk_dedupe_key` 实现 `INSERT IGNORE` 幂等落库。
  3. 站内通知：`GET /api/v1/notifications`（附带 `unreadCount`）、`PUT /{id}/read`、`PUT /read-all`；提醒模板管理 `GET/POST/PUT/DELETE /api/v1/admin/reminder-rules` 及公开活跃模板 `GET /api/v1/reminder-rules/active`。

### T3.4 服务评价、经营健康看板与运营管理收尾
- **交付模块**：
  - `controller/ReviewController.java`、`controller/AdminDashboardController.java`、`controller/AdminContentController.java`、`controller/AdminUserController.java`、`controller/AdminLogController.java`
  - `resources/mapper/DashboardMapper.xml`
- **关键实现要求**：
  1. 评价闭环：`POST /api/v1/appointments/{id}/review`（校验 `COMPLETED` 且 `reviewed=0`，否则报 `50004`；提交后重算 `groomer_profile.avg_rating`）；管理员 `GET /admin/reviews`、`PUT /{id}/reply`、`PUT /{id}/visibility`。
  2. 管理员看板（`GET /api/v1/admin/dashboard/overview`）：通过 MyBatis XML 单次聚合返回 5 项 KPI（今日预约数、今日完成数、今日实收营收、待跟进健康异常数、近 7 日疫苗/驱虫逾期宠物数）、近 14 日预约量与营收双轴序列（无数据日期自动补 0）、热门服务 Top 6、洗护师负荷率排行（已约时长 / 排班净工时）、订单状态分布、最近 10 条待跟进健康异常列表。
  3. 运营与审计：轮播图与公告 CRUD（`/admin/banners-notices`）、用户列表/启停/重置密码（`/admin/users`）、操作审计日志分页检索（`/admin/operation-logs`）。

---

## 3. 阶段门禁标准（Gate-3）

### 3.1 核心自动化与并发压测门禁

| 编号 | 级别 | 门禁项 | 校验命令 / 测试断言 | 通过标准 |
| :---: | :---: | :--- | :--- | :--- |
| `G3-A1` | `P0` | 全套后端单测与集成测试 | `cd backend && mvn -B clean test` | 100% 通过，0 失败，0 跳过 |
| `G3-A2` | `P0` | **20 线程并发抢约集成测试** | `AppointmentConcurrencyIT`（基于真实 MySQL 容器）：使用 `ExecutorService` + `CountDownLatch` 让 20 线程同时提交同一洗护师同一时间槽预约 | 严格 **1 笔成功**、**19 笔返回 `40901`**；库内该时段有效订单数 `== 1` |
| `G3-A3` | `P0` | 同宠防重约与改期双锁测试 | 同一宠物同时抢占两位不同洗护师的重叠时段；两笔订单并发互换排班改期 | 同宠并发仅 1 成功另 1 报 `40902`；互换改期无 MySQL 死锁异常 |
| `G3-A4` | `P0` | 初检强制禁忌与原子事务回滚测试 | ① `alertConfirmed=false` 提交初检；② 正常提交带泛红+体重的初检；③ 模拟写通知前抛异常验证事务回滚 | ① 报 `50001`；② `grooming_checkup`、`health_record`(2条)、`pet.weight_kg`、`sys_notification` 全部准确落库；③ 异常时零残留脏数据 |
| `G3-A5` | `P0` | 定时任务幂等与超时释放测试 | ① 构造 `expire_at < NOW()` 的 `PENDING_PAY` 单并触发 `AppointmentTimeoutScheduler`；② 连续 2 次触发 `HealthReminderScheduler` 扫描同一临期/逾期提醒 | ① 订单转为 `CANCELLED` 且时段恢复可约；② `sys_notification` 精确仅生成 1 条，无重复 |

### 3.2 状态机与接口契约门禁

| 编号 | 级别 | 门禁项 | 验收标准 |
| :---: | :---: | :--- | :--- |
| `G3-B1` | `P0` | 状态机全合法与非法路径覆盖 | 尝试跳过 `PRE_CHECK` 直接进 `WASHING`、在 `suitableForGrooming=false` 下推进洗护、对 `COMPLETED` 单再次取消、对距开场 `< 2h` 单自助取消、第 3 次改期，全部被精准拦截返回对应错误码（`40903`/`40904`/`50002`） |
| `G3-B2` | `P0` | 洗护初检健康记录防误删 | 宠物主调用 `PUT/DELETE /api/v1/pets/{petId}/health-records/{id}` 删除门店初检记录，返回 HTTP `403` / 错误码 `50003` |
| `G3-B3` | `P0` | 看板日期补零与统计口径准确 | 无订单日期在 14 日趋势数组中正确补 `0`（长度恒为 14）；已取消/已退款订单不计入实收营收 |
| `G3-B4` | `P0` | API 契约与 Spec 100% 一致 | 逐项核对 [SPEC.md §4.4](../SPEC.md) 全部 A~F 组接口路径、方法、请求响应体均已在 OpenAPI `/v3/api-docs` 中完整暴露 |
| `G3-B5` | `P1` | 核心 Service 测试覆盖率 | 预约、初检、健康提醒三大核心 Service 行覆盖率 ≥ 80%（通过 JaCoCo 报告抽检） |

### 3.3 Gate-3 放行条件
- 所有 `P0` 检查项（`G3-A1`~`G3-A5`、`G3-B1`~`G3-B4`）100% 通过，且在 Docker 环境下 `petcare-backend` 镜像构建启动健康，方可宣布后端功能冻结并全面推进 **Phase 4** 联调。

---

## 4. 风险点与排障提示
1. **并发测试切勿使用 H2 内存库**：H2 对 `SELECT ... FOR UPDATE` 的 InnoDB 记录锁行为与 MySQL 8 存在差异，`G3-A2` 并发集成测试必须连接真实 MySQL 8（如 `petcare-mysql` 容器或 Testcontainers MySQL）。
2. **`INSERT IGNORE` 与自增/异常**：在 MyBatis XML 中写入带 `dedupe_key` 的站内通知时，使用 `INSERT IGNORE INTO sys_notification ...` 比捕获 `DuplicateKeyException` 更安全（避免在 Spring 外层 `@Transactional` 中把当前事务标记为 `rollback-only`）。
3. **日期时间时区偏差**：`AppointmentTimeoutScheduler` 对比超时时间时，确保 JVM `LocalDateTime.now()` 与 MySQL `NOW()` 同处 `Asia/Shanghai`，避免出现 8 小时偏移导致刚下单就被误取消。
