# 成员 D · 使用登记与统计交接

## 启动和分支

本地 `feature/usage` 基于 `origin/feature/booking` 的 `1689f5d`，已含 B 和 C。远端 `feature/usage` 还是初始骨架。建议先让 C 合入 dev，再提 D 的合并请求；若 C 采用压缩合并，只拣选 D 的改动到最新 dev。未修改 A/B/C 业务代码或表。根 README 的占位说明对应初始分支。

- 依赖 JDK 17、Maven、Node、Docker Desktop。使用仓库已有 OpenFeign、MyBatis、MySQL 和 Element Plus。`usage-service/pom.xml` 仅新增测试范围的 H2，沿用其他模块的 MySQL 兼容模式，测试无需学习或安装新服务。
- 在根目录的 `.env` 中设置 `BOOKING_USAGE_TOKEN` 为本机生成的非空随机值（本机已生成，不提交）。新环境可用 `node -e "console.log(require('node:crypto').randomBytes(32).toString('hex'))"` 生成值。`compose.yaml` 仅向 booking 和 usage 注入该变量。空值时拒绝登记。IDEA 运行也要给两个进程配置相同环境变量。
- 执行 `start.cmd`，或先 `mvn package`，然后 `docker compose up -d --build`。检查 `docker compose ps`，浏览器访问 `http://127.0.0.1:5173/#/usages`。演示账号见根 README。完整部署需 Nacos、网关、A 身份、B 资源、C 预约服务均正常。

## 阶段一：使用登记

`usage-service/src/main/resources/application.properties` 开启启动建表。`schema.sql` 在 edushare_usage 新建 usage_record，以 booking_id 为主键，仅存资源快照、所属单位、计划结束与实际起止时间（微秒）。不存第二份预约状态。对应 Java 文件位于 `usage-service/src/main/java/edu/zjut/edushare/usage/`。

|入口（Bearer 登录）|权限和调用|成功输出|
|---|---|---|
|POST /api/usages/{bookingId}/start|本单位 APPROVER，设备领取或场地签到，无需请求体|Booking，正常为 IN_USE|
|POST /api/usages/{bookingId}/end|本单位 APPROVER，整单归还或签退，无需请求体|Booking，正常为 COMPLETED|
|GET /api/usages/stats|仅 ADMIN，全校汇总|Statistics，含 ranking 数组|

统一返回 code、message、data。Booking 含 id（预约号）、resourceId、resourceName、type、orgId、endTime、status、actualStartTime、actualEndTime。时间是北京时间 ISO 本地时间。400 编号错误，401 未登录，403 角色、单位或服务授权不符，404 无预约，409 状态、时间或实际余量冲突，503 依赖失败。先用 `/api/usages/status` 检查连通性，它不代表内部凭证已经可用。

`controller/UsageController` 校验网关身份；`service/UsageService.register` 通过 `client/BookingClient` 携带 X-Usage-Token 和 X-Org-Id，先 GET `/internal/bookings/{id}` 再按需 POST 同路径的 `/start` 或 `/end`。C 锁资源、检查截止时间和实际占用，独占状态写权限。`model/Booking` 只接收必要字段。D 的 `mapper/UsageMapper.save` 单条 SQL 保存结果，无跨库事务。已开始或已结束的重复操作返回 C 当前快照；完成后重放开始也不会重开预约。C 成功、D 失败时统计暂缺，需重试或点击同步；未实现后台自动对账。

## 阶段二：页面、逾期与统计

`frontend/src/views/usage/Index.vue` 使用既有 `/api/bookings/unit` 展示本单位订单，支持状态、逾期和名称/编号筛选。审批员确认整单后登记，已完成订单可同步。列表的当前逾期提示使用浏览器时钟解释北京时间，最终统计以 D 服务器为准。`UsageStats.vue` 展示全校指标与排名；`model/Statistics` 和 `UsageMapper.ranking` 返回 total 累计、active 使用中、currentOverdue 当前逾期、historicalOverdue 历史逾期。每行排行另含资源 ID、名称、类型。按次数降序、资源编号升序；同一资源改名后选预约号最大那笔的快照名。当前逾期属于使用中，历史逾期只看已结束订单；严格晚于才算。下一步依赖真实登记数据和完整容器环境。

## 阶段三：复验与结果

在空白演示库、默认账号和初始化资源下运行，无其他用户同时登记。脚本会创建真实演示预约，通过公开接口操作，不写其他库。按北京时间分三次执行：

1. `node scripts/smoke.mjs` 检查四角色。`node scripts/usage.mjs prepare YYYY-MM-DD`，日期替换为未来的一天，在该日 10:00 前执行。脚本为 8 台相机和 40 人教室各申请 10:00–11:00 并审批，检查超量、重叠和提前开始被拒绝。记下两个预约号。
2. 当日 10:00 起且办理截止前运行 `node scripts/usage.mjs start 1 2`，替换成设备、场地预约号。检查师生越权、重复开始时间相同、累计和使用中各加 2。
3. `node scripts/usage.mjs end 1 2` 检查重复结束不重置时间，使用中减 2、累计不变。若在 11:00 之后执行，先看当前逾期，再核对转为历史逾期。每阶段只跑一次，重复请求已内置。

实际验证（2026-12-30）：全仓 `mvn test` 首轮 A 5、B 21、C 9、D 5 项通过，补充故障用例后 `mvn -pl usage-service -am package` D 6 项通过。`usage-service/src/test/java/edu/zjut/edushare/usage/UsageTest.java` 覆盖越权、依赖异常、写入中断重试、乱序、精度、排名及等时不逾期。C 的 BookingTest 覆盖相邻、跨天峰值、并发、拒绝取消释放、过期和实际库存。前端生产构建通过，有打包体积提示。

本机独立 MySQL 8、五个 Java 服务、静态服务地址和 Vite 下，四账号冒烟与三阶段脚本通过。仅联调时从仓库外注入 C 测试时钟，模拟 2026-12-29 08:01、10:05:13.123456、11:03:27.987654；D 使用真实北京时间。因此此轮开始后两单即显示当前逾期，结束后累计 2、使用中 0、历史逾期 2。已恢复正常时钟。`docker compose config -q` 通过；Docker Desktop 的 dockerInference 本地通信文件无法访问，`start.cmd` 和 Compose 启动未完成，容器、Nacos、浏览器逐按钮操作未验收。答辩重点见 [源码手册](D-答辩.md)。
