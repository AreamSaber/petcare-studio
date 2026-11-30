# 宠悦家（PetCare Studio）— 基于 SSM 的宠物洗护预约与健康档案管理系统技术规格说明书（Spec）

> **文档版本**：v1.0.0  
> **文档状态**：定稿待评审  
> **配套产品文档**：[PRD.md](./PRD.md)  
> **目标**：为后端研发、前端研发、数据库建库、Docker 容器化部署与集成验收提供可直接照表编码的工程级技术契约。

---

## 0. 假设与工程约定

1. **命名规范**：
   - 数据库表名与列名：全小写下划线（`snake_case`），布尔字段采用 `TINYINT(1)`（`0`=否，`1`=是）；
   - Java 代码与 JSON DTO：驼峰命名（`camelCase`），通过 MyBatis-Plus `map-underscore-to-camel-case: true` 自动映射；
   - REST URL：全小写中横线复数资源风格（`kebab-case`），统一前缀 `/api/v1`。
2. **时区与时间格式**：容器、JVM、MySQL、Jackson 统一使用 `Asia/Shanghai`（UTC+8）；接口日期格式 `yyyy-MM-dd`，时间格式 `HH:mm`，日期时间格式 `yyyy-MM-dd HH:mm:ss`。
3. **金额与精度**：数据库统一使用 `DECIMAL(10, 2)`，Java 使用 `BigDecimal`，禁止使用 `float`/`double` 进行价格运算。
4. **并发与中间件决策**：一期不引入 Redis，避免增加单机 Docker 内存负担；预约并发防超卖通过 MySQL 8.0 InnoDB `READ COMMITTED` / `REPEATABLE READ` 事务下的排班行悲观锁（`SELECT ... FOR UPDATE`）保证强一致；定时任务使用 Spring `@Scheduled`。
5. **与 PRD 的严格对齐**：本文档全部枚举值、状态迁移条件、错误码、业务规则与 [PRD.md](./PRD.md) 保持 100% 一致。

---

## 1. 系统总体架构与工程目录规范

### 1.1 系统总体架构图（SSM + Spring Boot + Docker）

```mermaid
flowchart TB
    subgraph Client["客户端（PC / 平板 / 移动浏览器）"]
        SPA["Vue 3 + TypeScript + Naive UI + Tailwind CSS + ECharts"]
    end

    subgraph DockerHost["Docker Compose 容器网络 (petcare-net)"]
        subgraph FE["petcare-frontend (Nginx 1.27-alpine)"]
            NGX["Nginx 反向代理与静态托管 :80"]
        end

        subgraph BE["petcare-backend (Spring Boot 3.3.5 / JDK 17)"]
            SEC["Spring Security + JWT Filter + RBAC"]
            MVC["Spring MVC 层: Controller / Validator / GlobalExceptionHandler"]
            SVC["Spring Service 层: 业务编排 / @Transactional / @Scheduled / Audit AOP"]
            DAO["MyBatis-Plus + MyBatis XML Mapper 层"]
        end

        subgraph DB["petcare-mysql (MySQL 8.0.39)"]
            MYSQL[("InnoDB 数据库 petcare_db")]
        end

        VOL_DB[("Volume: mysql_data")]
        VOL_UP[("Volume: upload_data")]
    end

    SPA -- "HTTP / HTTPS" --> NGX
    NGX -- "SPA 静态资源" --> SPA
    NGX -- "/uploads/** 只读静态映射" --> VOL_UP
    NGX -- "/api/v1/** 反向代理 :8080" --> SEC
    SEC --> MVC
    MVC --> SVC
    SVC --> DAO
    SVC -- "图片写入/校验" --> VOL_UP
    DAO -- "JDBC / HikariCP" --> MYSQL
    MYSQL --- VOL_DB
```

### 1.2 经典 SSM 框架在 Spring Boot 中的架构映射

本系统完整遵循 **SSM（Spring + Spring MVC + MyBatis）** 的经典三层分层设计，并通过 Spring Boot 3.x 实现自动化装配：

| SSM 核心组成 | Spring Boot 承载组件 | 职责边界与包定位 |
| :--- | :--- | :--- |
| **Spring**（IoC / AOP / 声明式事务 / 调度） | `spring-boot-starter`、`spring-boot-starter-aop`、`spring-tx` | Bean 生命周期管理、`@Transactional` 事务控制、操作审计日志 AOP 切面、`@Scheduled` 超时释放与健康提醒扫描（`service/`、`aspect/`、`scheduler/`） |
| **Spring MVC**（Web 请求分发与响应） | `spring-boot-starter-web`、`spring-boot-starter-validation` | REST 控制器、请求 DTO 参数校验、`@RestControllerAdvice` 全局异常处理、统一 `Result<T>` 序列化（`controller/`、`dto/`、`vo/`、`common/`） |
| **MyBatis**（持久层映射） | `mybatis-plus-spring-boot3-starter` | 单表 CRUD 继承 `BaseMapper<T>`，复杂多表聚合/看板统计/时段锁查询采用标准 `resources/mapper/*.xml` 手写 SQL（`mapper/`、`entity/`、`resources/mapper/`） |

### 1.3 Monorepo 工程目录结构

```text
pet/
├── docker-compose.yml                 # 一键编排 MySQL + Backend + Frontend(Nginx)
├── .env.example                       # 环境变量模板
├── README.md                          # 项目说明与启动指南
├── docs/
│   ├── PRD.md                         # 产品需求文档
│   └── SPEC.md                        # 技术规格说明书（本文档）
├── docker/
│   ├── mysql/
│   │   ├── conf/my.cnf                # MySQL utf8mb4 与时区配置
│   │   └── init/
│   │       ├── 01_schema.sql          # 19 张核心表建表 DDL
│   │       └── 02_seed.sql            # 默认账号、服务、排班、宠物与健康演示数据
│   └── nginx/
│       └── default.conf               # SPA 托管、/api 代理、/uploads 静态映射
├── backend/
│   ├── Dockerfile                     # Maven 构建 + JRE 17 多阶段镜像
│   ├── pom.xml
│   └── src/
│       ├── main/
│       │   ├── java/com/petcare/
│       │   │   ├── PetCareApplication.java
│       │   │   ├── config/            # SecurityConfig, MybatisPlusConfig, OpenApiConfig, WebMvcConfig
│       │   │   ├── common/
│       │   │   │   ├── api/           # Result, PageResult, ErrorCode
│       │   │   │   ├── enums/         # UserRole, AppointmentStatus, ServiceStage, HealthRecordType...
│       │   │   │   ├── exception/     # BusinessException, GlobalExceptionHandler
│       │   │   │   └── util/          # JwtUtils, SecurityUtils, FileMagicUtils, OrderNoGenerator
│       │   │   ├── security/          # JwtAuthenticationFilter, LoginUser, CustomAccessDeniedHandler
│       │   │   ├── aspect/            # OperationLogAspect, @AuditLog
│       │   │   ├── scheduler/         # AppointmentTimeoutScheduler, HealthReminderScheduler
│       │   │   ├── entity/            # 19 张表对应实体类
│       │   │   ├── mapper/            # MyBatis-Plus Mapper 接口
│       │   │   ├── dto/               # 按模块划分的请求入参对象
│       │   │   ├── vo/                # 按模块划分的响应视图对象
│       │   │   ├── service/           # Service 接口与 impl 实现类
│       │   │   └── controller/        # 按端/模块划分的 REST Controller
│       │   └── resources/
│       │       ├── application.yml
│       │       ├── application-docker.yml
│       │       └── mapper/            # 复杂 SQL 的 MyBatis XML 文件
│       └── test/java/com/petcare/     # 单元测试、并发锁集成测试
└── frontend/
    ├── Dockerfile                     # Node 20 构建 + Nginx 1.27 多阶段镜像
    ├── package.json
    ├── pnpm-lock.yaml
    ├── tsconfig.json
    ├── vite.config.ts
    ├── tailwind.config.js
    ├── index.html
    └── src/
        ├── main.ts
        ├── App.vue
        ├── theme/                     # Naive UI themeOverrides 与 CSS 变量
        ├── types/                     # 全局 API 响应、枚举与业务模型 TS 类型
        ├── api/                       # Axios 实例与按模块封装的接口请求
        ├── stores/                    # Pinia Stores (auth, notification, booking, app)
        ├── router/                    # 路由表与 RBAC 导航守卫
        ├── layouts/                   # OwnerLayout, WorkspaceLayout (Groomer/Admin)
        ├── components/                # 通用及业务复用组件
        └── views/
            ├── auth/                  # 登录、注册、403/404
            ├── owner/                 # 首页、服务、预约、我的宠物、订单、健康档案
            ├── groomer/               # 工作台、排班、历史订单
            └── admin/                 # 看板、服务定价、洗护师排班、订单调度、健康跟进、运营与日志
```

---

## 2. 精确技术栈与依赖版本矩阵

| 分层 | 组件 / 技术 | 精确版本 | 选型说明 |
| :--- | :--- | :--- | :--- |
| **后端运行时** | Eclipse Temurin JDK | `17.0.x LTS` | Spring Boot 3.x 官方基线，长期支持稳定 |
| **后端核心框架** | Spring Boot | `3.3.5` | 集成 Spring 6.1 + Spring MVC + Tomcat 10.1 |
| **持久层（SSM-M）** | MyBatis-Plus | `3.5.7`（`mybatis-plus-spring-boot3-starter`） | 兼容 Spring Boot 3，保留完整 MyBatis XML 能力 |
| **数据库** | MySQL | `8.0.39` | InnoDB 事务行锁、JSON 字段与索引支持完善 |
| **数据库连接池** | HikariCP | Spring Boot 内置（`5.1.x`） | 高性能零配置连接池 |
| **安全认证** | Spring Security + JJWT | Spring Security `6.3.x` + `jjwt 0.12.6` | 无状态 JWT 认证 + `@PreAuthorize` 角色控制 |
| **参数校验** | Hibernate Validator | `spring-boot-starter-validation` (`8.0.x`) | 声明式 DTO 校验 |
| **API 文档** | Knife4j OpenAPI 3 | `4.5.0` | 美观中文接口文档，支持线上调试与导出 |
| **后端构建工具** | Apache Maven | `3.9.9` | 标准化构建与依赖管理 |
| **前端运行时** | Node.js + pnpm | Node `20.18.x LTS` + pnpm `9.x` | 快速确定性依赖安装 |
| **前端框架** | Vue + TypeScript + Vite | Vue `3.5.x` + TS `5.6.x` + Vite `5.4.x` | `<script setup>` + 强类型开发体验 |
| **路由与状态** | Vue Router + Pinia + Axios | Router `4.4.x` + Pinia `2.2.x` + Axios `1.7.x` | Vue 3 官方推荐生态 |
| **UI 组件库** | Naive UI + Tailwind CSS | Naive UI `2.40.x` + Tailwind `3.4.x` | 原生 TS、主题高度可定制、视觉极简疗愈 |
| **图标与图表** | Lucide Vue Next + ECharts + Day.js | Lucide `0.453.x` + ECharts `5.5.x` + Day.js `1.11.x` | 统一柔和线性图标与体重/经营数据可视化 |
| **反向代理** | Nginx | `1.27-alpine` | 轻量镜像托管 SPA、代理 API 与上传图片 |
| **容器编排** | Docker Engine + Compose | Docker `24+` / Compose `v2.20+` | 支持 `service_healthy` 条件依赖启动 |

---

## 3. 数据库详细设计（MySQL 8.0）

### 3.1 核心实体关系图（ER 图）

