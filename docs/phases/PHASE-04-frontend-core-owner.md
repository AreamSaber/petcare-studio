# Phase 4 开发文档与质量门禁：前端工程底座、Naive UI 疗愈主题与宠物主端（C 端）

> **阶段编号**：Phase 4  
> **前置门禁**：后端底座与主数据通过 [Gate-2](./PHASE-02-backend-core-auth-master.md) 可启动基础框架；全量联调与 Gate-4 放行前须后端通过 [Gate-3](./PHASE-03-backend-booking-checkup-health.md)  
> **上游依据**：[PRD.md §4.1/§4.2/§5](../PRD.md) · [SPEC.md §6](../SPEC.md)  
> **本阶段门禁代号**：`Gate-4`

---

## 1. 阶段目标与范围边界

### 1.1 阶段目标
搭建完整、优雅、强类型的前端应用底座（Naive UI 鼠尾草绿疗愈主题、Axios 无感续签、Pinia 状态管理、Vue Router RBAC 守卫、核心通用组件），并高质量交付**公共认证模块 + 宠物主端（C 端）全部页面与真实后端联调**，实现桌面端、平板端与移动端的温暖流畅体验。

### 1.2 范围边界
- **包含**：全站主题与样式体系、TypeScript API 类型与请求模块、Pinia 4 大 Store、完整路由与 RBAC 守卫（为 Phase 5 预留懒加载占位）、`OwnerLayout` 轻导航布局、站内通知抽屉、登录/注册/个人资料/403/404、5 个核心复用业务组件、宠物主全部功能页（首页、服务目录与详情、评价广场、我的爱宠与禁忌、4 步预约与模拟支付、预约订单与进度追踪/晒图评价、宠物健康护照与体重 ECharts 曲线及到期提醒中心）。
- **不包含**：洗护师工作台页面与管理员后台页面（归属 Phase 5）。

---

## 2. 详细开发任务拆解（WBS）

### T4.1 前端基础设施：主题、Axios 无感续签、Pinia 与 RBAC 路由守卫
- **交付文件**：
  - `src/theme/themeOverrides.ts`（完整注入 [SPEC.md §6.4](../SPEC.md) 配色、圆角与排版令牌，价格/单号/统计数字统一 `tabular-nums` 工具类）
  - `src/types/`（`api.ts`、`enums.ts`、`pet.ts`、`service.ts`、`appointment.ts`、`health.ts`）
  - `src/api/http.ts`（Axios 实例 + Bearer Token 注入 + HTTP 401 单飞刷新队列 + 统一 Naive UI `createDiscreteApi` 错误提示）与分模块 API 文件
  - `src/stores/`（`auth.ts`、`notification.ts`、`booking.ts`、`app.ts`）
  - `src/router/index.ts`（全站路由与 `beforeEach` 鉴权/角色守卫：未登录跳 `/login?redirect=...`，角色不符跳 `/403`，登录后按角色跳转 `/home` / `/groomer/workbench` / `/admin/dashboard`）
  - `src/layouts/OwnerLayout.vue`（64px 毛玻璃顶栏 + 1200px 居中主区 + `<768px` 移动端抽屉导航 + 通知铃铛未读红点与消息抽屉）

### T4.2 核心可复用业务组件开发
- **交付组件（`src/components/`）**：
  1. `PetAlertBadges.vue`：高危（红色 `#E76F51` + `AlertTriangle` 图标置顶）、中危（橙色 `#F59E0B`）、低危（蓝色 `#3B82F6`），悬浮 Tooltip 展示 `description`。
  2. `SlotPickerGrid.vue`：30 分钟时间网格，选中起始槽时高亮连续 `requiredSlots` 个槽位，不可用槽位灰色禁用并显示 Hover 原因（已预约 / 跨越午休 / 当日满额）。
  3. `WeightTrendChart.vue`：封装 ECharts 平滑折线图（鼠尾草绿渐变面积填充 + `ResizeObserver` 自适应宽窄屏 + Tooltip 展示日期、体重、较上次变化及来源标签「主人录入 / 门店初检」）。
  4. `AppointmentStepper.vue`：展示 6 阶段服务进度（已到店 → 健康初检 → 洗护清洁 → 吹干造型 → 待接回 → 已完成）与每步流转时间/备注。
  5. `ImageUploader.vue`：对接 `POST /api/v1/files/upload`，前端前置校验扩展名与 5MB 大小限制，支持多图上限控制（如最多 6 张）、缩略图预览与删除。

