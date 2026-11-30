# Phase 1 开发文档与质量门禁：基础工程脚手架、MySQL 19 表与原生 Docker 基础设施

> **阶段编号**：Phase 1  
> **前置门禁**：PRD 与 Spec 评审通过（无前置代码依赖）  
> **上游依据**：[SPEC.md §1/§2/§3/§7](../SPEC.md) · [PRD.md §0/§6](../PRD.md)  
> **本阶段门禁代号**：`Gate-1`

---

## 1. 阶段目标与范围边界

### 1.1 阶段目标
打通整个系统的「**数据库 + 后端 SSM 骨架 + 前端 Vue3 骨架 + Nginx 反向代理 + Docker Compose 一键编排**」最小可运行闭环，确保后续业务研发全部建立在零环境差异、可一键构建与可自动建库的工程底座之上。

### 1.2 范围边界
- **包含**：Monorepo 目录结构、MySQL 8.0 配置文件、`01_schema.sql`（全部 19 张表 DDL 与索引）、`02_seed.sql`（全部演示数据）、Spring Boot 3.3.5 + MyBatis-Plus 3.5.7 工程骨架及 `/api/v1/health` 探活接口、Vue 3.5 + TS + Vite + Naive UI + Tailwind CSS 工程骨架及联调探测占位页、前后端多阶段 `Dockerfile`、`docker/nginx/default.conf`、`docker-compose.yml`、`.env.example`。
- **不包含**：具体业务 CRUD、JWT 认证过滤链细化、业务页面功能实现（归属 Phase 2 ~ Phase 5）。

---

## 2. 详细开发任务拆解（WBS）

### T1.1 MySQL 8.0 配置、19 张表 DDL 与演示种子数据
- **交付文件**：
  - `docker/mysql/conf/my.cnf`
  - `docker/mysql/init/01_schema.sql`
  - `docker/mysql/init/02_seed.sql`
- **关键实现要求**：
  1. `01_schema.sql` 顶部声明 `SET NAMES utf8mb4;` 与 `USE petcare_db;`；严格按 [SPEC.md §3.3](../SPEC.md) 编写全部 **19 张表**（`sys_user`、`groomer_profile`、`pet`、`pet_alert_tag`、`service_category`、`service_item`、`service_pricing`、`groomer_schedule`、`appointment`、`appointment_item`、`appointment_stage_log`、`appointment_review`、`grooming_checkup`、`health_record`、`health_reminder_rule`、`health_reminder`、`sys_notification`、`sys_banner_notice`、`sys_operation_log`），统一 `ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci`。
  2. 核对全部唯一索引与联合索引无遗漏，尤其是：
     - `groomer_schedule.uk_groomer_date (groomer_id, work_date)`（并发锁锚点）；
     - `appointment.idx_groomer_date_status (groomer_id, appointment_date, status, start_time, end_time)`；
     - `sys_notification.uk_dedupe_key (dedupe_key)`。
  3. `02_seed.sql` 使用合法的 BCrypt 密码哈希（明文 `PetCare@2026`）写入 5 个演示账号（`admin`、`groomer_lin`、`groomer_chen`、`owner_su`、`owner_zhou`）；动态生成 `CURDATE() + INTERVAL 0..13 DAY` 共 14 天排班；写入完整阶梯定价矩阵（4 主套餐 + 4 加项 × `DOG/CAT × SMALL/MEDIUM/LARGE × SHORT/LONG`）、3 只演示宠物与高/中危禁忌标签、5 条提醒周期模板、6 个历史体重数据点、临期与逾期各 1 条提醒、1 笔已完成带初检与评价的订单、1 笔今日 `CONFIRMED` 待核销订单（附带核销码如 `882016`）、轮播图与门店公告。