```mermaid
erDiagram
    sys_user ||--o| groomer_profile : "洗护师扩展信息"
    sys_user ||--o{ pet : "拥有多只宠物"
    pet ||--o{ pet_alert_tag : "配置禁忌标签"
    pet ||--o{ health_record : "沉淀健康档案"
    pet ||--o{ health_reminder : "生成到期提醒"
    health_reminder_rule ||--o{ health_reminder : "按周期模板生成"
    health_record ||--o| health_reminder : "触发提醒"

    service_category ||--o{ service_item : "包含服务项目"
    service_item ||--o{ service_pricing : "阶梯定价与耗时"

    groomer_profile ||--o{ groomer_schedule : "每日排班与锁锚点"
    sys_user ||--o{ appointment : "宠物主下单"
    pet ||--o{ appointment : "被洗护宠物"
    groomer_profile ||--o{ appointment : "指派洗护师"
    groomer_schedule ||--o{ appointment : "归属当日排班"

    appointment ||--|{ appointment_item : "服务项目快照"
    appointment ||--o{ appointment_stage_log : "状态进度日志"
    appointment ||--o| grooming_checkup : "洗护前健康初检"
    appointment ||--o| appointment_review : "服务评价"
    grooming_checkup ||--o| health_record : "同步至健康时间轴"

    sys_user ||--o{ sys_notification : "接收站内通知"
    sys_user ||--o{ sys_operation_log : "审计操作记录"
```

### 3.2 通用表设计规范
- 字符集：`ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci`；
- 通用审计字段（除纯日志表外均包含）：
  - `created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间'`
  - `updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间'`
  - `deleted TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删 1已删'`

### 3.3 全部 19 张核心表结构定义

#### 1. `sys_user`（用户账号表）
| 字段名 | 类型 | 可空 | 默认值 | 说明 |
| :--- | :--- | :---: | :--- | :--- |
| `id` | `BIGINT UNSIGNED` | N | `AUTO_INCREMENT` | 主键 ID |
| `username` | `VARCHAR(32)` | N | - | 登录用户名（唯一） |
| `phone` | `VARCHAR(20)` | N | - | 手机号（唯一） |
| `password_hash` | `VARCHAR(100)` | N | - | BCrypt 加密密码 |
| `nickname` | `VARCHAR(50)` | N | - | 显示昵称 |
| `avatar_url` | `VARCHAR(255)` | Y | `NULL` | 头像相对路径 |
| `role` | `VARCHAR(16)` | N | `'OWNER'` | 角色：`OWNER`/`GROOMER`/`ADMIN` |
| `status` | `TINYINT(1)` | N | `1` | 状态：`1`正常 `0`禁用 |
| `login_fail_count` | `INT` | N | `0` | 连续登录失败次数 |
| `lock_until` | `DATETIME` | Y | `NULL` | 账号锁定截止时间 |
| `last_login_at` | `DATETIME` | Y | `NULL` | 最近登录时间 |
| `created_at` / `updated_at` / `deleted` | 通用审计字段 | N | 见规范 | 审计与逻辑删除 |

- **索引**：`PRIMARY KEY (id)`、`UNIQUE KEY uk_username (username)`、`UNIQUE KEY uk_phone (phone)`、`KEY idx_role_status (role, status)`。

#### 2. `groomer_profile`（洗护师扩展档案表）
| 字段名 | 类型 | 可空 | 默认值 | 说明 |
| :--- | :--- | :---: | :--- | :--- |
| `id` | `BIGINT UNSIGNED` | N | `AUTO_INCREMENT` | 洗护师档案 ID |
| `user_id` | `BIGINT UNSIGNED` | N | - | 关联 `sys_user.id`（唯一） |
| `employee_no` | `VARCHAR(32)` | N | - | 员工工号（唯一） |
| `title` | `VARCHAR(50)` | N | `'资深洗护师'` | 头衔（如首席美容师/猫咪洗护专员） |
| `specialty_species` | `VARCHAR(32)` | N | `'ALL'` | 擅长物种：`DOG`/`CAT`/`ALL` |
| `experience_years` | `TINYINT UNSIGNED` | N | `1` | 从业年限 |
| `bio` | `VARCHAR(500)` | Y | `NULL` | 个人简介与擅长风格 |
| `avg_rating` | `DECIMAL(3,2)` | N | `5.00` | 综合评价平均分 |
| `completed_orders` | `INT UNSIGNED` | N | `0` | 累计完成订单数 |
| `work_status` | `TINYINT(1)` | N | `1` | 接单状态：`1`在职可接单 `0`停用/离职 |
| `created_at` / `updated_at` / `deleted` | 通用审计字段 | N | 见规范 | 审计与逻辑删除 |

- **索引**：`PRIMARY KEY (id)`、`UNIQUE KEY uk_user_id (user_id)`、`UNIQUE KEY uk_employee_no (employee_no)`、`KEY idx_species_status (specialty_species, work_status)`。

#### 3. `pet`（宠物基础档案表）
| 字段名 | 类型 | 可空 | 默认值 | 说明 |
| :--- | :--- | :---: | :--- | :--- |
| `id` | `BIGINT UNSIGNED` | N | `AUTO_INCREMENT` | 宠物 ID |
| `owner_id` | `BIGINT UNSIGNED` | N | - | 所属宠物主 `sys_user.id` |
| `name` | `VARCHAR(50)` | N | - | 宠物昵称 |
| `species` | `VARCHAR(16)` | N | - | 物种：`DOG`/`CAT` |
| `breed` | `VARCHAR(64)` | N | - | 品种（如泰迪、金毛、英短） |
| `gender` | `VARCHAR(16)` | N | `'UNKNOWN'` | 性别：`MALE`/`FEMALE`/`UNKNOWN` |
| `birthday` | `DATE` | Y | `NULL` | 出生日期 |
| `weight_kg` | `DECIMAL(5,2)` | N | - | 当前最新体重（kg） |
| `size_level` | `VARCHAR(16)` | N | - | 体型：`SMALL`/`MEDIUM`/`LARGE` |
| `coat_type` | `VARCHAR(16)` | N | - | 毛长：`SHORT`/`LONG` |
| `neutered` | `TINYINT(1)` | N | `0` | 是否绝育：`0`否 `1`是 |
| `microchip_no` | `VARCHAR(64)` | Y | `NULL` | 芯片编号 |
| `avatar_url` | `VARCHAR(255)` | Y | `NULL` | 宠物头像路径 |
| `remark` | `VARCHAR(500)` | Y | `NULL` | 性格与日常照顾备注 |
| `created_at` / `updated_at` / `deleted` | 通用审计字段 | N | 见规范 | 审计与逻辑删除 |

- **索引**：`PRIMARY KEY (id)`、`KEY idx_owner_deleted (owner_id, deleted)`、`KEY idx_species_size (species, size_level)`。

#### 4. `pet_alert_tag`（宠物洗护禁忌与健康警示标签表）
| 字段名 | 类型 | 可空 | 默认值 | 说明 |
| :--- | :--- | :---: | :--- | :--- |
| `id` | `BIGINT UNSIGNED` | N | `AUTO_INCREMENT` | 主键 ID |
| `pet_id` | `BIGINT UNSIGNED` | N | - | 关联 `pet.id` |
| `tag_name` | `VARCHAR(50)` | N | - | 标签名（如皮肤敏感、吹风应激） |
| `severity` | `VARCHAR(16)` | N | `'MEDIUM'` | 风险等级：`HIGH`/`MEDIUM`/`LOW` |
| `description` | `VARCHAR(255)` | Y | `NULL` | 详细注意事项或过敏原说明 |
| `created_by` | `BIGINT UNSIGNED` | N | - | 添加人 `sys_user.id` |
| `created_at` / `updated_at` / `deleted` | 通用审计字段 | N | 见规范 | 审计与逻辑删除 |

- **索引**：`PRIMARY KEY (id)`、`KEY idx_pet_severity (pet_id, severity, deleted)`。

#### 5. `service_category`（洗护服务分类表）
| 字段名 | 类型 | 可空 | 默认值 | 说明 |
| :--- | :--- | :---: | :--- | :--- |
| `id` | `BIGINT UNSIGNED` | N | `AUTO_INCREMENT` | 分类 ID |
| `name` | `VARCHAR(50)` | N | - | 分类名称（唯一） |
| `icon` | `VARCHAR(50)` | Y | `NULL` | Lucide 图标标识 |
| `sort_order` | `INT` | N | `0` | 排序权重（越小越靠前） |
| `status` | `TINYINT(1)` | N | `1` | `1`启用 `0`停用 |
| `created_at` / `updated_at` / `deleted` | 通用审计字段 | N | 见规范 | 审计与逻辑删除 |

- **索引**：`PRIMARY KEY (id)`、`UNIQUE KEY uk_category_name (name)`。

#### 6. `service_item`（洗护服务项目表）
| 字段名 | 类型 | 可空 | 默认值 | 说明 |
| :--- | :--- | :---: | :--- | :--- |
| `id` | `BIGINT UNSIGNED` | N | `AUTO_INCREMENT` | 服务项目 ID |
| `category_id` | `BIGINT UNSIGNED` | N | - | 关联 `service_category.id` |
| `name` | `VARCHAR(80)` | N | - | 服务名称 |
| `item_type` | `VARCHAR(16)` | N | `'PACKAGE'` | 类型：`PACKAGE`主套餐 / `ADDON`可选加项 |
| `applicable_species` | `VARCHAR(16)` | N | `'ALL'` | 适用物种：`DOG`/`CAT`/`ALL` |
| `cover_url` | `VARCHAR(255)` | Y | `NULL` | 封面图路径 |
| `summary` | `VARCHAR(255)` | Y | `NULL` | 一句话卖点简介 |
| `service_steps` | `JSON` | Y | `NULL` | 服务步骤字符串数组 JSON |
| `is_featured` | `TINYINT(1)` | N | `0` | 是否首页推荐 |
| `sort_order` | `INT` | N | `0` | 排序权重 |
| `status` | `TINYINT(1)` | N | `1` | `1`上架 `0`下架 |
| `created_at` / `updated_at` / `deleted` | 通用审计字段 | N | 见规范 | 审计与逻辑删除 |

- **索引**：`PRIMARY KEY (id)`、`KEY idx_cat_type_status (category_id, item_type, status, deleted)`。

#### 7. `service_pricing`（服务阶梯定价与耗时表）
| 字段名 | 类型 | 可空 | 默认值 | 说明 |
| :--- | :--- | :---: | :--- | :--- |
| `id` | `BIGINT UNSIGNED` | N | `AUTO_INCREMENT` | 主键 ID |
| `service_id` | `BIGINT UNSIGNED` | N | - | 关联 `service_item.id` |
| `species` | `VARCHAR(16)` | N | - | 物种：`DOG`/`CAT` |
| `size_level` | `VARCHAR(16)` | N | - | 体型：`SMALL`/`MEDIUM`/`LARGE` |
| `coat_type` | `VARCHAR(16)` | N | - | 毛长：`SHORT`/`LONG` |
| `price` | `DECIMAL(10,2)` | N | - | 售价（元） |
| `duration_minutes` | `INT UNSIGNED` | N | - | 预计耗时（分钟，建议为 15/30 倍数） |
| `enabled` | `TINYINT(1)` | N | `1` | 是否开放该规格 |
| `created_at` / `updated_at` / `deleted` | 通用审计字段 | N | 见规范 | 审计与逻辑删除 |

- **索引**：`PRIMARY KEY (id)`、`UNIQUE KEY uk_service_spec (service_id, species, size_level, coat_type)`。

#### 8. `groomer_schedule`（洗护师每日排班表 — 并发预约行锁锚点）
| 字段名 | 类型 | 可空 | 默认值 | 说明 |
| :--- | :--- | :---: | :--- | :--- |
| `id` | `BIGINT UNSIGNED` | N | `AUTO_INCREMENT` | 排班 ID |
| `groomer_id` | `BIGINT UNSIGNED` | N | - | 关联 `groomer_profile.id` |
| `work_date` | `DATE` | N | - | 排班日期 |
| `start_time` | `TIME` | N | `'09:00:00'` | 上班开始时间 |
| `end_time` | `TIME` | N | `'18:00:00'` | 下班结束时间 |
| `break_start_time` | `TIME` | Y | `'12:00:00'` | 午休开始时间 |
| `break_end_time` | `TIME` | Y | `'13:00:00'` | 午休结束时间 |
| `max_orders` | `INT UNSIGNED` | N | `6` | 当日最大接单上限 |
| `status` | `VARCHAR(16)` | N | `'WORKING'` | 状态：`WORKING`/`REST`/`LEAVE` |
| `remark` | `VARCHAR(255)` | Y | `NULL` | 排班备注 |
| `version` | `INT UNSIGNED` | N | `0` | 乐观锁版本号 |
| `created_at` / `updated_at` / `deleted` | 通用审计字段 | N | 见规范 | 审计与逻辑删除 |