### T4.3 认证、首页、服务浏览与评价广场
- **交付页面**：
  - `views/auth/LoginView.vue` & `RegisterView.vue`（温暖分栏卡片设计，登录页附带清晰的三角色演示账号快捷填充/说明，方便答辩与演示）
  - `views/auth/ForbiddenView.vue` (`/403`) & `NotFoundView.vue` (`/404`)
  - `views/owner/HomeView.vue`：轮播图、滚动公告、热门套餐卡片、明星洗护师卡片、已登录用户的「健康提醒待办速览条」与一键预约引导
  - `views/owner/ServicesView.vue` & `ServiceDetailView.vue`：分类与犬/猫筛选、服务步骤时间轴、交互式「物种 × 体型 × 毛长」阶梯价格预览表、关联公开晒图评价
  - `views/owner/ReviewsView.vue`：全店评价广场（按星级/洗护师/仅看有图筛选 + 门店官方回复展示）
  - `views/owner/ProfileView.vue`：昵称头像上传更新与修改密码

### T4.4 宠物档案、禁忌标签与健康护照中心
- **交付页面**：
  - `views/owner/PetsView.vue`：卡片流展示本人全部宠物（头像、年龄换算、体重、分级禁忌徽章、未处理到期提醒角标），新增/编辑弹窗支持输入体重自动推荐体型等级
  - `views/owner/PetDetailView.vue`（宠物护照式综合详情页）：
    - 顶部 Hero 卡片：基础信息 + 可直接增删的高亮禁忌标签组 + 健康逾期/临期警示横幅；
    - Tab 1「健康总览与体重曲线」：最近疫苗/驱虫卡片 + `WeightTrendChart.vue`；
    - Tab 2「健康记录时间轴」：按 6 大记录类型筛选，洗护初检记录展示「门店初检」徽章、异常标红、实拍照片墙与护理建议（只读无删改按钮）；提供新增/编辑健康记录弹窗（选择提醒规则模板自动计算 `next_due_date` + 附件凭证上传）；
    - Tab 3「到期提醒待办」：标红逾期 / 标黄临期事项，支持一键「去登记本次记录」（预填表单并自动闭环旧提醒）或「标记忽略」。
  - `views/owner/RemindersView.vue`：跨宠物汇总的健康提醒中心。

### T4.5 在线洗护预约（4 步向导）与订单履约中心
- **交付页面**：
  - `views/owner/BookingView.vue`：
    - 左侧 8 列：Step 1 选宠物（无宠物时一键引导创建）→ Step 2 选 1 个主套餐 + 0~N 个加项（仅展示该宠物有阶梯价的服务）→ Step 3 未来 14 日横向日期条 + 匹配物种洗护师卡片 + `SlotPickerGrid.vue` → Step 4 备注与禁忌再次核对；
    - 右侧 4 列吸顶摘要卡：实时展示宠物禁忌标签、费用明细、预计总耗时与槽位数、提交预约按钮；
    - 并发冲突 `40901` 容错处理：弹窗提示时段被抢占并自动调用 `available-slots` 刷新最新网格。
  - `views/owner/AppointmentsView.vue`：按全部 / 待支付 / 待服务 / 服务中 / 已完成 / 已取消 Tab 分页展示。
  - `views/owner/AppointmentDetailView.vue`：
    - `PENDING_PAY` 态显示 **15 分钟实时倒计时** + 「模拟立即支付」+ 「取消订单」；
    - `CONFIRMED` 态醒目展示 **6 位数字核销码** + 条件展示「自助改期」「自助取消」（距开场 `< 2h` 或改期满 2 次时置灰并切换为「申请门店人工退单」弹窗）；
    - `IN_SERVICE` / `COMPLETED` 态展示 `AppointmentStepper.vue`、初检健康摘要与实拍图、洗护师护理建议；
    - `COMPLETED` 未评价态开放「撰写评价」弹窗（双维度星级 + 快捷标签 + 最多 6 张晒图）。

