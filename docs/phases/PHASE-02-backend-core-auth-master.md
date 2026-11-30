# Phase 2 开发文档与质量门禁：后端核心底座、JWT/RBAC 鉴权、文件上传与主数据域

> **阶段编号**：Phase 2  
> **前置门禁**：必须通过 [Gate-1](./PHASE-01-infra-db-docker.md)  
> **上游依据**：[PRD.md §2/§4.1/§4.2.1-4.2.2/§4.4.2-4.4.3](../PRD.md) · [SPEC.md §3.3/§4.1-4.4/§5.4-5.5](../SPEC.md)  
> **本阶段门禁代号**：`Gate-2`

---

## 1. 阶段目标与范围边界

### 1.1 阶段目标
完成后端公共框架底座（统一响应/错误码/异常处理/审计 AOP/OpenAPI 文档）、无状态 JWT + RBAC 安全体系、三重校验文件上传服务，以及所有「非预约交易类」基础主数据接口（公开首页/服务目录/评价广场、宠物与禁忌标签、洗护服务与阶梯定价矩阵、洗护师与排班库存管理）。

### 1.2 范围边界
- **包含**：全部 19 张表对应的 Entity 与基础 Mapper（为 Phase 3 铺平数据层）、认证与用户接口、文件上传接口、公开查询接口、宠物与警示标签 CRUD、管理员服务分类/项目/阶梯定价 CRUD、洗护师与排班 CRUD（含批量排班与有效预约保护逻辑）。
- **不包含**：预约并发引擎、订单流转、健康初检、健康记录与定时提醒、数据看板聚合（归属 Phase 3）。

---

## 2. 详细开发任务拆解（WBS）

### T2.1 公共底座、枚举、Entity/Mapper 与全局异常处理
- **交付模块**：
  - `common/api/`：`Result<T>`、`PageResult<T>`、`ErrorCode`（完整定义 [SPEC.md §4.2](../SPEC.md) 全部 27 个状态/错误码，含 `0` 成功码与 26 个业务/系统错误码）
  - `common/enums/`：`UserRole`、`PetSpecies`、`PetSizeLevel`、`CoatType`、`AlertSeverity`、`ServiceItemType`、`ScheduleStatus`、`AppointmentStatus`、`ServiceStage`、`PayStatus`、`CancelRequestStatus`、`CheckupSkinStatus`、`CheckupEarStatus`、`CheckupCoatStatus`、`CheckupMoodStatus`、`FollowUpStatus`、`HealthRecordType`、`ReminderStatus`、`NotificationCategory`
  - `common/exception/`：`BusinessException`、`GlobalExceptionHandler`（捕获业务异常、参数校验异常、Spring Security 401/403、上传超限 `60002` 与未知异常 `99999`，绝不输出堆栈）
  - `aspect/`：`@AuditLog` 注解 + `OperationLogAspect`（自动记录操作人、角色、模块、动作、脱敏请求摘要、IP、耗时至 `sys_operation_log`）
  - `config/OpenApiConfig.java`：配置 Knife4j OpenAPI 3 元信息与 Bearer JWT 全局鉴权头
  - `entity/` & `mapper/`：全部 19 张表对应的实体类（含 `@TableLogic`、`@Version`、`JacksonTypeHandler` 处理 JSON 列）与 `BaseMapper<T>`。

### T2.2 无状态 JWT 认证、账号锁定与 RBAC 安全体系
- **交付模块**：
  - `common/util/JwtUtils.java`、`common/util/SecurityUtils.java`（获取当前 `LoginUser`、提供 `assertOwnerOrAdmin` / `assertGroomerOrAdmin` 防水平越权工具）
  - `security/`：`LoginUser`、`JwtAuthenticationFilter`、`RestAuthenticationEntryPoint`（返回 `20001` JSON）、`RestAccessDeniedHandler`（返回 `20003` JSON）
  - `config/SecurityConfig.java`（`@EnableMethodSecurity`，放行 `/api/v1/health`、`/api/v1/public/**`、`/api/v1/auth/**`、OpenAPI 静态路径，其余全拦截）
  - `controller/AuthController.java` & `controller/UserController.java`：
    - `POST /api/v1/auth/register`（宠物主自助注册，校验用户名/手机号唯一、密码强度 8~20 位含字母数字）
    - `POST /api/v1/auth/login`（支持用户名或手机号登录；禁用账号返回 `20006`；密码连续错误 5 次设置 `lock_until = NOW() + 10min` 返回 `20005`；成功重置失败次数并签发 `accessToken` + `refreshToken`）
    - `POST /api/v1/auth/refresh`（验证 `tokenType == REFRESH` 且库中用户仍启用，轮换新令牌对）
    - `GET /api/v1/users/me`、`PUT /api/v1/users/me`、`PUT /api/v1/users/me/password`