- **索引**：`PRIMARY KEY (id)`、`UNIQUE KEY uk_groomer_date (groomer_id, work_date)`、`KEY idx_date_status (work_date, status)`。

#### 9. `appointment`（洗护预约主订单表）
| 字段名 | 类型 | 可空 | 默认值 | 说明 |
| :--- | :--- | :---: | :--- | :--- |
| `id` | `BIGINT UNSIGNED` | N | `AUTO_INCREMENT` | 预约订单 ID |
| `order_no` | `VARCHAR(32)` | N | - | 业务订单号（如 `PC202611300001`，唯一） |
| `owner_id` | `BIGINT UNSIGNED` | N | - | 下单宠物主 `sys_user.id` |
| `pet_id` | `BIGINT UNSIGNED` | N | - | 预约宠物 `pet.id` |
| `groomer_id` | `BIGINT UNSIGNED` | N | - | 指派洗护师 `groomer_profile.id` |
| `schedule_id` | `BIGINT UNSIGNED` | N | - | 关联 `groomer_schedule.id` |
| `appointment_date` | `DATE` | N | - | 预约服务日期 |
| `start_time` | `TIME` | N | - | 预约开始时间（30 分钟粒度） |
| `end_time` | `TIME` | N | - | 预约结束时间（按槽位数对齐） |
| `total_duration_minutes` | `INT UNSIGNED` | N | - | 预计服务总耗时（分钟） |
| `total_amount` | `DECIMAL(10,2)` | N | - | 订单总金额（元） |
| `status` | `VARCHAR(20)` | N | `'PENDING_PAY'` | 主状态：`PENDING_PAY`/`CONFIRMED`/`IN_SERVICE`/`COMPLETED`/`CANCELLED`/`NO_SHOW` |
| `service_stage` | `VARCHAR(20)` | N | `'NONE'` | 服务子阶段：`NONE`/`CHECKED_IN`/`PRE_CHECK`/`WASHING`/`GROOMING`/`READY_PICKUP`/`FINISHED` |
| `pay_status` | `VARCHAR(16)` | N | `'UNPAID'` | 支付状态：`UNPAID`/`PAID`/`REFUNDING`/`REFUNDED` |
| `pay_time` | `DATETIME` | Y | `NULL` | 模拟支付时间 |
| `expire_at` | `DATETIME` | Y | `NULL` | 待支付超时时间（创建 +15min） |
| `verify_code` | `VARCHAR(8)` | Y | `NULL` | 6 位数字到店核销码 |
| `alert_tags_snapshot` | `JSON` | Y | `NULL` | 下单时宠物禁忌标签快照 JSON |
| `owner_remark` | `VARCHAR(500)` | Y | `NULL` | 宠物主下单备注 |
| `reschedule_count` | `TINYINT UNSIGNED` | N | `0` | 自助改期次数（上限 2） |
| `cancel_request_status` | `VARCHAR(16)` | N | `'NONE'` | 人工退单/中止申请状态：`NONE`/`PENDING`/`APPROVED`/`REJECTED` |
| `cancel_reason` | `VARCHAR(255)` | Y | `NULL` | 取消或中止原因 |
| `cancelled_at` | `DATETIME` | Y | `NULL` | 取消时间 |
| `completed_at` | `DATETIME` | Y | `NULL` | 交接完成时间 |
| `reviewed` | `TINYINT(1)` | N | `0` | 是否已评价：`0`否 `1`是 |
| `created_at` / `updated_at` / `deleted` | 通用审计字段 | N | 见规范 | 审计与逻辑删除 |

- **索引**：
  - `PRIMARY KEY (id)`
  - `UNIQUE KEY uk_order_no (order_no)`
  - `KEY idx_groomer_date_status (groomer_id, appointment_date, status, start_time, end_time)`（并发冲突校验核心覆盖索引）
  - `KEY idx_pet_date_status (pet_id, appointment_date, status)`（同宠防重约索引）
  - `KEY idx_owner_created (owner_id, created_at)`
  - `KEY idx_status_expire (status, expire_at)`（定时任务超时释放索引）

#### 10. `appointment_item`（预约服务项目快照表）
| 字段名 | 类型 | 可空 | 默认值 | 说明 |
| :--- | :--- | :---: | :--- | :--- |
| `id` | `BIGINT UNSIGNED` | N | `AUTO_INCREMENT` | 主键 ID |
| `appointment_id` | `BIGINT UNSIGNED` | N | - | 关联 `appointment.id` |
| `service_id` | `BIGINT UNSIGNED` | N | - | 关联 `service_item.id` |
| `service_name` | `VARCHAR(80)` | N | - | 服务名称快照 |
| `item_type` | `VARCHAR(16)` | N | - | `PACKAGE` / `ADDON` |
| `unit_price` | `DECIMAL(10,2)` | N | - | 匹配阶梯单价快照（元） |
| `duration_minutes` | `INT UNSIGNED` | N | - | 预计耗时快照（分钟） |
| `created_at` | `DATETIME` | N | `CURRENT_TIMESTAMP` | 创建时间 |

- **索引**：`PRIMARY KEY (id)`、`KEY idx_appointment_id (appointment_id)`。

#### 11. `appointment_stage_log`（预约状态与服务进度流转日志表）
| 字段名 | 类型 | 可空 | 默认值 | 说明 |
| :--- | :--- | :---: | :--- | :--- |
| `id` | `BIGINT UNSIGNED` | N | `AUTO_INCREMENT` | 日志 ID |
| `appointment_id` | `BIGINT UNSIGNED` | N | - | 关联 `appointment.id` |
| `from_status` | `VARCHAR(20)` | Y | `NULL` | 变更前主状态 |
| `to_status` | `VARCHAR(20)` | N | - | 变更后主状态 |
| `from_stage` | `VARCHAR(20)` | Y | `NULL` | 变更前子阶段 |
| `to_stage` | `VARCHAR(20)` | N | - | 变更后子阶段 |
| `operator_id` | `BIGINT UNSIGNED` | Y | `NULL` | 操作人 ID（系统任务为 `NULL`） |
| `operator_role` | `VARCHAR(16)` | N | `'SYSTEM'` | `OWNER`/`GROOMER`/`ADMIN`/`SYSTEM` |
| `note` | `VARCHAR(255)` | Y | `NULL` | 变更说明（如改派信息/退款原因） |
| `created_at` | `DATETIME` | N | `CURRENT_TIMESTAMP` | 变更时间 |

- **索引**：`PRIMARY KEY (id)`、`KEY idx_appt_created (appointment_id, created_at)`。

#### 12. `appointment_review`（洗护服务评价表）
| 字段名 | 类型 | 可空 | 默认值 | 说明 |
| :--- | :--- | :---: | :--- | :--- |
| `id` | `BIGINT UNSIGNED` | N | `AUTO_INCREMENT` | 评价 ID |
| `appointment_id` | `BIGINT UNSIGNED` | N | - | 关联 `appointment.id`（唯一，1 单 1 评） |
| `owner_id` | `BIGINT UNSIGNED` | N | - | 宠物主 `sys_user.id` |
| `groomer_id` | `BIGINT UNSIGNED` | N | - | 洗护师 `groomer_profile.id` |
| `service_rating` | `TINYINT UNSIGNED` | N | - | 整体服务评分（1~5） |
| `groomer_rating` | `TINYINT UNSIGNED` | N | - | 洗护师专业评分（1~5） |
| `tags` | `JSON` | Y | `NULL` | 快捷标签数组 JSON |
| `content` | `VARCHAR(500)` | Y | `NULL` | 评价正文 |
| `image_urls` | `JSON` | Y | `NULL` | 评价晒图路径数组 JSON（最多 6 张） |
| `merchant_reply` | `VARCHAR(500)` | Y | `NULL` | 门店官方回复 |
| `replied_at` | `DATETIME` | Y | `NULL` | 回复时间 |
| `visible` | `TINYINT(1)` | N | `1` | 是否前台可见：`1`可见 `0`管理员隐藏 |
| `created_at` / `updated_at` / `deleted` | 通用审计字段 | N | 见规范 | 审计与逻辑删除 |

- **索引**：`PRIMARY KEY (id)`、`UNIQUE KEY uk_review_appt (appointment_id)`、`KEY idx_groomer_visible (groomer_id, visible, created_at)`。

#### 13. `grooming_checkup`（洗护前健康初检记录表）
| 字段名 | 类型 | 可空 | 默认值 | 说明 |
| :--- | :--- | :---: | :--- | :--- |
| `id` | `BIGINT UNSIGNED` | N | `AUTO_INCREMENT` | 初检记录 ID |
| `appointment_id` | `BIGINT UNSIGNED` | N | - | 关联 `appointment.id`（唯一） |
| `pet_id` | `BIGINT UNSIGNED` | N | - | 关联 `pet.id` |
| `groomer_id` | `BIGINT UNSIGNED` | N | - | 执行初检洗护师 `groomer_profile.id` |
| `alert_confirmed` | `TINYINT(1)` | N | `0` | 是否已强制确认宠物禁忌标签：`1`已确认 |
| `alert_confirmed_at` | `DATETIME` | Y | `NULL` | 禁忌确认时间戳 |
| `skin_status` | `VARCHAR(20)` | N | `'NORMAL'` | `NORMAL`/`REDNESS`/`DANDRUFF`/`PARASITE`/`WOUND` |
| `ear_status` | `VARCHAR(20)` | N | `'NORMAL'` | `NORMAL`/`DIRTY`/`INFLAMED` |
| `coat_status` | `VARCHAR(20)` | N | `'NORMAL'` | `NORMAL`/`SLIGHT_MAT`/`SEVERE_MAT` |
| `mood_status` | `VARCHAR(20)` | N | `'CALM'` | `CALM`/`NERVOUS`/`STRESSED` |
| `weight_kg` | `DECIMAL(5,2)` | Y | `NULL` | 当次门店称重（kg） |
| `has_abnormality` | `TINYINT(1)` | N | `0` | 是否存在任一异常：`1`异常 `0`正常 |
| `suitable_for_grooming` | `TINYINT(1)` | N | `1` | 是否适宜继续洗护：`1`适宜 `0`建议中止 |
| `findings` | `VARCHAR(500)` | Y | `NULL` | 初检异常描述与观察备注 |
| `photo_urls` | `JSON` | Y | `NULL` | 初检实拍照片路径数组 JSON（最多 6 张） |
| `care_advice` | `VARCHAR(500)` | Y | `NULL` | 洗护后居家护理建议 |
| `follow_up_status` | `VARCHAR(16)` | N | `'NONE'` | 管理员异常跟进：`NONE`(无异常)/`PENDING`(待跟进)/`FOLLOWED`(已跟进) |
| `follow_up_note` | `VARCHAR(500)` | Y | `NULL` | 管理员回访跟进记录 |
| `followed_by` | `BIGINT UNSIGNED` | Y | `NULL` | 跟进管理员 `sys_user.id` |
| `followed_at` | `DATETIME` | Y | `NULL` | 跟进时间 |
| `created_at` / `updated_at` / `deleted` | 通用审计字段 | N | 见规范 | 审计与逻辑删除 |

- **索引**：`PRIMARY KEY (id)`、`UNIQUE KEY uk_checkup_appt (appointment_id)`、`KEY idx_pet_created (pet_id, created_at)`、`KEY idx_abnormal_followup (has_abnormality, follow_up_status, created_at)`。

