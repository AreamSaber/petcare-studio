# 宠悦家（PetCare Studio）— 分阶段研发计划与质量门禁总览

> **文档版本**：v1.0.0  
> **上游依据**：[PRD.md](./PRD.md) · [SPEC.md](./SPEC.md)  
> **适用范围**：指导「基于 SSM 的宠物洗护预约与健康档案管理系统」从脚手架初始化到原生 Docker 一键交付的全生命周期研发与验收。

---

## 1. 研发阶段总览与里程碑依赖

整个项目划分为 **6 个严格递进的研发阶段**。每个阶段均设置**硬性质量门禁（Quality Gate）**，遵循「**上一阶段门禁未全项放行，不得进入下一阶段编码**」原则（阶段 4 与阶段 5 在阶段 3 后端接口稳定后具备部分协同并行条件，但联调门禁仍须独立验收）。

```mermaid
flowchart LR
    P1["阶段 1：基础设施、MySQL 19 表与 Docker 骨架"] --> G1{"Gate-1 放行?"}
    G1 -- "通过" --> P2["阶段 2：后端核心底座、JWT/RBAC、文件上传与主数据"]
    P2 --> G2{"Gate-2 放行?"}
    G2 -- "通过" --> P3["阶段 3：后端核心业务闭环（并发预约/初检联动/定时提醒/看板）"]
    G2 -- "公开与主数据接口冻结后可启动页面框架" -.-> P4
    P3 --> G3{"Gate-3 放行?"}
    G3 -- "通过" --> P4["阶段 4：前端底座、Naive UI 主题与宠物主端（C端）"]
    P4 --> G4{"Gate-4 放行?"}
    G4 -- "通过" --> P5["阶段 5：洗护师工作台（员工端）与管理员后台（B端）"]
    P5 --> G5{"Gate-5 放行?"}
    G5 -- "通过" --> P6["阶段 6：E2E 全链路联调、并发安全专项与 Docker 交付验收"]
    P6 --> G6{"Gate-6 终审发布"}
```

### 阶段清单与详细文档索引

| 阶段 | 名称 | 核心交付范围 | 详细开发与门禁文档 | 关键放行门禁摘要 |
| :---: | :--- | :--- | :--- | :--- |
| **Phase 1** | 基础设施、数据库与原生 Docker 骨架 | Monorepo 目录、19 张表 `01_schema.sql`、种子数据 `02_seed.sql`、Spring Boot 3.3 SSM 骨架、Vue 3 + Naive UI + Tailwind 骨架、Nginx/Dockerfile/`docker-compose.yml` | [PHASE-01-infra-db-docker.md](./phases/PHASE-01-infra-db-docker.md) | 19 表零报错建库；种子数据完整；前后端冷构建成功；`docker compose up -d --build` 三容器 `healthy` |
| **Phase 2** | 后端核心底座、鉴权与主数据域 | `Result`/`ErrorCode`/全局异常处理/审计 AOP、JWT 双令牌+RBAC+锁定、图片魔数安全上传、公开首页/服务/评价接口、宠物与禁忌标签、服务阶梯定价、洗护师与排班管理 | [PHASE-02-backend-core-auth-master.md](./phases/PHASE-02-backend-core-auth-master.md) | 认证与防水平越权集成测试通过；文件魔数校验拦截伪造文件；排班保护生效；OpenAPI 文档可访问；`mvn test` 全绿 |
| **Phase 3** | 后端核心业务闭环（预约/初检/健康/看板） | 30 分钟时段网格算法、排班行锁并发防超卖预约、模拟支付/改期/取消/改派/审核、6 阶段洗护流转、初检强制确认与健康档案事务同步、健康提醒定时幂等任务、评价与管理员看板统计 | [PHASE-03-backend-booking-checkup-health.md](./phases/PHASE-03-backend-booking-checkup-health.md) | **20 线程并发抢占仅 1 成功 19 报 `40901`**；未确认禁忌必拦 `50001`；初检事务原子同步；提醒任务二次扫描 0 重复；`mvn test` 100% 通过 |
| **Phase 4** | 前端工程底座与宠物主端（C 端） | Naive UI 疗愈主题、Axios 无感续签、Pinia/Router RBAC 守卫、5 大通用业务组件、登录注册、门店首页/服务/评价广场、我的爱宠与禁忌、4 步在线预约与支付、订单追踪/退改/评价、健康护照与 ECharts 体重曲线 | [PHASE-04-frontend-core-owner.md](./phases/PHASE-04-frontend-core-owner.md) | `vue-tsc --noEmit` 与 `pnpm build` 0 错；桌面/平板/手机响应式无溢出；C 端全链路真实接口联调 0 Mock 残留；401 无感续签验证通过 |
| **Phase 5** | 洗护师工作台与管理员后台（B 端） | `WorkspaceLayout`、洗护师工作台/核销/初检强制确认抽屉/6 阶段推进/排班、管理员 ECharts 经营健康看板、服务定价矩阵编辑器、批量排班、订单改派/退款审核、健康异常跟进台账、提醒模板/评价/轮播/用户/审计日志 | [PHASE-05-frontend-groomer-admin.md](./phases/PHASE-05-frontend-groomer-admin.md) | `vue-tsc` & `pnpm build` 0 错；初检提交即时联动宠物主档案与管理员异常预警；RBAC 越权跳转 403；ECharts 真实数据渲染无报错 |
| **Phase 6** | E2E 全链路联调、安全并发压测与交付验收 | 清理冗余调试代码、完善部署/演示 README、三端交叉 E2E 全路径回归、安全红线自查、干净环境 `docker compose down -v && up -d --build` 冷启动与重启卷持久化验收 | [PHASE-06-e2e-docker-release.md](./phases/PHASE-06-e2e-docker-release.md) | 全部 PRD AC 100% 勾选通过；安全与并发红线 0 缺陷；全新 Docker 冷启动三容器 `healthy` 且重启数据/图片零丢失 |