### T2.3 三重校验文件上传模块
- **交付模块**：
  - `common/util/FileMagicUtils.java`、`controller/FileController.java`、`service/FileStorageService.java`
- **关键实现要求**：
  - `POST /api/v1/files/upload` 校验 `bizType` 白名单（`avatar`/`pet`/`service`/`checkup`/`health`/`review`/`banner`）；
  - 单文件 ≤ 5MB（超限报 `60002`）；
  - 扩展名 + MIME + 文件头魔数三重校验（JPEG `FF D8 FF`、PNG `89 50 4E 47`、WEBP `RIFF....WEBP`），非法报 `60001`；
  - 强制 UUID 重命名，按 `${UPLOAD_BASE_DIR}/{bizType}/{yyyy}/{MM}/{uuid}.{ext}` 落盘并返回 `/uploads/...` 相对路径。

### T2.4 公开浏览与主数据域（宠物/服务定价/洗护师/排班）
- **公开模块（`PublicController`）**：
  - `GET /api/v1/public/home`（轮播图、置顶与最新公告、首页推荐套餐、明星洗护师）
  - `GET /api/v1/public/services`、`GET /api/v1/public/services/{id}`（含阶梯价表与最新公开评价）
  - `GET /api/v1/public/groomers`、`GET /api/v1/public/reviews`
- **宠物与禁忌标签模块（`PetController` & `AdminPetController`）**：
  - `GET/POST /api/v1/pets`、`GET/PUT/DELETE /api/v1/pets/{petId}`、`POST /api/v1/pets/{petId}/alert-tags`、`DELETE /api/v1/pets/{petId}/alert-tags/{tagId}`、`GET /api/v1/admin/pets`
  - 业务规则落位：单用户宠物上限 20 只（超限报 `30001`）；新增宠物时自动向 `health_record` 写入一条初始 `WEIGHT` 记录；删除宠物前校验无 `PENDING_PAY`/`CONFIRMED`/`IN_SERVICE` 活跃预约（否则报 `30002`）；洗护师仅能查看指派给本人订单对应的宠物详情。
- **服务分类、项目与阶梯定价（`AdminServiceController`）**：
  - `GET/POST/PUT/DELETE /api/v1/admin/service-categories`
  - `GET/POST/PUT/DELETE /api/v1/admin/services`
  - `GET/PUT /api/v1/admin/services/{id}/pricings`（事务内批量 Upsert `species × size_level × coat_type` 定价矩阵，标注 `@AuditLog`）
- **洗护师与排班管理（`AdminGroomerController`、`AdminScheduleController`、`GroomerScheduleController`）**：
  - `GET/POST/PUT /api/v1/admin/groomers`（新增洗护师时同一事务创建 `sys_user(role=GROOMER)` + `groomer_profile`）
  - `GET/POST/PUT /api/v1/admin/schedules`、`POST /api/v1/admin/schedules/batch`（批量生成排班，已存在记录按策略跳过或安全更新）
  - `GET /api/v1/groomer/schedules`（洗护师查询本人排班）
  - **排班保护规则**：当某排班下存在未取消有效订单（`PENDING_PAY`/`CONFIRMED`/`IN_SERVICE`）时，禁止修改为 `REST`/`LEAVE` 或缩减工作时间导致现有订单越界（报 `40906`）。

---

## 3. 阶段门禁标准（Gate-2）

### 3.1 自动化测试门禁