#### 14. `health_record`（宠物全生命周期健康记录表）
| 字段名 | 类型 | 可空 | 默认值 | 说明 |
| :--- | :--- | :---: | :--- | :--- |
| `id` | `BIGINT UNSIGNED` | N | `AUTO_INCREMENT` | 健康记录 ID |
| `pet_id` | `BIGINT UNSIGNED` | N | - | 关联 `pet.id` |
| `record_type` | `VARCHAR(24)` | N | - | `VACCINE`/`DEWORM_INTERNAL`/`DEWORM_EXTERNAL`/`CHECKUP`/`WEIGHT`/`GROOMING_CHECK` |
| `title` | `VARCHAR(100)` | N | - | 记录标题（如「犬六联疫苗加强针」「门店洗护健康初检」） |
| `record_date` | `DATE` | N | - | 执行/检查日期 |
| `next_due_date` | `DATE` | Y | `NULL` | 下次到期/复诊日期 |
| `institution` | `VARCHAR(100)` | Y | `NULL` | 接种机构 / 医院 / 门店名称 |
| `product_or_drug` | `VARCHAR(100)` | Y | `NULL` | 疫苗名称 / 驱虫药名 / 用药说明 |
| `weight_kg` | `DECIMAL(5,2)` | Y | `NULL` | 体重数值（kg，当 `record_type='WEIGHT'` 时必填） |
| `is_abnormal` | `TINYINT(1)` | N | `0` | 是否健康异常标红 |
| `details` | `TEXT` | Y | `NULL` | 症状、诊断、初检结构化摘要与护理建议 |
| `attachment_urls` | `JSON` | Y | `NULL` | 凭证/病历/初检照片路径数组 JSON |
| `source_checkup_id` | `BIGINT UNSIGNED` | Y | `NULL` | 若由洗护初检同步则关联 `grooming_checkup.id` |
| `created_by` | `BIGINT UNSIGNED` | N | - | 创建人 `sys_user.id` |
| `created_role` | `VARCHAR(16)` | N | - | 创建来源角色：`OWNER`/`GROOMER`/`ADMIN` |
| `created_at` / `updated_at` / `deleted` | 通用审计字段 | N | 见规范 | 审计与逻辑删除 |

- **索引**：`PRIMARY KEY (id)`、`KEY idx_pet_type_date (pet_id, record_type, record_date)`、`KEY idx_source_checkup (source_checkup_id)`。

#### 15. `health_reminder_rule`（健康提醒标准周期模板表）
| 字段名 | 类型 | 可空 | 默认值 | 说明 |
| :--- | :--- | :---: | :--- | :--- |
| `id` | `BIGINT UNSIGNED` | N | `AUTO_INCREMENT` | 规则模板 ID |
| `species` | `VARCHAR(16)` | N | `'ALL'` | 适用物种：`DOG`/`CAT`/`ALL` |
| `record_type` | `VARCHAR(24)` | N | - | `VACCINE`/`DEWORM_INTERNAL`/`DEWORM_EXTERNAL` |
| `item_name` | `VARCHAR(80)` | N | - | 标准项目名（如「狂犬疫苗」「体外驱虫」） |
| `interval_days` | `INT UNSIGNED` | N | - | 推荐间隔天数（如 365 / 90 / 30） |
| `advance_days` | `INT UNSIGNED` | N | `7` | 提前提醒天数 |
| `description` | `VARCHAR(255)` | Y | `NULL` | 科普与提醒说明 |
| `enabled` | `TINYINT(1)` | N | `1` | `1`启用 `0`停用 |
| `created_at` / `updated_at` / `deleted` | 通用审计字段 | N | 见规范 | 审计与逻辑删除 |

- **索引**：`PRIMARY KEY (id)`、`KEY idx_species_type_enabled (species, record_type, enabled)`。

#### 16. `health_reminder`（宠物健康到期提醒任务表）
| 字段名 | 类型 | 可空 | 默认值 | 说明 |
| :--- | :--- | :---: | :--- | :--- |
| `id` | `BIGINT UNSIGNED` | N | `AUTO_INCREMENT` | 提醒任务 ID |
| `pet_id` | `BIGINT UNSIGNED` | N | - | 关联 `pet.id` |
| `owner_id` | `BIGINT UNSIGNED` | N | - | 冗余宠物主 `sys_user.id` 便于查询 |
| `source_record_id` | `BIGINT UNSIGNED` | Y | `NULL` | 触发来源 `health_record.id` |
| `rule_id` | `BIGINT UNSIGNED` | Y | `NULL` | 匹配模板 `health_reminder_rule.id` |
| `record_type` | `VARCHAR(24)` | N | - | `VACCINE`/`DEWORM_INTERNAL`/`DEWORM_EXTERNAL`/`CHECKUP` |
| `title` | `VARCHAR(100)` | N | - | 提醒标题（如「糯米 - 体外驱虫即将到期」） |
| `due_date` | `DATE` | N | - | 到期日期 |
| `advance_days` | `INT UNSIGNED` | N | `7` | 提前提醒天数 |
| `status` | `VARCHAR(16)` | N | `'UPCOMING'` | `UPCOMING`/`DUE_SOON`/`OVERDUE`/`DONE`/`IGNORED` |
| `completed_at` | `DATETIME` | Y | `NULL` | 标记完成时间 |
| `created_at` / `updated_at` / `deleted` | 通用审计字段 | N | 见规范 | 审计与逻辑删除 |

- **索引**：`PRIMARY KEY (id)`、`KEY idx_owner_status_due (owner_id, status, due_date)`、`KEY idx_status_due (status, due_date)`（定时任务扫描核心索引）。

#### 17. `sys_notification`（站内消息通知表）
| 字段名 | 类型 | 可空 | 默认值 | 说明 |
| :--- | :--- | :---: | :--- | :--- |
| `id` | `BIGINT UNSIGNED` | N | `AUTO_INCREMENT` | 通知 ID |
| `user_id` | `BIGINT UNSIGNED` | N | - | 接收用户 `sys_user.id` |
| `category` | `VARCHAR(24)` | N | - | `APPOINTMENT`/`HEALTH_REMINDER`/`HEALTH_ALERT`/`SYSTEM` |
| `title` | `VARCHAR(120)` | N | - | 通知标题 |
| `content` | `VARCHAR(500)` | N | - | 通知正文 |
| `biz_type` | `VARCHAR(32)` | Y | `NULL` | 关联业务类型（如 `APPOINTMENT`/`PET_HEALTH`/`CHECKUP`） |
| `biz_id` | `BIGINT UNSIGNED` | Y | `NULL` | 关联业务主键 ID |
| `is_read` | `TINYINT(1)` | N | `0` | 是否已读：`0`未读 `1`已读 |
| `read_at` | `DATETIME` | Y | `NULL` | 已读时间 |
| `dedupe_key` | `VARCHAR(120)` | Y | `NULL` | 幂等去重键（非空唯一，防止定时任务重复推送） |
| `created_at` | `DATETIME` | N | `CURRENT_TIMESTAMP` | 创建时间 |

- **索引**：`PRIMARY KEY (id)`、`UNIQUE KEY uk_dedupe_key (dedupe_key)`、`KEY idx_user_read_created (user_id, is_read, created_at)`。

#### 18. `sys_banner_notice`（首页轮播图与门店公告表）
| 字段名 | 类型 | 可空 | 默认值 | 说明 |
| :--- | :--- | :---: | :--- | :--- |
| `id` | `BIGINT UNSIGNED` | N | `AUTO_INCREMENT` | 主键 ID |
| `content_type` | `VARCHAR(16)` | N | - | `BANNER`轮播图 / `NOTICE`门店公告 |
| `title` | `VARCHAR(100)` | N | - | 标题 |
| `image_url` | `VARCHAR(255)` | Y | `NULL` | 轮播图片路径（`BANNER` 必填） |
| `content` | `TEXT` | Y | `NULL` | 公告正文（`NOTICE` 必填） |
| `link_url` | `VARCHAR(255)` | Y | `NULL` | 点击跳转站内路由 |
| `is_pinned` | `TINYINT(1)` | N | `0` | 是否置顶 |
| `sort_order` | `INT` | N | `0` | 排序权重 |
| `status` | `TINYINT(1)` | N | `1` | `1`已发布 `0`草稿/下线 |
| `created_at` / `updated_at` / `deleted` | 通用审计字段 | N | 见规范 | 审计与逻辑删除 |

- **索引**：`PRIMARY KEY (id)`、`KEY idx_type_status_sort (content_type, status, sort_order)`。

#### 19. `sys_operation_log`（系统关键操作审计日志表）
| 字段名 | 类型 | 可空 | 默认值 | 说明 |
| :--- | :--- | :---: | :--- | :--- |
| `id` | `BIGINT UNSIGNED` | N | `AUTO_INCREMENT` | 日志 ID |
| `operator_id` | `BIGINT UNSIGNED` | Y | `NULL` | 操作人 ID |
| `operator_name` | `VARCHAR(50)` | Y | `NULL` | 操作人用户名/昵称 |
| `operator_role` | `VARCHAR(16)` | Y | `NULL` | 操作人角色 |
| `module` | `VARCHAR(32)` | N | - | 业务模块（如 `SERVICE`/`SCHEDULE`/`APPOINTMENT`/`USER`） |
| `action` | `VARCHAR(64)` | N | - | 操作动作说明 |
| `request_method` | `VARCHAR(10)` | N | - | HTTP Method |
| `request_path` | `VARCHAR(200)` | N | - | 请求 URI |
| `request_summary` | `VARCHAR(1000)` | Y | `NULL` | 脱敏后请求参数摘要 |
| `client_ip` | `VARCHAR(45)` | Y | `NULL` | 客户端 IP |
| `success` | `TINYINT(1)` | N | `1` | `1`成功 `0`失败 |
| `duration_ms` | `INT UNSIGNED` | N | `0` | 耗时（毫秒） |
| `created_at` | `DATETIME` | N | `CURRENT_TIMESTAMP` | 操作时间 |

- **索引**：`PRIMARY KEY (id)`、`KEY idx_module_created (module, created_at)`、`KEY idx_operator_created (operator_id, created_at)`。

### 3.4 初始化种子数据规划（`docker/mysql/init/02_seed.sql`）

容器首次启动时自动导入完整演示数据，确保开箱即可完整走通三端核心流程：
- **默认演示账号**（统一演示密码 `PetCare@2026`，以 BCrypt 密文落库）：
  - 管理员：`admin`（手机号 `13800000001`，角色 `ADMIN`）
  - 洗护师 1：`groomer_lin`（林小暖，首席犬猫美容师，`ALL`，工号 `G001`）
  - 洗护师 2：`groomer_chen`（陈知远，资深犬类洗护师，`DOG`，工号 `G002`）
  - 宠物主 1：`owner_su`（苏晴，手机号 `13900000001`，名下 2 只宠物：泰迪「糯米」与英短「汤圆」）
  - 宠物主 2：`owner_zhou`（周航，手机号 `13900000002`，名下 1 只金毛「大黄」）
- **宠物与禁忌标签**：为「糯米」配置「耳道易发炎（`MEDIUM`）」「吹风应激（`HIGH`）」，为「汤圆」配置「皮肤敏感（`MEDIUM`）」，便于直接演示初检强制确认。
- **服务分类与定价**：预置 4 个分类（基础洗护、精致造型、舒缓 SPA、单项加购）、4 个主套餐 + 4 个加项，以及覆盖 `DOG/CAT × SMALL/MEDIUM/LARGE × SHORT/LONG` 的完整阶梯定价矩阵。
- **动态日期排班**：使用 MySQL `CURDATE() + INTERVAL n DAY` 为 2 位洗护师自动生成从今天起未来 14 天的标准排班（`09:00–18:00`，午休 `12:00–13:00`，每日上限 6 单）。
- **提醒规则模板与健康档案**：预置 5 条标准模板（犬六联 365 天、犬狂犬 365 天、猫三联 365 天、体内驱虫 90 天、体外驱虫 30 天），以及包含 6 个时间点体重记录、1 条即将到期提醒、1 条已逾期提醒、1 笔已完成带评价与初检记录的演示订单、1 笔今日待核销订单。

---

## 4. RESTful API 接口规格

### 4.1 统一响应体与分页规范