---

## 2. 全局工程门禁规范（所有阶段通用红线）

以下规则作为 **Global Gates** 贯穿 Phase 1 ~ Phase 6，任一项违背均直接判定当前阶段门禁**不通过（NO-GO）**：

### 2.1 契约与架构一致性门禁
- **SSM 分层红线**：后端严禁在 Controller 层直接调用 Mapper 或编写 SQL；所有写多表的业务必须位于 `@Service` 并显式声明 `@Transactional(rollbackFor = Exception.class)`；复杂聚合与带锁查询必须落于 `backend/src/main/resources/mapper/*.xml`。
- **零漂移契约**：枚举常量名、表名、列名、API 路径、错误码数字必须与 [SPEC.md](./SPEC.md) 100% 一致；如研发中确需微调，必须同步更新 `docs/PRD.md` / `docs/SPEC.md` 并在评审记录中注明。
- **零假实现原则**：进入前端联调门禁（Gate-4/5）后，禁止在业务代码中保留写死的假数据（Mock JSON）替代真实后端 API。

### 2.2 安全与质量门禁
- **零敏感硬编码**：禁止在代码中写死生产级数据库密码、真实密钥或绕过鉴权的万能后门；JWT 密钥必须经环境变量 `${JWT_SECRET}` 注入。
- **强参数与防注入**：所有 `POST/PUT` 入参必须使用 `@Valid` + Jakarta Validation 注解；MyBatis XML 严禁使用 `${}` 拼接用户输入（排序字段如需动态仅限代码白名单映射）。
- **防越权铁律**：`OWNER` 与 `GROOMER` 操作任何带 ID 的资源，必须在 Service 层显式校验归属关系，不得仅依赖前端隐藏按钮。
- **构建与测试零报错**：后端提交前必过 `mvn test`，前端提交前必过 `pnpm type-check && pnpm build`；禁止通过注释失败用例或 `@Disabled` 绕过门禁。

### 2.3 门禁判定等级说明

每个阶段文档中的门禁检查项均按以下严重级别分级：
- **`[P0 / Blocker]`**：一票否决项，必须 **100% 通过** 才允许进入下一阶段；
- **`[P1 / Major]`**：重要工程与体验门禁，原则上须全部通过，若因外部环境受限需书面登记并在下一阶段关闭；
- **`[P2 / Minor]`**：体验细节优化项，可记录跟踪但不阻塞阶段流转。

---

## 3. 门禁验收记录模板（每阶段收口时填写）

每个阶段研发完成后，执行门禁验证并留存简要结论（可直接记录于阶段 PR / 交付汇报中）：

```markdown
### Gate-X 验收记录
- 阶段编号：Phase X
- 验收日期：YYYY-MM-DD
- 自动化命令结果：
  - [ ] 构建命令（通过/失败 + 摘要）
  - [ ] 测试命令（通过数/总数/失败数）
- P0 Blocker 门禁：X / X 全部通过
- P1 Major 门禁：Y / Y 通过（如有未通过项列出跟踪方案）
- 放行结论：GO（进入 Phase X+1） / NO-GO（整改项列表）
```