### T1.2 后端 Spring Boot 3.3.5（SSM）骨架与探活接口
- **交付文件**：
  - `backend/pom.xml`
  - `backend/Dockerfile`
  - `backend/src/main/java/com/petcare/PetCareApplication.java`
  - `backend/src/main/java/com/petcare/config/MybatisPlusConfig.java`（注册 `PaginationInnerInterceptor(DbType.MYSQL)` 与 `OptimisticLockerInnerInterceptor`）
  - `backend/src/main/java/com/petcare/config/JacksonConfig.java`（统一 `Asia/Shanghai` 与 `yyyy-MM-dd HH:mm:ss` / `yyyy-MM-dd` / `HH:mm` 序列化）
  - `backend/src/main/java/com/petcare/controller/HealthController.java`（`GET /api/v1/health`，执行 `SELECT 1` 校验数据库连通并返回统一 `Result` 格式）
  - `backend/src/main/resources/application.yml` & `application-docker.yml`
- **关键实现要求**：
  1. `pom.xml` 精确锁定 [SPEC.md §2](../SPEC.md) 版本：Spring Boot `3.3.5`、JDK `17`、`mybatis-plus-spring-boot3-starter:3.5.7`、`mysql-connector-j`、`jjwt:0.12.6`、`knife4j-openapi3-jakarta-spring-boot-starter:4.5.0`。
  2. `application.yml` 中配置 MyBatis-Plus `logic-delete-field: deleted`（`1` 删除 / `0` 未删）、`mapper-locations: classpath*:mapper/*.xml`、`map-underscore-to-camel-case: true`，所有敏感项（DB 密码、JWT 密钥）全部通过 `${ENV_VAR}` 读取，提供合理本地默认值仅限 `dev` profile。

### T1.3 前端 Vue 3 + TypeScript + Naive UI + Tailwind CSS 骨架
- **交付文件**：
  - `frontend/package.json`、`frontend/pnpm-lock.yaml`、`frontend/tsconfig.json`、`frontend/vite.config.ts`、`frontend/tailwind.config.js`、`frontend/postcss.config.js`
  - `frontend/index.html`、`frontend/Dockerfile`
  - `frontend/src/main.ts`、`frontend/src/App.vue`、`frontend/src/style.css`
  - `frontend/src/theme/themeOverrides.ts`（按 [SPEC.md §6.4](../SPEC.md) 注入鼠尾草绿 `#2A9D8F` 疗愈配色）
- **关键实现要求**：
  1. **规避 Naive UI 与 Tailwind Preflight 冲突**：在 `frontend/index.html` 的 `<head>` 末尾放置 `<meta name="naive-ui-style" />`（确保 Naive UI 动态注入的样式优先级高于 Tailwind base reset），或合理配置 `tailwind.config.js`，并在占位页放一个 Naive UI `<n-button type="primary">` 验证按钮背景色为 `#2A9D8F` 且不被 Tailwind 重置为透明。
  2. `vite.config.ts` 配置开发态 `/api` 与 `/uploads` 反向代理至 `http://localhost:8080`，`package.json` 提供 `dev`、`type-check`（`vue-tsc --noEmit`）、`build` 脚本。
  3. 骨架首页调用 `GET /api/v1/health` 显示后端与数据库连接状态，验证前后端链路通畅。

### T1.4 原生 Docker Compose 与 Nginx 反向代理编排
- **交付文件**：
  - `docker/nginx/default.conf`
  - `docker-compose.yml`
  - `.env.example`
  - `.gitignore` & `.dockerignore`（`backend/.dockerignore`、`frontend/.dockerignore`，忽略 `target/`、`node_modules/`、`dist/`、`.env`）
- **关键实现要求**：
  1. 严格遵循 [SPEC.md §7](../SPEC.md) 的多阶段构建、非 root 运行后端进程、`upload_data` 读写/只读跨容器共享挂载、`mysql_data` 持久化卷及三容器 `healthcheck` + `depends_on: condition: service_healthy`。
  2. 验证 Windows / Linux 宿主机挂载 `./docker/mysql/init` 与 `./docker/nginx/default.conf` 时换行符采用 `LF`（必要时添加 `.gitattributes` 锁定 `*.sh`、`*.sql`、`*.conf`、`*.cnf` 为 `LF`）。

---

## 3. 阶段门禁标准（Gate-1）

### 3.1 自动化门禁（命令级硬指标）