#### 统一响应结构 `Result<T>`
```json
{
  "code": 0,
  "message": "OK",
  "data": {},
  "timestamp": "2026-11-30 10:15:00"
}
```
> 约定：`code == 0` 表示业务成功；非 0 表示业务或系统错误，HTTP 状态码语义同步对齐（参数校验 `400`、未登录 `401`、无权限 `403`、资源不存在 `404`、并发/状态冲突 `409`、服务异常 `500`）。

#### 统一分页结构 `PageResult<T>`
请求参数：`page`（默认 `1`，最小 `1`）、`size`（默认 `10`，上限 `100`）。
```json
{
  "records": [],
  "total": 42,
  "page": 1,
  "size": 10,
  "pages": 5
}
```

### 4.2 全局业务错误码表

| 错误码 | 常量标识 | HTTP 状态 | 语义说明 |
| :--- | :--- | :---: | :--- |
| `0` | `SUCCESS` | `200` | 操作成功 |
| `10001` | `VALIDATION_ERROR` | `400` | 请求参数校验失败（附带字段错误详情） |
| `10002` | `RESOURCE_NOT_FOUND` | `404` | 目标资源不存在或已删除 |
| `20001` | `UNAUTHORIZED` | `401` | 未登录或 Access Token 无效/过期 |
| `20002` | `REFRESH_TOKEN_INVALID` | `401` | Refresh Token 无效或已过期 |
| `20003` | `FORBIDDEN` | `403` | 角色权限不足或尝试越权访问他人数据 |
| `20004` | `INVALID_CREDENTIALS` | `400` | 用户名/手机号或密码错误 |
| `20005` | `ACCOUNT_LOCKED` | `423` | 连续密码错误 5 次，账号临时锁定 10 分钟 |
| `20006` | `ACCOUNT_DISABLED` | `403` | 账号已被管理员禁用 |
| `20007` | `USER_ALREADY_EXISTS` | `409` | 用户名或手机号已被注册 |
| `30001` | `PET_LIMIT_EXCEEDED` | `400` | 单个宠物主最多维护 20 只宠物 |
| `30002` | `PET_HAS_ACTIVE_APPOINTMENT` | `409` | 该宠物存在未完成预约，无法删除 |
| `40001` | `SERVICE_UNAVAILABLE` | `400` | 服务已下架或不支持该宠物体型/毛长定价 |
| `40002` | `INVALID_APPOINTMENT_DATE` | `400` | 仅可预约今日（提前≥30分钟）至未来 14 天内时段 |
| `40901` | `APPT_SLOT_CONFLICT` | `409` | 所选洗护师时间槽已被抢占或排班已满 |
| `40902` | `PET_TIME_CONFLICT` | `409` | 该宠物在所选时间段内已有其他有效预约 |
| `40903` | `APPT_INVALID_TRANSITION` | `409` | 当前订单状态/阶段不允许执行该流转操作 |
| `40904` | `APPT_SELF_MODIFY_FORBIDDEN` | `400` | 距预约开始不足 2 小时或已超最大改期次数（2次） |
| `40905` | `VERIFY_CODE_MISMATCH` | `400` | 到店核销码错误 |
| `40906` | `SCHEDULE_HAS_ACTIVE_ORDERS` | `409` | 该排班存在有效预约，请先改派后再修改/停班 |
| `50001` | `CHECKUP_ALERT_UNCONFIRMED` | `400` | 必须勾选确认宠物健康禁忌后方可提交初检或开始洗护 |
| `50002` | `CHECKUP_UNSUITABLE_FOR_WASH` | `409` | 初检判定不适宜洗护，禁止推进至洗护阶段 |
| `50003` | `HEALTH_RECORD_READONLY` | `403` | 洗护初检自动同步的健康记录不允许宠物主删除或修改 |
| `50004` | `REVIEW_ALREADY_SUBMITTED` | `409` | 该订单已完成评价，不可重复提交 |
| `60001` | `FILE_TYPE_NOT_ALLOWED` | `400` | 仅支持 JPG/JPEG/PNG/WEBP 格式图片 |
| `60002` | `FILE_SIZE_EXCEEDED` | `400` | 单张图片大小不能超过 5MB |
| `99999` | `INTERNAL_ERROR` | `500` | 服务器内部异常 |

### 4.3 认证与 RBAC 鉴权机制

1. **JWT 载荷设计**：使用 HMAC-SHA256（`HS256`）签名，Payload 仅包含 `sub`（`userId`）、`username`、`role`、`tokenType`（`ACCESS` / `REFRESH`）、`iat`、`exp`，不含敏感信息。
2. **双令牌策略**：
   - `accessToken`：TTL `7200s`（2 小时），通过请求头 `Authorization: Bearer <token>` 传递；
   - `refreshToken`：TTL `604800s`（7 天），仅用于调用 `POST /api/v1/auth/refresh` 换取新令牌对（换取时复查数据库 `sys_user.status == 1`）。
3. **两层防越权校验**：
   - **粗粒度角色控制**：Controller 方法标注 `@PreAuthorize("hasRole('ADMIN')")`、`@PreAuthorize("hasAnyRole('GROOMER','ADMIN')")` 等；
   - **细粒度数据归属校验**：Service 层对任何资源按 `id` 操作前，必须校验 `ownerId == currentUser.getId()`（对 `OWNER`）或 `groomerId == currentGroomer.getId()`（对 `GROOMER`），否则抛出 `BusinessException(ErrorCode.FORBIDDEN)`。

### 4.4 完整 API 端点清单

#### A. 系统健康、公开信息与认证模块
| Method | Path | 角色权限 | 说明 |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/health` | 公开 | Docker 健康检查接口（校验 DB 连通性） |
| `GET` | `/api/v1/public/home` | 公开 | 首页聚合数据（轮播图、公告、推荐服务、明星洗护师） |
| `GET` | `/api/v1/public/services` | 公开 | 浏览上架服务分类与服务列表（支持物种/分类筛选） |
| `GET` | `/api/v1/public/services/{id}` | 公开 | 服务详情、阶梯价格表与最新公开评价 |
| `GET` | `/api/v1/public/groomers` | 公开 | 可预约洗护师公开名录 |
| `GET` | `/api/v1/public/reviews` | 公开 | 门店评价广场分页列表（支持按星级/洗护师/仅看晒图筛选） |
| `POST` | `/api/v1/auth/register` | 公开 | 宠物主自助注册 |
| `POST` | `/api/v1/auth/login` | 公开 | 统一登录（用户名或手机号） |
| `POST` | `/api/v1/auth/refresh` | 公开 | 刷新 Access Token |
| `GET` | `/api/v1/users/me` | 已登录 | 获取当前登录用户信息（含洗护师档案摘要） |
| `PUT` | `/api/v1/users/me` | 已登录 | 更新个人昵称与头像 |
| `PUT` | `/api/v1/users/me/password` | 已登录 | 修改登录密码 |
| `POST` | `/api/v1/files/upload` | 已登录 | 通用图片上传（`multipart/form-data`，`bizType` 参数） |

#### B. 宠物档案与健康禁忌模块
| Method | Path | 角色权限 | 说明 |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/pets` | `OWNER` | 查询本人名下宠物列表（附带禁忌标签与未处理提醒数） |
| `POST` | `/api/v1/pets` | `OWNER` | 新增宠物档案（自动写入初始体重记录） |
| `GET` | `/api/v1/pets/{petId}` | `OWNER` / `GROOMER`(关联) / `ADMIN` | 宠物综合详情（基础资料 + 禁忌标签 + 健康摘要） |
| `PUT` | `/api/v1/pets/{petId}` | `OWNER`(本人) / `ADMIN` | 编辑宠物基础信息 |
| `DELETE` | `/api/v1/pets/{petId}` | `OWNER`(本人) | 软删除宠物（校验无活跃预约） |
| `POST` | `/api/v1/pets/{petId}/alert-tags` | `OWNER`(本人) / `ADMIN` | 新增宠物禁忌/警示标签 |
| `DELETE` | `/api/v1/pets/{petId}/alert-tags/{tagId}` | `OWNER`(本人) / `ADMIN` | 删除禁忌标签 |

#### C. 在线预约、支付、评价模块（宠物主端）
| Method | Path | 角色权限 | 说明 |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/appointments/quote` | `OWNER` | 根据 `petId` + `packageId` + `addonIds` 实时算价与总耗时 |
| `GET` | `/api/v1/appointments/available-slots` | `OWNER` | 查询指定日期、宠物规格、预计耗时下各洗护师可用时间槽 |
| `POST` | `/api/v1/appointments` | `OWNER` | 提交洗护预约单（加锁防并发，生成 `PENDING_PAY`） |
| `GET` | `/api/v1/appointments` | `OWNER` | 分页查询本人预约订单列表 |
| `GET` | `/api/v1/appointments/{id}` | `OWNER`(本人) / `GROOMER`(本单) / `ADMIN` | 预约订单详情（含项目快照、进度日志、初检结果、评价） |
| `POST` | `/api/v1/appointments/{id}/mock-pay` | `OWNER`(本人) | 模拟支付成功（流转至 `CONFIRMED`，签发 6 位核销码） |
| `PUT` | `/api/v1/appointments/{id}/reschedule` | `OWNER`(本人) | 自助改期（距开场 ≥ 2h 且次数 < 2） |
| `POST` | `/api/v1/appointments/{id}/cancel` | `OWNER`(本人) | 自助取消（`PENDING_PAY` 或 `CONFIRMED` 距开场 ≥ 2h 自动退款） |
| `POST` | `/api/v1/appointments/{id}/cancel-request` | `OWNER`(本人) | 临期（< 2h）提交门店人工退单申请 |
| `POST` | `/api/v1/appointments/{id}/review` | `OWNER`(本人) | 对已完成订单提交服务评分与图文评价 |

#### D. 洗护师工作台模块
| Method | Path | 角色权限 | 说明 |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/groomer/dashboard` | `GROOMER` | 洗护师当日工作台统计与待洗护队列 |
| `GET` | `/api/v1/groomer/schedules` | `GROOMER` | 查询本人排班日历（按起止日期） |
| `GET` | `/api/v1/groomer/appointments` | `GROOMER` | 查询指派给本人的预约订单列表（今日/历史） |
| `POST` | `/api/v1/groomer/appointments/{id}/check-in` | `GROOMER`(本单) | 核销到店（校验核销码，`CONFIRMED -> IN_SERVICE / CHECKED_IN`） |
| `POST` | `/api/v1/groomer/appointments/{id}/start-checkup` | `GROOMER`(本单) | 进入健康初检阶段（`CHECKED_IN -> PRE_CHECK`） |
| `POST` | `/api/v1/groomer/appointments/{id}/checkup` | `GROOMER`(本单) | 提交健康初检（强制禁忌确认 + 同步健康档案 + 推进至 `WASHING` 或发起中止） |
| `POST` | `/api/v1/groomer/appointments/{id}/stage` | `GROOMER`(本单) | 推进后续洗护阶段（`WASHING -> GROOMING -> READY_PICKUP -> FINISHED`，附带护理建议） |
| `POST` | `/api/v1/groomer/appointments/{id}/no-show` | `GROOMER`(本单) / `ADMIN` | 标记超 30 分钟未到店爽约（`CONFIRMED -> NO_SHOW`） |