| 编号 | 级别 | 门禁项 | 校验命令 / 用例要求 | 通过标准 |
| :---: | :---: | :--- | :--- | :--- |
| `G2-A1` | `P0` | 全量单元与 MockMvc 集成测试 | `cd backend && mvn -B clean test` | 全部用例 100% 通过，0 跳过，0 报错 |
| `G2-A2` | `P0` | OpenAPI 3 契约生成校验 | 启动后端请求 `GET /v3/api-docs` 与 `/doc.html` | HTTP `200`，JSON 合法解析且包含本阶段全部接口 |
| `G2-A3` | `P0` | 认证与账号锁定专项测试 | JUnit/MockMvc 测试：注册重名(`20007`)、错密码 5 次锁定(`20005`)、禁用账号登录(`20006`)、Refresh Token 刷新成功与用 Access Token 调刷新失败(`20002`) | 全部断言精确匹配错误码与 HTTP 状态码 |
| `G2-A4` | `P0` | RBAC 与防水平越权专项测试 | MockMvc 测试：`OWNER A` 访问/修改/删除 `OWNER B` 的宠物与标签；`OWNER` 访问 `/api/v1/admin/**`；`GROOMER` 查看未指派给本人的宠物 | 全部返回 HTTP `403` 且 `code == 20003` |
| `G2-A5` | `P0` | 文件上传魔数安全测试 | 测试上传合法 PNG/JPG（返回可用 `/uploads/...`）、上传将 `.txt`/`.sh` 改名为 `.jpg` 的伪造文件（报 `60001`）、上传 >5MB 文件（报 `60002`） | 三类场景 100% 精准拦截与放行 |

### 3.2 业务规则与审计门禁

| 编号 | 级别 | 门禁项 | 验收标准 |
| :---: | :---: | :--- | :--- |
| `G2-B1` | `P0` | 宠物删前保护与数量上限 | 第 21 只宠物创建返回 `30001`；关联未完成预约的宠物删除返回 `30002`；新增宠物同时生成首条体重记录 |
| `G2-B2` | `P0` | 阶梯定价矩阵唯一性与原子更新 | `PUT /api/v1/admin/services/{id}/pricings` 重复保存不产生脏数据，`uk_service_spec` 无冲突；下架服务不出现在 `/api/v1/public/services` |
| `G2-B3` | `P0` | 排班批量生成与修改保护 | 批量生成未来 7 天排班成功且幂等；存在有效预约的排班设为 `REST` 时拒绝并返回 `40906` |
| `G2-B4` | `P1` | 操作审计日志落盘 | 执行服务改价、排班修改、新增洗护师后，`sys_operation_log` 均产生对应记录且不包含明文密码字段 |
| `G2-B5` | `P0` | 无原始异常堆栈泄漏 | 故意发送非法 JSON、缺失必填字段、无效枚举值，返回统一 `Result` JSON（`10001`）且响应体不含 `java.`/`org.springframework` 堆栈 |

### 3.3 Gate-2 放行条件
- 所有 `P0` 检查项（`G2-A1`~`G2-A5`、`G2-B1`~`G2-B3`、`G2-B5`）全部通过，且后端容器重建启动无报错，方可进入 **Phase 3**（同时前端团队可基于冻结的公开与主数据接口并行准备 Phase 4 基础布局）。

---

## 4. 风险点与排障提示
1. **MyBatis-Plus JSON 列映射**：在实体类使用 `@TableField(typeHandler = JacksonTypeHandler.class)` 时，必须在类上标注 `@TableName(value = "...", autoResultMap = true)`，否则查询返回 `null`。
2. **Spring Security 6 角色前缀**：`@PreAuthorize("hasRole('ADMIN')")` 要求 `GrantedAuthority` 存储为 `"ROLE_ADMIN"`，编写 `JwtAuthenticationFilter` 时注意拼接 `ROLE_` 前缀。
3. **JWT 密钥强度**：`jjwt 0.12.6` 强制 `HS256` 密钥字节长度 ≥ 256 bit（32 字节），需在启动配置中确保 `.env` 与 `application.yml` 密钥不少于 32 字符。
