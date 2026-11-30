<p align="center">
  <img src="assets/icon.svg" width="72" height="72" alt="PetCare Studio">
</p>

<h1 align="center">宠悦家 PetCare Studio</h1>

<p align="center">
  <strong>基于 SSM（Spring Boot 3 + Spring MVC + MyBatis-Plus）的宠物洗护预约与健康档案管理系统</strong><br/>
  Vue 3.5 · TypeScript · Naive UI · Tailwind CSS · ECharts · MySQL 8.0 · 原生 Docker Compose 一键部署
</p>

---

## 项目简介与核心亮点

**宠悦家（PetCare Studio）** 面向宠物洗护门店与养宠家庭，打通「**在线洗护预约 → 洗护前安全初检联动 → 全生命周期健康档案与智能提醒**」三端（宠物主 C 端、洗护师工作台、门店管理员后台）完整业务闭环：

1. **防超卖并发洗护预约引擎**
   - 依据宠物「**物种 × 体型 × 毛发长度**」三维阶梯自动匹配主套餐/可选加项价格与预计耗时，30 分钟网格精准计算连续可用时间槽（自动规避午休、已约时段、接单上限与 30 分钟内开场）。
   - 采用 MySQL 8.0 InnoDB `READ COMMITTED` + 排班行锁（`SELECT ... FOR UPDATE`）+ 宠物行锁 + 按 `scheduleId ASC` 防死锁顺序双锁，经 **20 线程并发压测验证严格 0 超卖、0 死锁**；支持 15 分钟未支付自动超时释放。
2. **安全前置的 6 阶段洗护与初检健康联动**
   - 预约单自动快照宠物分级禁忌标签（高危红色 / 中危橙色 / 低危蓝色）。
   - 洗护师服务前必须**强制勾选确认禁忌标签**并录入皮肤/耳道/毛发/情绪 4 维初检与实拍照片；同一事务原子同步至宠物健康档案时间轴与体重折线图，发现异常自动向宠物主与管理员发送预警通知；支持不适宜洗护中止与管理员全额退款审核。
3. **全生命周期健康护照与幂等智能提醒**
   - 沉淀疫苗接种、体内/外驱虫、体检就诊、体重成长趋势（ECharts 折线图）与只读门店初检记录；结合标准周期模板自动推算下次到期日，由每日定时任务与启动补偿扫描通过 `dedupe_key`（`INSERT IGNORE`）幂等推送站内临期/逾期提醒。
4. **温暖疗愈的现代化界面与原生容器交付**
   - 前端基于 Naive UI 深度定制鼠尾草绿（`#2A9D8F`）× 暖杏橘（`#F4A261`）× 暖米白画布（`#FAF9F6`）主题，支持多端响应式与 Axios 单飞队列 401 无感续签。
   - 前后端多阶段 Docker 构建 + MySQL 8.0 自动建库（19 张表）与演示种子数据灌入，支持一条命令开箱即用。

---

## 技术栈与架构概览

| 分层 | 核心技术选型 |
| :--- | :--- |
| **后端（SSM 现代载体）** | Spring Boot 3.3.5 (JDK 17) · Spring MVC · MyBatis-Plus 3.5.7 + 原生 MyBatis XML · Spring Security 6 + JJWT 0.12.6 · Spring AOP 脱敏审计 · Knife4j OpenAPI 3 |
| **前端（三端合一 SPA）** | Vue 3.5 (`<script setup lang="ts">`) · Vite 5 · Pinia 2 · Vue Router 4 (RBAC) · Naive UI 2.40+ · Tailwind CSS 3.4 · ECharts 5 · Lucide Icons · Day.js |
| **数据与存储** | MySQL 8.0.39 (InnoDB / `utf8mb4_unicode_ci` / `+08:00`) · 三重校验本地图片存储（扩展名 + MIME + 文件头魔数）与 Docker Volume 持久化 |
| **容器化部署** | Docker Engine 24+ · Docker Compose v2+ · Nginx 1.27-alpine（SPA 托管 + `/api` 反代 + `/uploads` 只读静态映射） |

---

## 原生 Docker 一键部署（推荐）

确保本机已安装 Docker 与 Docker Compose，在仓库根目录执行：

```bash
# 1. 复制环境变量配置（按需修改端口或密钥）
cp .env.example .env

# 2. 一键构建并启动 MySQL + Spring Boot 后端 + Nginx 前端（自动建库并导入演示数据）
docker compose up -d --build

# 3. 查看三容器健康状态（均显示 Up (healthy) 即就绪）
docker compose ps
```

### 访问入口

| 入口 | 默认地址 | 说明 |
| :--- | :--- | :--- |
| **Web 应用统一入口** | `http://localhost:8088` | 宠物主 C 端、洗护师工作台、管理员后台统一入口 |
| **Knife4j API 文档** | `http://localhost:8088/doc.html` | 72 条 RESTful API 在线文档与调试界面 |
| **健康探活接口** | `http://localhost:8088/api/v1/health` | 返回后端与 MySQL 8 实时连通状态及 19 表计数 |

### 常用运维命令

```bash
# 查看后端运行日志
docker compose logs -f petcare-backend

# 停止容器（保留 MySQL 数据与上传图片持久化卷）
docker compose down

# 重置为全新演示数据（会清空数据库与上传图片卷）
docker compose down -v && docker compose up -d --build
```

---

## 本地开发运行方式

如需脱离容器单独调试前后端（可保留 `petcare-mysql` 容器提供数据库）：

```bash
# 仅启动数据库容器
docker compose up -d petcare-mysql

# 后端（需 JDK 17 + Maven 3.9+）
cd backend
mvn spring-boot:run

# 前端（需 Node 20+ + pnpm 9+，Vite 自动代理 /api 与 /uploads 至 localhost:8080）
cd frontend
pnpm install --frozen-lockfile
pnpm dev
```