#### E. 宠物健康档案、到期提醒与站内通知模块
| Method | Path | 角色权限 | 说明 |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/pets/{petId}/health-timeline` | `OWNER`(本人) / `GROOMER`(关联) / `ADMIN` | 分页/按类型筛选宠物健康记录时间轴 |
| `GET` | `/api/v1/pets/{petId}/weight-trend` | `OWNER`(本人) / `GROOMER`(关联) / `ADMIN` | 宠物历史体重折线图序列数据 |
| `POST` | `/api/v1/pets/{petId}/health-records` | `OWNER`(本人) / `ADMIN` | 新增健康记录（疫苗/驱虫/体检/体重，自动联动提醒任务） |
| `PUT` | `/api/v1/pets/{petId}/health-records/{recordId}` | `OWNER`(本人非初检) / `ADMIN` | 修改健康记录 |
| `DELETE` | `/api/v1/pets/{petId}/health-records/{recordId}` | `OWNER`(本人非初检) / `ADMIN` | 删除健康记录 |
| `GET` | `/api/v1/reminder-rules/active` | 已登录 | 获取启用的疫苗/驱虫周期参考模板 |
| `GET` | `/api/v1/reminders` | `OWNER` | 查询本人名下宠物的健康到期提醒列表（支持按状态/宠物筛选） |
| `PUT` | `/api/v1/reminders/{id}/status` | `OWNER`(本人) | 手动将提醒置为 `DONE` 或 `IGNORED` |
| `GET` | `/api/v1/notifications` | 已登录 | 分页查询个人站内通知及未读总数 |
| `PUT` | `/api/v1/notifications/{id}/read` | 已登录 | 标记单条通知已读 |
| `PUT` | `/api/v1/notifications/read-all` | 已登录 | 一键全部标为已读 |

#### F. 管理员后台模块（全部要求 `@PreAuthorize("hasRole('ADMIN')")`）
| Method | Path | 说明 |
| :--- | :--- | :--- |
| `GET` | `/api/v1/admin/dashboard/overview` | 经营与健康预警总览看板（KPI + 趋势 + Top项目 + 洗护师负荷 + 异常待跟进） |
| `GET/POST/PUT/DELETE` | `/api/v1/admin/service-categories` | 服务分类 CRUD |
| `GET/POST/PUT/DELETE` | `/api/v1/admin/services` | 服务项目 CRUD 与上下架 |
| `GET/PUT` | `/api/v1/admin/services/{id}/pricings` | 查询与批量保存服务阶梯定价矩阵 |
| `GET/POST/PUT` | `/api/v1/admin/groomers` | 洗护师账号与档案管理 |
| `GET/POST/PUT` | `/api/v1/admin/schedules` | 排班周视图查询、单日修改与批量排班生成（`POST /batch`） |
| `GET` | `/api/v1/admin/appointments` | 全店预约订单多条件检索 |
| `PUT` | `/api/v1/admin/appointments/{id}/reassign` | 改派洗护师（校验目标时段冲突） |
| `POST` | `/api/v1/admin/appointments/{id}/cancel-audit` | 审批临期退单或初检中止申请（通过则取消并模拟退款） |
| `GET` | `/api/v1/admin/pets` | 全平台宠物档案总览检索 |
| `GET` | `/api/v1/admin/checkups/abnormal` | 初检健康异常预警台账 |
| `PUT` | `/api/v1/admin/checkups/{id}/follow-up` | 登记健康异常回访跟进结果 |
| `GET/POST/PUT/DELETE` | `/api/v1/admin/reminder-rules` | 疫苗/驱虫标准提醒周期模板管理 |
| `GET/PUT` | `/api/v1/admin/reviews` | 全店评价检索、官方回复（`/{id}/reply`）与显隐切换（`/{id}/visibility`） |
| `GET/POST/PUT/DELETE` | `/api/v1/admin/banners-notices` | 首页轮播图与门店公告管理 |
| `GET/PUT` | `/api/v1/admin/users` | 用户列表检索、启停账号（`/{id}/status`）、重置密码（`/{id}/reset-password`） |
| `GET` | `/api/v1/admin/operation-logs` | 操作审计日志分页检索 |

### 4.5 核心接口 Request / Response JSON 示例

#### 示例 1：查询可用时段 `GET /api/v1/appointments/available-slots?date=2026-12-01&petId=101&durationMinutes=90`
```json
{
  "code": 0,
  "message": "OK",
  "data": {
    "date": "2026-12-01",
    "requiredSlots": 3,
    "groomers": [
      {
        "groomerId": 1,
        "scheduleId": 205,
        "nickname": "林小暖",
        "title": "首席犬猫美容师",
        "avatarUrl": "/uploads/avatar/groomer-lin.jpg",
        "avgRating": 4.95,
        "remainingOrders": 4,
        "slots": [
          { "startTime": "09:00", "endTime": "10:30", "available": true, "reason": null },
          { "startTime": "09:30", "endTime": "11:00", "available": true, "reason": null },
          { "startTime": "10:00", "endTime": "11:30", "available": false, "reason": "时段已预约" },
          { "startTime": "11:00", "endTime": "12:30", "available": false, "reason": "跨越午休时段" },
          { "startTime": "13:00", "endTime": "14:30", "available": true, "reason": null }
        ]
      }
    ]
  },
  "timestamp": "2026-11-30 14:20:00"
}
```

#### 示例 2：提交预约 `POST /api/v1/appointments`
**Request**:
```json
{
  "petId": 101,
  "groomerId": 1,
  "appointmentDate": "2026-12-01",
  "startTime": "13:00",
  "packageServiceId": 1,
  "addonServiceIds": [5, 7],
  "ownerRemark": "糯米怕大风，麻烦吹干时开轻柔档"
}
```
**Response**:
```json
{
  "code": 0,
  "message": "OK",
  "data": {
    "id": 1008,
    "orderNo": "PC2026113014250008",
    "status": "PENDING_PAY",
    "payStatus": "UNPAID",
    "appointmentDate": "2026-12-01",
    "startTime": "13:00",
    "endTime": "14:30",
    "totalDurationMinutes": 80,
    "totalAmount": 168.00,
    "expireAt": "2026-11-30 14:40:00",
    "alertTagsSnapshot": [
      { "tagName": "吹风应激", "severity": "HIGH", "description": "高风速易紧张，需低噪烘干" },
      { "tagName": "耳道易发炎", "severity": "MEDIUM", "description": "洗浴注意耳道防水" }
    ]
  },
  "timestamp": "2026-11-30 14:25:00"
}
```

#### 示例 3：提交洗护前健康初检 `POST /api/v1/groomer/appointments/1008/checkup`
**Request**:
```json
{
  "alertConfirmed": true,
  "skinStatus": "REDNESS",
  "earStatus": "DIRTY",
  "coatStatus": "SLIGHT_MAT",
  "moodStatus": "NERVOUS",
  "weightKg": 4.6,
  "suitableForGrooming": true,
  "findings": "左耳耳廓轻度泛红，耳道污垢较多，已使用温和舒缓洁耳液",
  "photoUrls": ["/uploads/checkup/2026/12/a1b2c3d4.jpg"]
}
```
**Response**:
```json
{
  "code": 0,
  "message": "OK",
  "data": {
    "checkupId": 502,
    "appointmentId": 1008,
    "hasAbnormality": true,
    "syncedHealthRecordId": 884,
    "syncedWeightRecordId": 885,
    "nextServiceStage": "WASHING",
    "alertDispatched": true
  },
  "timestamp": "2026-12-01 13:08:12"
}
```

#### 示例 4：健康时间轴与体重趋势
- `GET /api/v1/pets/101/health-timeline?page=1&size=10` 响应：
```json
{
  "code": 0,
  "message": "OK",
  "data": {
    "records": [
      {
        "id": 884,
        "petId": 101,
        "recordType": "GROOMING_CHECK",
        "title": "门店洗护健康初检",
        "recordDate": "2026-12-01",
        "nextDueDate": null,
        "institution": "宠悦家 PetCare Studio",
        "isAbnormal": true,
        "details": "皮肤：泛红；耳道：污垢偏多；毛发：轻微打结；情绪：紧张。备注：左耳耳廓轻度泛红，已温和洁耳。",
        "attachmentUrls": ["/uploads/checkup/2026/12/a1b2c3d4.jpg"],
        "sourceCheckupId": 502,
        "createdRole": "GROOMER",
        "readonlyForOwner": true
      },
      {
        "id": 860,
        "petId": 101,
        "recordType": "DEWORM_EXTERNAL",
        "title": "大宠爱体外驱虫",
        "recordDate": "2026-11-05",
        "nextDueDate": "2026-12-05",
        "institution": "居家执行",
        "productOrDrug": "大宠爱滴剂（2.6-5kg）",
        "isAbnormal": false,
        "attachmentUrls": [],
        "sourceCheckupId": null,
        "createdRole": "OWNER",
        "readonlyForOwner": false
      }
    ],
    "total": 12,
    "page": 1,
    "size": 10,
    "pages": 2
  },
  "timestamp": "2026-12-01 15:00:00"
}
```
- `GET /api/v1/pets/101/weight-trend` 响应：
```json
{
  "code": 0,
  "message": "OK",
  "data": {
    "petId": 101,
    "petName": "糯米",
    "latestWeightKg": 4.6,
    "points": [
      { "recordId": 801, "date": "2026-07-10", "weightKg": 4.1, "source": "OWNER" },
      { "recordId": 830, "date": "2026-09-15", "weightKg": 4.4, "source": "OWNER" },
      { "recordId": 885, "date": "2026-12-01", "weightKg": 4.6, "source": "GROOMER" }
    ]
  },
  "timestamp": "2026-12-01 15:00:00"
}
```

---

## 5. 核心技术难点与实现方案

### 5.1 预约时段计算算法与并发防超卖（MySQL 行锁）

#### 1. 30 分钟网格时段可用性算法
给定 `appointmentDate`、`pet`（物种/体型/毛长）、预计总耗时 `totalMinutes`：
1. 计算需连续占用的时间槽数：`requiredSlots = (int) Math.ceil(totalMinutes / 30.0)`，单笔预约实际占位时长 `occupiedMinutes = requiredSlots * 30`；
2. 过滤当日 `groomer_schedule.status == 'WORKING'` 且 `groomer_profile.specialty_species IN (pet.species, 'ALL')` 的洗护师；
3. 拉取这些洗护师当日状态在 `('PENDING_PAY', 'CONFIRMED', 'IN_SERVICE')` 的全部有效预约单（且若 `status == 'PENDING_PAY'` 仅统计 `expire_at > NOW()` 的未过期订单）；
4. 若某洗护师当日有效单数 `>= schedule.max_orders`，其全部时段标记 `available = false, reason = "当日预约已满"`；
5. 否则按 30 分钟步长枚举起点 `slotStart` 从 `schedule.start_time` 到 `schedule.end_time - occupiedMinutes`，记 `slotEnd = slotStart + occupiedMinutes`：
   - 若为当天且 `slotStart < NOW() + 30min`，跳过或标记「距开场不足 30 分钟」；
   - 若 `[slotStart, slotEnd)` 与午休 `[break_start_time, break_end_time)` 存在交集（`slotStart < breakEnd && slotEnd > breakStart`），标记不可用（原因「跨越午休时段」）；
   - 若 `[slotStart, slotEnd)` 与该洗护师任一有效订单存在区间交集（`slotStart < existing.endTime && slotEnd > existing.startTime`），标记不可用（原因「时段已预约」）；
   - 否则标记 `available = true`。

#### 2. 并发提交防超卖与防同宠冲突（ACID 事务）
在 `AppointmentServiceImpl#createAppointment` 方法上启用 `@Transactional(rollbackFor = Exception.class)`：
1. **锁排班锚点行**：执行 MyBatis XML 语句：
   ```sql
   SELECT * FROM groomer_schedule
   WHERE groomer_id = #{groomerId} AND work_date = #{appointmentDate} AND deleted = 0
   FOR UPDATE
   ```
   因为 `(groomer_id, work_date)` 具有唯一索引，MySQL InnoDB 仅对该洗护师当日这一行加排他记录锁（不锁表，高并发低竞争）。
2. **二次精确校验**：持锁期间校验：
   - 排班状态必须为 `WORKING`，且 `slotStart` / `slotEnd` 位于工作时间内且不与午休重叠；
   - 当日有效预约单数量 `< max_orders`；
   - 洗护师重叠区间检查：`COUNT(*) WHERE groomer_id = ? AND appointment_date = ? AND status IN ('PENDING_PAY','CONFIRMED','IN_SERVICE') AND start_time < #{endTime} AND end_time > #{startTime}` 必须为 `0`，否则抛 `APPT_SLOT_CONFLICT` (`40901`)；
   - 同宠重叠区间检查：`SELECT id FROM pet WHERE id = #{petId} FOR UPDATE` 后校验同一宠物在重叠时间段无有效订单，否则抛 `PET_TIME_CONFLICT` (`40902`)。
