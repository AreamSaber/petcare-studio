<img src="assets/icon.svg" width="64" height="64" alt="PetCare Studio">

# 宠悦家 PetCare Studio — 基于 SSM 的宠物洗护预约与健康档案管理系统

基于经典 **SSM（Spring + Spring MVC + MyBatis / MyBatis-Plus）** 分层架构（以 **Spring Boot 3.3.5 / JDK 17** 为现代工程载体）与 **Vue 3 + TypeScript + Naive UI + Tailwind CSS + MySQL 8.0** 构建的宠物洗护预约与全生命周期健康档案管理系统，原生支持 **Docker Compose 一键部署**。

## 核心设计文档

- 产品需求文档：[docs/PRD.md](./docs/PRD.md)
- 技术架构与详细设计规格说明书：[docs/SPEC.md](./docs/SPEC.md)
- 分阶段研发计划与质量门禁：[docs/DEV_PLAN.md](./docs/DEV_PLAN.md)
  - [Phase 1：基础设施、MySQL 19 表与原生 Docker 骨架](./docs/phases/PHASE-01-infra-db-docker.md) ✅ (`Gate-1` 已通过)
  - [Phase 2：后端核心底座、JWT/RBAC 鉴权、文件上传与主数据域](./docs/phases/PHASE-02-backend-core-auth-master.md) ✅ (`Gate-2` 已通过)
  - [Phase 3：后端核心业务闭环（并发预约、初检联动、健康提醒与看板）](./docs/phases/PHASE-03-backend-booking-checkup-health.md) ✅ (`Gate-3` 已通过 · 后端功能冻结)
  - [Phase 4：前端工程底座、Naive UI 疗愈主题与宠物主端](./docs/phases/PHASE-04-frontend-core-owner.md) ✅ (`Gate-4` 已通过)
  - [Phase 5：洗护师工作台与管理员后台](./docs/phases/PHASE-05-frontend-groomer-admin.md) ✅ (`Gate-5` 已通过)
  - [Phase 6：E2E 全链路联调、并发安全复核与交付验收](./docs/phases/PHASE-06-e2e-docker-release.md)

## 原生 Docker 一键启动

```bash
# 1. 复制环境变量配置
cp .env.example .env

# 2. 构建并后台启动（自动建库并导入 19 表与演示种子数据）
docker compose up -d --build

# 3. 查看健康状态
docker compose ps
```

默认访问地址：
- 前端与统一入口：`http://localhost:8088`
- 后端健康探针：`http://localhost:8088/api/v1/health`

## 默认演示账号（种子数据）

> 统一初始密码：`PetCare@2026`

| 角色 | 用户名 | 手机号 | 昵称 |
| :--- | :--- | :--- | :--- |
| 管理员 (`ADMIN`) | `admin` | `13800000001` | 店长小悦 |
| 洗护师 (`GROOMER`) | `groomer_lin` | `13800000002` | 林小暖 |
| 洗护师 (`GROOMER`) | `groomer_chen` | `13800000003` | 陈知远 |
| 宠物主 (`OWNER`) | `owner_su` | `13900000001` | 苏晴 |
| 宠物主 (`OWNER`) | `owner_zhou` | `13900000002` | 周航 |