---

## 3. 阶段门禁标准（Gate-4）

### 3.1 自动化构建与静态质量门禁

| 编号 | 级别 | 门禁项 | 校验命令 | 通过标准 |
| :---: | :---: | :--- | :--- | :--- |
| `G4-A1` | `P0` | TypeScript 严格类型检查 | `cd frontend && pnpm type-check` | 退出码 `0`，0 个 TS 错误 |
| `G4-A2` | `P0` | Vite 生产打包构建 | `cd frontend && pnpm build` | 退出码 `0`，无未解析导入或构建报错 |
| `G4-A3` | `P0` | 零 Mock 假数据残留检查 | 全局检索 `frontend/src/` 下 Mock 写死业务数组 | 业务页面全部消费真实 `/api/v1/**` 接口，0 处假数据替代 |

### 3.2 交互、响应式与 C 端真实联调门禁

| 编号 | 级别 | 门禁项 | 验收方法与通过标准 |
| :---: | :---: | :--- | :--- |
| `G4-U1` | `P0` | C 端完整预约与支付链路联调 | 真实登录后完成：新增宠物(带高危禁忌) → 选主套餐+加项实时算价 → 选洗护师与时间槽提交 → 模拟支付生成 6 位核销码 → 查看详情并完成自助改期与自助取消（验证自动退款） |
| `G4-U2` | `P0` | 宠物健康护照与 ECharts 渲染联调 | 录入疫苗(带周期模板自动算下次到期日)、驱虫、体重记录并上传照片；体重折线图正常渲染且悬浮数据准确；洗护初检同步记录显示只读徽章与异常标红；提醒中心可完成闭环 |
| `G4-U3` | `P0` | 401 无感 Refresh Token 验证 | 手动替换过期的 Access Token（保留有效 Refresh Token）同时并发发起页面多接口请求，仅触发 1 次 `/auth/refresh` 且所有页面请求无感恢复成功，用户无感知跳登录 |
| `G4-U4` | `P0` | 并发冲突 `40901` 与 `<2h` 边界提示 | 提交已被占用时段时弹出明确提示并自动刷新时段网格；距开场 `<2h` 订单自助取消按钮禁用并可提交人工退单申请 |
| `G4-U5` | `P1` | 多端响应式布局验收 | 在浏览器 `1440×900`（桌面）、`768×1024`（平板）、`390×844`（手机）三视口逐页巡检首页、预约页、宠物详情页与订单页：无横向滚动条溢出、无文字截断重叠、移动端导航抽屉开关流畅 |
| `G4-U6` | `P0` | 浏览器控制台洁净度 | 完成上述全部操作期间，浏览器 Console 0 个未捕获异常（Uncaught Error），Network 无意外 404/500 资源失败 |

### 3.3 Gate-4 放行条件
- 所有 `P0` 检查项（`G4-A1`~`G4-A3`、`G4-U1`~`G4-U4`、`G4-U6`）100% 通过，且前端 Docker 镜像可正常构建并经 Nginx 访问无异常，方可进入 **Phase 5**。

---

## 4. 风险点与排障提示
1. **ECharts 容器尺寸为 0 报错**：在 Naive UI `<n-tabs>` 非首屏 Tab 中渲染 `WeightTrendChart.vue` 时，须配合 `display-directive="if"` 或在 `ResizeObserver` 回调中延迟 `chart.resize()`，避免出现 `Can't get DOM width or height` 空白图表。
2. **Axios 并发 401 刷新死循环**：`/api/v1/auth/refresh` 本身返回 401 时必须立即跳出拦截器并执行 `authStore.logout()`，严禁把刷新请求自身再次塞入重试队列。
3. **日期与倒计时精度**：`PENDING_PAY` 15 分钟倒计时应基于后端返回的 `expireAt` 与当前时间差计算（每秒 tick），归零后自动刷新订单详情呈现 `CANCELLED` 态，避免客户端纯本地写死 900 秒刷新页面重置。