3. **写入订单与快照**：插入 `appointment`（`expire_at = NOW() + 15min`）、批量插入 `appointment_item`、写入首条 `appointment_stage_log`，提交事务释放行锁。
4. **改期与改派死锁预防**：自助改期（`reschedule`）与管理员改派（`reassign`）涉及原排班与目标排班两行时，统一按 `groomer_schedule.id ASC` 顺序执行 `SELECT ... FOR UPDATE`，杜绝交叉加锁死锁。

#### 3. 预约超时自动释放与爽约扫描
- `AppointmentTimeoutScheduler` 每 60 秒执行一次：
  - 将 `status = 'PENDING_PAY' AND expire_at <= NOW()` 的订单批量更新为 `CANCELLED`（`cancel_reason = '超时未支付系统自动取消'`），写入流转日志并立即释放时间槽；
  - 可选扫描 `status = 'CONFIRMED'` 且 `TIMESTAMP(appointment_date, start_time) < NOW() - INTERVAL 30 MINUTE` 的订单，标记爽约或推送提醒给洗护师确认。

### 5.2 洗护初检与健康档案事务联动

在 `GroomingCheckupServiceImpl#submitCheckup`（`@Transactional(rollbackFor = Exception.class)`）中严格按以下原子步骤执行：
1. 校验订单归属当前洗护师且处于 `status = 'IN_SERVICE' AND service_stage = 'PRE_CHECK'`；
2. 强校验 `dto.getAlertConfirmed() == Boolean.TRUE`，否则抛出 `CHECKUP_ALERT_UNCONFIRMED` (`50001`)；
3. 自动判定 `hasAbnormality`：当 `skinStatus != NORMAL || earStatus != NORMAL || coatStatus != NORMAL || moodStatus != CALM` 时置为 `true`；若 `hasAbnormality == true`，设定 `followUpStatus = 'PENDING'`；
4. 持久化 `grooming_checkup`；
5. **同步写入健康档案**：构造摘要文本写入 `health_record`（`record_type = 'GROOMING_CHECK'`、`source_checkup_id = checkup.id`、`is_abnormal = hasAbnormality`、`attachment_urls = photoUrls`、`created_role = 'GROOMER'`）；
6. **同步体重（条件触发）**：若 `dto.getWeightKg() != null`，同步插入 `health_record`（`record_type = 'WEIGHT'`）并更新 `pet.weight_kg`；
7. **驱动订单流转**：
   - 若 `suitableForGrooming == true`：推进 `appointment.service_stage` 从 `PRE_CHECK -> WASHING`，写日志；
   - 若 `suitableForGrooming == false`：保持 `PRE_CHECK`，将 `appointment.cancel_request_status = 'PENDING'`、`cancel_reason = '初检评估不适宜洗护：' + findings`，等待管理员审批退款；
8. **发送预警通知**：若 `hasAbnormality == true` 或 `suitableForGrooming == false`，向宠物主及全部启用状态的管理员写入 `sys_notification`（`category = 'HEALTH_ALERT'`）。

### 5.3 健康到期智能提醒调度与幂等去重

1. **自动建提醒**：新增 `VACCINE` / `DEWORM_INTERNAL` / `DEWORM_EXTERNAL` / `CHECKUP` 健康记录时：
   - 若入参指定 `ruleId` 且未手填 `nextDueDate`，自动按 `recordDate.plusDays(rule.intervalDays)` 计算；
   - 将该宠物同类型此前处于 `UPCOMING`/`DUE_SOON`/`OVERDUE` 的旧提醒自动关闭为 `DONE`；
   - 若最终存在 `nextDueDate`，写入新的 `health_reminder`，并根据与今日天差立即赋予初始状态。
2. **定时扫描与补偿**：`HealthReminderScheduler` 配置 `@Scheduled(cron = "0 0 8 * * ?")`（每日 08:00）且监听 `ApplicationReadyEvent` 启动时执行一次补偿扫描：
   - 查询所有 `status IN ('UPCOMING', 'DUE_SOON', 'OVERDUE')` 且未删除的提醒；
   - 计算 `long diffDays = ChronoUnit.DAYS.between(LocalDate.now(), reminder.getDueDate())`；
   - 若 `diffDays < 0` → `OVERDUE`；若 `0 <= diffDays <= reminder.getAdvanceDays()` → `DUE_SOON`；
   - 针对进入 `DUE_SOON` 或 `OVERDUE` 的提醒，生成唯一幂等键：
     - `DUE_SOON` 阶段：`REMINDER:{reminderId}:DUE_SOON:{dueDate}`（同一次临期窗口内仅发 1 次）
     - `OVERDUE` 阶段：`REMINDER:{reminderId}:OVERDUE:{yyyy-MM-dd}`（逾期当日触发，后续按每周一次 `yyyy-Www` 去重，避免刷屏）
   - 利用 `sys_notification.uk_dedupe_key` 唯一约束配合 `INSERT IGNORE` 保证集群/重启场景下绝不重复生成通知。

### 5.4 文件上传安全与持久化方案

- **接口**：`POST /api/v1/files/upload`（`multipart/form-data`，参数 `file` 与 `bizType` 白名单：`avatar`/`pet`/`service`/`checkup`/`health`/`review`/`banner`）；
- **三重安全校验**：
  1. 大小校验：`file.getSize() <= 5 * 1024 * 1024`（同时在 Spring `multipart` 与 Nginx `client_max_body_size 10m` 层兜底）；
  2. 扩展名与 MIME 白名单：仅放行 `jpg`/`jpeg`/`png`/`webp`；
  3. **文件头魔数校验**：读取前 12 字节核验 JPEG (`FF D8 FF`)、PNG (`89 50 4E 47`)、WEBP (`RIFF....WEBP`)，拒绝伪造后缀的脚本文件；
- **存储与访问**：强制重命名为 `UUID.randomUUID() + "." + safeExt`，按目录 `${app.upload.base-dir}/{bizType}/{yyyy}/{MM}/{uuid}.{ext}` 落盘（容器内 `/app/uploads/...`），数据库仅保存相对 URL `/uploads/{bizType}/{yyyy}/{MM}/{uuid}.{ext}`，经由 Nginx 静态挂载只读返回。

### 5.5 全局异常处理与操作审计 AOP

- `@RestControllerAdvice` 统一捕获：`BusinessException`、`MethodArgumentNotValidException`（聚合字段校验消息）、`AccessDeniedException`（403）、`MaxUploadSizeExceededException`（`60002`）与兜底 `Exception`（记录错误日志，仅返回通用 `99999` 提示，不泄漏堆栈）。
- 自定义注解 `@AuditLog(module = "APPOINTMENT", action = "改派洗护师")`，由 `OperationLogAspect` 环绕拦截管理员及关键写操作，脱敏密码等字段后异步/同步落盘至 `sys_operation_log`。

---

## 6. 前端工程规格

### 6.1 路由架构与 RBAC 导航守卫

- **公开路由**：`/login`、`/register`、`/home`、`/services`、`/services/:id`、`/reviews`、`/403`、`/404`；
- **宠物主路由（`meta: { requiresAuth: true, roles: ['OWNER'] }`）**：
  - `/booking`（在线预约）、`/pets`（我的宠物）、`/pets/:id`（宠物档案与健康中心）、`/appointments`（我的预约）、`/appointments/:id`（预约详情与支付）、`/reminders`（健康提醒中心）、`/profile`（个人设置）；
- **洗护师路由（`meta: { requiresAuth: true, roles: ['GROOMER'] }`）**：
  - `/groomer/workbench`（今日工作台与待洗护队列）、`/groomer/schedules`（我的排班）、`/groomer/history`（历史服务记录）；
- **管理员路由（`meta: { requiresAuth: true, roles: ['ADMIN'] }`）**：
  - `/admin/dashboard`、`/admin/services`、`/admin/groomers`、`/admin/schedules`、`/admin/appointments`、`/admin/pets`、`/admin/checkups`、`/admin/reminder-rules`、`/admin/reviews`、`/admin/content`、`/admin/users`、`/admin/logs`。
- **全局前置守卫 (`router.beforeEach`)**：未登录访问受保护页 → 重定向 `/login?redirect=...`；已登录但未拉取用户信息 → 调用 `authStore.fetchMe()`；角色不匹配 `meta.roles` → 跳转 `/403`。

### 6.2 Pinia 状态管理划分
- `useAuthStore`：`accessToken`、`refreshToken`、`userInfo`、`login()`、`logout()`、`refresh()`、`hasRole()`（Token 持久化于 `localStorage`）；
- `useNotificationStore`：`unreadCount`、`recentList`、`fetchUnreadCount()`、`markRead()`（登录后与关键操作后刷新）；
- `useBookingStore`：缓存预约流程中的 `selectedPet`、`selectedPackage`、`selectedAddons`、`selectedDate`、`selectedGroomer`、`selectedSlot` 及实时报价，刷新或提交后重置；
- `useAppStore`：侧边栏折叠状态、移动端抽屉状态。

### 6.3 Axios 拦截与无感 Token 刷新
- 请求拦截器自动注入 `Authorization: Bearer <accessToken>`；
- 响应拦截器遇到 HTTP `401` 且存在 `refreshToken` 时，启用单飞锁（`isRefreshing` + 等待队列 `pendingQueue`）仅发起 1 次 `/api/v1/auth/refresh`，刷新成功后自动重放挂起请求；若刷新失败则清空会话并跳转 `/login`；
- 业务错误（`code !== 0`）统一通过 Naive UI `discreteApi.message.error(res.message)` 友好提示（支持单请求通过 `silentError: true` 关闭默认提示）。

### 6.4 Naive UI 主题定制配置（`src/theme/themeOverrides.ts`）

```ts
import type { GlobalThemeOverrides } from 'naive-ui'

export const petCareThemeOverrides: GlobalThemeOverrides = {
  common: {
    primaryColor: '#2A9D8F',
    primaryColorHover: '#21867A',
    primaryColorPressed: '#1A6E64',
    primaryColorSuppl: '#38B2A3',
    infoColor: '#3B82F6',
    successColor: '#10B981',
    warningColor: '#F59E0B',
    errorColor: '#E76F51',
    bodyColor: '#FAF9F6',
    cardColor: '#FFFFFF',
    borderColor: '#EFECE6',
    textColorBase: '#1F2937',
    textColor2: '#4B5563',
    textColor3: '#9CA3AF',
    borderRadius: '12px',
    borderRadiusSmall: '8px',
    fontFamily: 'Inter, "PingFang SC", "Hiragino Sans GB", "Microsoft YaHei", sans-serif'
  },
  Card: {
    borderRadius: '16px',
    borderColor: '#EFECE6',
    paddingMedium: '20px 24px'
  },
  Button: {
    borderRadiusMedium: '10px',
    fontWeightStrong: '600'
  },
  Tag: {
    borderRadius: '9999px'
  }
}
```

### 6.5 核心可复用业务组件规划
| 组件名 | 职责描述 |
| :--- | :--- |
| `PetAlertBadges.vue` | 根据 `severity`（`HIGH`/`MEDIUM`/`LOW`）渲染分级禁忌胶囊，高危自动置顶并附带悬浮详细说明 |
| `SlotPickerGrid.vue` | 30 分钟时段网格选择器，支持展示「可预约 / 已约满 / 午休 / 已选中」状态与连续槽位高亮 |
| `CheckupDrawer.vue` | 洗护师初检抽屉，含顶部置顶禁忌强制确认区、4 维状态芯片组、体重输入、图片上传与双分流提交 |
| `WeightTrendChart.vue` | 封装 ECharts 平滑折线图，自动响应式 Resize，展示体重变化与数据源（主人记录 / 门店初检） |
| `AppointmentStepper.vue` | 订单服务进度 6 阶段步骤条，同步嵌入时间戳与操作备注 |
| `ImageUploader.vue` | 对接 `/api/v1/files/upload` 的多图上传组件，前置校验格式与 5MB 上限，支持预览与删除 |