### 运行全量测试与真库 20 线程并发压测

```bash
# 1. 离线单元测试与 WebMvc 切片测试（62 项，无需外部 MySQL）
docker run --rm -v "${PWD}/backend:/workspace" -v petcare_m2_cache:/root/.m2 -w /workspace \
  maven:3.9.9-eclipse-temurin-17 mvn -B clean test

# 2. 真实 MySQL 8 集成与 20 线程并发抢约压测（67 项全跑，需先启动 petcare-mysql）
docker run --rm --network pet_petcare-net -e RUN_MYSQL_IT=true \
  -e DB_HOST=petcare-mysql -e DB_PORT=3306 -e DB_NAME=petcare_db \
  -e DB_USER=petcare -e DB_PASSWORD="ChangeMeApp#2026" \
  -e JWT_SECRET="PetCareStudioSecretKeyForHS256AtLeast32Chars2026!" \
  -v "${PWD}/backend:/workspace" -v petcare_m2_cache:/root/.m2 -w /workspace \
  maven:3.9.9-eclipse-temurin-17 mvn -B test
```

---

## 默认演示账号与 5 分钟答辩动线

> 所有内置演示账号统一初始密码：**`PetCare@2026`**（登录页亦提供一键快捷填充按钮）

| 角色 | 用户名 | 手机号 | 昵称 | 登录后默认入口 |
| :--- | :--- | :--- | :--- | :--- |
| **管理员 (`ADMIN`)** | `admin` | `13800000001` | 店长小悦 | `/admin/dashboard` |
| **洗护师 (`GROOMER`)** | `groomer_lin` | `13800000002` | 林小暖 | `/groomer/workbench` |
| **洗护师 (`GROOMER`)** | `groomer_chen` | `13800000003` | 陈知远 | `/groomer/workbench` |
| **宠物主 (`OWNER`)** | `owner_su` | `13900000001` | 苏晴（糯米/汤圆） | `/home` |
| **宠物主 (`OWNER`)** | `owner_zhou` | `13900000002` | 周航（大黄） | `/home` |

**推荐 5 分钟完整演示动线**：
1. **宠物主端 (`owner_su`)**：进入首页查看紧急驱虫/疫苗到期提醒 → 打开「糯米」健康护照查看 ECharts 体重成长曲线与红色高危「吹风应激」禁忌 → 进入「在线预约」选择套餐/加项动态算价与 30 分钟时段下单 → 模拟支付获得 6 位核销码。
2. **洗护师端 (`groomer_lin`)**：登录工作台看到今日待洗队列与醒目禁忌红标 → 输入 6 位核销码到店核销 → 打开初检抽屉演示**未勾禁忌无法提交** → 勾选确认并登记轻度皮肤泛红与新体重提交 → 依次推进至吹干造型、填写居家护理建议、通知接回与交接完成。
3. **跨端联动回看 (`owner_su`)**：刷新「糯米」健康护照，实时看到门店初检只读记录、更新后的体重折线图与站内异常提醒，并对已完成订单提交晒图评价。
4. **管理员后台 (`admin`)**：进入经营健康看板查看 4 张 ECharts 统计图 → 在「初检异常台账」登记电话回访结果 → 在「服务与定价」展示阶梯定价矩阵与「排班库存」周视图保护机制 → 在「操作日志」查看脱敏审计轨迹。

---

## 设计文档与研发门禁记录

- 产品需求文档：[docs/PRD.md](./docs/PRD.md)
- 技术架构与详细设计规格说明书：[docs/SPEC.md](./docs/SPEC.md)
- 分阶段研发计划与门禁总览：[docs/DEV_PLAN.md](./docs/DEV_PLAN.md)
  - [Phase 1：基础设施、MySQL 19 表与原生 Docker 骨架](./docs/phases/PHASE-01-infra-db-docker.md) ✅ (`Gate-1` 通过)
  - [Phase 2：后端核心底座、JWT/RBAC 鉴权、文件上传与主数据域](./docs/phases/PHASE-02-backend-core-auth-master.md) ✅ (`Gate-2` 通过)
  - [Phase 3：后端核心业务闭环（并发预约、初检联动、健康提醒与看板）](./docs/phases/PHASE-03-backend-booking-checkup-health.md) ✅ (`Gate-3` 通过)
  - [Phase 4：前端工程底座、Naive UI 疗愈主题与宠物主端](./docs/phases/PHASE-04-frontend-core-owner.md) ✅ (`Gate-4` 通过)
  - [Phase 5：洗护师工作台与管理员后台](./docs/phases/PHASE-05-frontend-groomer-admin.md) ✅ (`Gate-5` 通过)
  - [Phase 6：E2E 全链路联调、并发安全复核与交付验收](./docs/phases/PHASE-06-e2e-docker-release.md) ✅ (`Gate-6 Release Gate` 通过)

---

## 常见问题排查

- **端口冲突**：若宿主机 `8088` 或 `3306` 已被占用，修改 `.env` 中的 `APP_PORT` 或 `MYSQL_EXPOSE_PORT` 后重新执行 `docker compose up -d`。
- **重新导入演示种子数据**：MySQL 官方镜像仅在 `mysql_data` 卷为空时执行 `docker/mysql/init/*.sql`；执行 `docker compose down -v && docker compose up -d` 即可重置全新演示数据。
- **上传图片无法访问**：确认 `.env` 中 `UPLOAD_MAX_SIZE_MB` 未被超限，且单张图片为真实 `JPG/JPEG/PNG/WEBP`（后端会校验文件头魔数，修改后缀的伪造文件会被 `60001` 拦截）。