| 编号 | 级别 | 门禁项 | 校验命令 / 检查方法 | 通过标准 |
| :---: | :---: | :--- | :--- | :--- |
| `G1-A1` | `P0` | 后端 Maven 编译与单测通过 | `cd backend && mvn -B clean test` | 退出码 `0`，无依赖冲突警告 |
| `G1-A2` | `P0` | 前端 TS 类型检查与生产构建 | `cd frontend && pnpm install --frozen-lockfile && pnpm type-check && pnpm build` | 退出码 `0`，0 个 TS 报错，生成 `dist/` |
| `G1-A3` | `P0` | Docker 一键冷构建与健康拉起 | `cp .env.example .env && docker compose down -v && docker compose up -d --build` 后执行 `docker compose ps` | `petcare-mysql`、`petcare-backend`、`petcare-frontend` 全部为 `Up (healthy)` |
| `G1-A4` | `P0` | Nginx 反向代理探活接口 | `curl -fsS http://localhost:${APP_PORT}/api/v1/health` | HTTP `200`，JSON 含 `"code":0` 且 DB 连通标识正常 |
| `G1-A5` | `P0` | Nginx SPA 与健康端点校验 | `curl -fsS http://localhost:${APP_PORT}/healthz` 与 `curl -fsS http://localhost:${APP_PORT}/any-spa-route` | `/healthz` 返回 `ok`；任意 SPA 路由返回 `index.html`（HTTP `200`） |

### 3.2 数据库与数据完整性门禁

| 编号 | 级别 | 门禁项 | 校验方法 | 通过标准 |
| :---: | :---: | :--- | :--- | :--- |
| `G1-D1` | `P0` | 19 张核心表全量创建 | 在 `petcare-mysql` 执行 `SHOW TABLES;` | 精确返回 19 张表，表名与 [SPEC.md §3.3](../SPEC.md) 100% 一致 |
| `G1-D2` | `P0` | 字符集与时区正确 | 执行 `SHOW VARIABLES LIKE 'character_set_database'; SELECT @@time_zone;` | 字符集为 `utf8mb4`，时区为 `+08:00` |
| `G1-D3` | `P0` | 种子数据完整加载 | 校验 `sys_user`(5)、`groomer_profile`(2)、`pet`(3)、`service_item`(8)、`groomer_schedule`(28)、`health_reminder_rule`(5) 行数 | 各表记录数 ≥ 预期值且无中文乱码 |
| `G1-D4` | `P0` | 容器重启持久化验证 | 执行 `docker compose restart`，复查数据库记录与 `/app/uploads` 测试文件 | 重启后全部三容器恢复 `healthy`，数据与挂载卷文件无丢失 |

### 3.3 视觉与工程规范门禁

| 编号 | 级别 | 门禁项 | 校验标准 |
| :---: | :---: | :--- | :--- |
| `G1-E1` | `P1` | Naive UI × Tailwind 样式无冲突 | 浏览器打开前端骨架页，`<n-button type="primary">` 正常显示鼠尾草绿 `#2A9D8F` 实体背景，无透明异常 |
| `G1-E2` | `P0` | 敏感信息与构建产物隔离 | `.env`、`backend/target/`、`frontend/node_modules/` 均在 `.gitignore` 且未纳入 Git 版本控制 |

### 3.4 Gate-1 放行条件
- 所有 `P0` 检查项（`G1-A1`~`G1-A5`、`G1-D1`~`G1-D4`、`G1-E2`）100% 通过后，方可进入 **Phase 2**。

---

## 4. 风险点与排障提示
1. **MySQL 8 初次初始化耗时**：首次空卷启动需执行 `01_schema.sql` 与 `02_seed.sql`，`start_period` 至少留 `25s`，防止 `petcare-backend` 过早探活失败。
2. **Docker Desktop (Windows) 文件权限**：`backend/Dockerfile` 创建 `petcare` 非 root 用户并提前 `mkdir -p /app/uploads && chown -R petcare:petcare /app`，确保命名为 `upload_data` 的 Docker Volume 挂载后后端有写权限、Nginx 容器只读挂载有读权限。
3. **BCrypt 密文一致性**：`02_seed.sql` 写入的 `password_hash` 必须使用标准 `$2a$10$...` BCrypt 算法由 `PetCare@2026` 生成，建议在后端测试中同步验证 `BCryptPasswordEncoder.matches("PetCare@2026", seedHash)` 为 `true`。