---

## 7. 原生 Docker 容器化部署方案

### 7.1 后端多阶段构建（`backend/Dockerfile`）

```dockerfile
# Stage 1: Maven Build
FROM maven:3.9.9-eclipse-temurin-17 AS builder
WORKDIR /build
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -DskipTests clean package

# Stage 2: Runtime
FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
RUN apt-get update && apt-get install -y --no-install-recommends curl tzdata \
    && ln -snf /usr/share/zoneinfo/Asia/Shanghai /etc/localtime \
    && echo "Asia/Shanghai" > /etc/timezone \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd -r petcare && useradd -r -g petcare petcare \
    && mkdir -p /app/uploads && chown -R petcare:petcare /app

COPY --from=builder /build/target/*.jar /app/app.jar
USER petcare
EXPOSE 8080
ENV JAVA_OPTS="-Xms256m -Xmx512m -Duser.timezone=Asia/Shanghai"
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/app.jar"]
```

### 7.2 前端多阶段构建（`frontend/Dockerfile`）

```dockerfile
# Stage 1: Vite Production Build
FROM node:20.18-alpine AS builder
WORKDIR /app
RUN npm install -g pnpm@9.12.3
COPY package.json pnpm-lock.yaml ./
RUN pnpm install --frozen-lockfile
COPY . .
RUN pnpm type-check && pnpm build

# Stage 2: Nginx Static Serving & Reverse Proxy
FROM nginx:1.27-alpine
RUN apk add --no-cache tzdata wget \
    && cp /usr/share/zoneinfo/Asia/Shanghai /etc/localtime \
    && echo "Asia/Shanghai" > /etc/timezone \
    && rm -rf /usr/share/nginx/html/*
COPY --from=builder /app/dist /usr/share/nginx/html
EXPOSE 80
CMD ["nginx", "-g", "daemon off;"]
```

### 7.3 Nginx 反向代理配置（`docker/nginx/default.conf`）

```nginx
server {
    listen 80;
    server_name _;

    charset utf-8;
    client_max_body_size 10m;

    gzip on;
    gzip_min_length 1024;
    gzip_types text/plain text/css application/json application/javascript text/xml image/svg+xml;

    # 容器健康检查端点
    location = /healthz {
        access_log off;
        return 200 "ok\n";
    }

    # 后端 REST API 反向代理
    location /api/ {
        proxy_pass http://petcare-backend:8080/api/;
        proxy_http_version 1.1;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        proxy_connect_timeout 10s;
        proxy_read_timeout 60s;
    }

    # Knife4j 接口文档代理（生产可通过环境变量或配置关闭）
    location ~ ^/(doc\.html|v3/api-docs|webjars/) {
        proxy_pass http://petcare-backend:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
    }

    # 上传图片静态资源映射（共享只读数据卷）
    location /uploads/ {
        alias /usr/share/nginx/uploads/;
        expires 30d;
        add_header Cache-Control "public, immutable";
        add_header X-Content-Type-Options "nosniff";
        autoindex off;
    }

    # Vue 3 SPA History 模式路由回退
    location / {
        root /usr/share/nginx/html;
        index index.html;
        try_files $uri $uri/ /index.html;
    }
}
```

### 7.4 MySQL 容器配置（`docker/mysql/conf/my.cnf`）

```ini
[mysqld]
character-set-server = utf8mb4
collation-server = utf8mb4_unicode_ci
default-time-zone = '+08:00'
sql_mode = STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION

[client]
default-character-set = utf8mb4
```

### 7.5 容器编排文件（`docker-compose.yml`）

```yaml
services:
  petcare-mysql:
    image: mysql:8.0.39
    container_name: petcare-mysql
    restart: unless-stopped
    command:
      - --character-set-server=utf8mb4
      - --collation-server=utf8mb4_unicode_ci
      - --default-time-zone=+08:00
      - --sql-mode=STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION
    environment:
      TZ: Asia/Shanghai
      MYSQL_ROOT_PASSWORD: ${MYSQL_ROOT_PASSWORD}
      MYSQL_DATABASE: ${MYSQL_DATABASE}
      MYSQL_USER: ${MYSQL_USER}
      MYSQL_PASSWORD: ${MYSQL_PASSWORD}
    volumes:
      - mysql_data:/var/lib/mysql
      - ./docker/mysql/init:/docker-entrypoint-initdb.d:ro
    ports:
      - "${MYSQL_EXPOSE_PORT:-3306}:3306"
    healthcheck:
      test: ["CMD-SHELL", "mysqladmin ping -h 127.0.0.1 -u$$MYSQL_USER -p$$MYSQL_PASSWORD --silent"]
      interval: 10s
      timeout: 5s
      retries: 10
      start_period: 25s
    networks:
      - petcare-net

  petcare-backend:
    build:
      context: ./backend
      dockerfile: Dockerfile
    container_name: petcare-backend
    restart: unless-stopped
    depends_on:
      petcare-mysql:
        condition: service_healthy
    environment:
      TZ: Asia/Shanghai
      SPRING_PROFILES_ACTIVE: ${SPRING_PROFILES_ACTIVE:-docker}
      DB_HOST: petcare-mysql
      DB_PORT: 3306
      DB_NAME: ${MYSQL_DATABASE}
      DB_USER: ${MYSQL_USER}
      DB_PASSWORD: ${MYSQL_PASSWORD}
      JWT_SECRET: ${JWT_SECRET}
      JWT_ACCESS_EXPIRE_SECONDS: ${JWT_ACCESS_EXPIRE_SECONDS:-7200}
      JWT_REFRESH_EXPIRE_SECONDS: ${JWT_REFRESH_EXPIRE_SECONDS:-604800}
      UPLOAD_BASE_DIR: /app/uploads
      UPLOAD_MAX_SIZE_MB: ${UPLOAD_MAX_SIZE_MB:-5}
    volumes:
      - upload_data:/app/uploads
    healthcheck:
      test: ["CMD-SHELL", "curl -fsS http://127.0.0.1:8080/api/v1/health || exit 1"]
      interval: 15s
      timeout: 5s
      retries: 8
      start_period: 30s
    networks:
      - petcare-net

  petcare-frontend:
    build:
      context: ./frontend
      dockerfile: Dockerfile
    container_name: petcare-frontend
    restart: unless-stopped
    depends_on:
      petcare-backend:
        condition: service_healthy
    ports:
      - "${APP_PORT:-80}:80"
    volumes:
      - ./docker/nginx/default.conf:/etc/nginx/conf.d/default.conf:ro
      - upload_data:/usr/share/nginx/uploads:ro
    healthcheck:
      test: ["CMD-SHELL", "wget -qO- http://127.0.0.1/healthz || exit 1"]
      interval: 15s
      timeout: 5s
      retries: 5
      start_period: 10s
    networks:
      - petcare-net

volumes:
  mysql_data:
  upload_data:

networks:
  petcare-net:
    driver: bridge
```

### 7.6 环境变量模板（`.env.example`）与常用命令

```dotenv
# 对外暴露 Web 访问端口
APP_PORT=8088
# 宿主机可选直连数据库调试端口（生产建议移除 ports 映射）
MYSQL_EXPOSE_PORT=3306

# MySQL 配置
MYSQL_ROOT_PASSWORD=ChangeMeRoot#2026
MYSQL_DATABASE=petcare_db
MYSQL_USER=petcare
MYSQL_PASSWORD=ChangeMeApp#2026

# 后端运行与 JWT 配置（JWT_SECRET 长度至少 32 字符）
SPRING_PROFILES_ACTIVE=docker
JWT_SECRET=PetCareStudioSecretKeyForHS256AtLeast32Chars2026!
JWT_ACCESS_EXPIRE_SECONDS=7200
JWT_REFRESH_EXPIRE_SECONDS=604800
UPLOAD_MAX_SIZE_MB=5
```

**一键启动与运维命令清单**：
```bash
# 1. 复制环境变量配置（首次）
cp .env.example .env

# 2. 一键构建并后台启动全套服务（自动建表并导入演示种子数据）
docker compose up -d --build

# 3. 查看各容器健康状态与日志
docker compose ps
docker compose logs -f petcare-backend

# 4. 停止服务（保留数据库与上传图片持久化卷）
docker compose down

# 5. 彻底重建并重置数据库初始种子数据（慎用，会清空数据卷）
docker compose down -v && docker compose up -d --build
```

---

## 8. 测试与验收计划

### 8.1 后端单元测试与集成测试重点

| 测试类别 | 核心测试场景 | 预期结果 |
| :--- | :--- | :--- |
| **定价与耗时计算单测** | 同一套餐组合不同 `(species, size_level, coat_type)` + 多加项 | 总价、总耗时与 `requiredSlots = ceil(total/30)` 精确匹配 |
| **时段网格算法单测** | 跨午休时段、距当前不足 30 分钟、洗护师满单上限、已占时段边界 | 严格标记不可用原因，边界无越界 |
| **并发预约防超卖集成测试** | 使用 `ExecutorService` + `CountDownLatch` 模拟 20 线程同时抢占同一洗护师同一时间槽 | 仅 **1** 笔下单成功，其余 19 笔返回 `40901` (`APPT_SLOT_CONFLICT`)，数据库无重叠记录 |
| **订单状态机与退改规则测试** | 距开场 ≥2h vs <2h 取消/改期；第 3 次改期；超时 15 分钟自动释放 | 合法迁移成功，非法状态迁移均抛出 `40903`/`40904` |
| **初检联动事务一致性测试** | 勾选禁忌确认 + 录入皮肤泛红 + 称重提交；以及未勾选禁忌直接提交 | 未勾选返回 `50001`；正常提交后 `grooming_checkup`、`health_record`（初检+体重）、`pet.weight_kg`、`sys_notification` 全部原子落库 |
| **提醒定时任务幂等测试** | 连续两次触发 `HealthReminderScheduler` 扫描同一临期/逾期提醒 | 仅产生 1 条站内通知，`dedupe_key` 有效防重 |
| **RBAC 与防水平越权测试** | `OWNER A` 尝试读/改 `OWNER B` 的宠物、订单、健康记录；`OWNER` 访问 `/api/v1/admin/**` | 全部返回 HTTP `403` / 错误码 `20003` |

### 8.2 前后端联调验证清单
- [ ] **宠物主全流程**：注册/登录 → 新增宠物与高危禁忌标签 → 选择套餐与加项动态算价 → 选洗护师与时段下单 → 模拟支付生成核销码 → 实时查看洗护进度 → 接宠完成后提交图文评价 → 查看自动同步的初检健康档案与体重折线图。
- [ ] **洗护师全流程**：登录工作台 → 查看当日排班与待洗队列 → 核销到店 → 打开初检抽屉勾选禁忌确认并上传初检照片与体重 → 依次推进至吹干造型、填写护理建议、通知待接回、交接完成。
- [ ] **管理员全流程**：登录后台查看 ECharts 经营与健康预警看板 → 编辑服务阶梯价 → 批量生成排班（验证有订单排班保护） → 改派洗护师 / 审批初检中止退款 → 跟进健康异常台账 → 查看操作审计日志。

### 8.3 原生 Docker 端到端冒烟验证步骤
1. 在干净环境执行 `cp .env.example .env && docker compose up -d --build`；
2. 执行 `docker compose ps`，确认 `petcare-mysql`、`petcare-backend`、`petcare-frontend` 三个容器状态均为 `Up (healthy)`；
3. 访问 `http://localhost:${APP_PORT}/api/v1/health` 返回 `{"code":0,"message":"OK",...}`；
4. 访问 `http://localhost:${APP_PORT}` 正常加载首页轮播图、公告与推荐服务，且浏览器控制台无 404/CORS 报错；
5. 使用演示账号 `owner_su` 上传一张宠物照片，验证图片通过 `/uploads/...` 正常回显；
6. 执行 `docker compose restart`，验证重启后 MySQL 业务数据与上传图片均完整保留（数据卷持久化生效）。
