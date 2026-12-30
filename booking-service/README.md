# 成员 C：预约与审批

[前端页面](../frontend/src/views/booking/Index.vue) · [提交表单](../frontend/src/views/booking/ApplyDialog.vue) · [服务逻辑](src/main/java/edu/zjut/edushare/booking/service/BookingService.java) · [答辩手册](DEFENSE.md)

## 启动和演示

本分支已包含 dev 中 B 的资源服务。运行环境见[项目说明](../README.md)。在仓库根目录运行启动脚本，访问 http://127.0.0.1:5173/#/bookings 。正常启动使用 MySQL 和 Nacos；只跑自动化测试无需 Docker。

~~~powershell
.\start.cmd
# 只运行 C 的测试：
mvn -pl booking-service -am test
~~~

1. 用 teacher 登录，进入“预约管理 → 新建预约”。演示库的微单相机总量为 8。选明天 09:00–10:00、8 台，填写用途，提交后应是待审批。再查同一时段余量为 0。试约 10:00–11:00，应允许相邻预约。
2. 选录播教室 A101，明天 09:00–10:00、40 人，提交。同一时段即使只来 1 人也不能再申请。场地开放 08:00–21:00，不能跨天。
3. 在另一浏览器或隐私窗口用 approver 登录，审批页默认只看待审批。通过场地，拒绝相机，填写“设备维修”。切换“全部状态”或展开记录核对。teacher 刷新，核对拒绝原因，取消已通过的场地，两种资源均应恢复余量。
4. 初始账号密码、修改密码及启动检查见根目录说明。若无演示资源，先由 B 的资源管理员上架资源。实际可选数据以 B 返回为准。

## 给前端和组员的接口表

浏览器统一走网关，带 Authorization: Bearer <token>。网关校验后覆盖 X-User-Id、X-Org-Id、X-Role。身份不从 JSON 获取。前端调用 api 时省略 /api。成功 HTTP 200，响应为 {"code":200,"message":"成功","data":...}。时间是北京时间、本地 ISO 格式，不附时区。ID 使用 Long。

|方法、路径|角色|参数|成功时 data|
|---|---|---|---|
|GET /api/bookings/status|已登录|无|booking-service|
|GET /api/bookings/available|USER|查询参数 resourceId、startTime、endTime|设备为可借数，场地为 1 或 0；查询不占名额|
|POST /api/bookings|USER|下方申请 JSON|新预约，id 为预约号，status=PENDING|
|GET /api/bookings/mine|USER|无|本人的预约数组，按编号倒序|
|POST /api/bookings/{id}/cancel|USER|无请求体|本人预约，status=CANCELLED|
|GET /api/bookings/unit|APPROVER|无|本单位资源的预约数组，包含历史|
|POST /api/bookings/{id}/review|APPROVER|approved 布尔值、reason 字符串|本单位预约，status=APPROVED 或 REJECTED|

示例时间需替换为未来整点。设备只传 quantity，场地只传 people，均为正整数。用途去掉两端空白后为 1–300 字。拒绝原因必填，审批意见最多 300 字。

~~~json
{"resourceId":1,"startTime":"2030-01-02T09:00:00","endTime":"2030-01-02T11:00:00","purpose":"录课","quantity":2}
~~~
~~~json
{"resourceId":2,"startTime":"2030-01-02T09:00:00","endTime":"2030-01-02T11:00:00","purpose":"公开课","people":35}
~~~
~~~json
{"approved":false,"reason":"教室检修"}
~~~

完整返回字段见 [Booking.java](src/main/java/edu/zjut/edushare/booking/model/Booking.java)。除申请字段外，含 id、userId、resourceName、type、orgId、status、createdAt、deadline，以及可空的 reviewerId、approved、reason、reviewedAt、actualStartTime、actualEndTime。审批结果和后续取消状态分别保存。

|失败状态|示例和处理|
|---|---|
|400|缺时间、非整点、数量非正整数、超容量、拒绝无原因：修改输入|
|401|网关未验证登录：重新登录|
|403|角色不对、取消别人的订单、跨单位审批、内部调用未授权|
|404|预约或资源不存在：核对 ID|
|409|库存不足、场地冲突、暂停、非法状态、超出办理时段：刷新后重选|
|503|B 服务不可用或资源数据不完整：停止提交，稍后重试|

## 服务间调用

**B → C 提供资源信息。** C 用 OpenFeign 调用 resource-service 的 GET /api/resources/{id}。读取 id、name、orgId、type、enabled 及 totalStock 或 capacity、openTime、closeTime。申请时把资源名称、类型和所属单位存到订单中。资源暂停不删除预约；发放设备时再查 B 的当前总量。当前 B 禁止降低设备总量；本模块没有开放跨服务调低库存操作。

**D → C 办理使用。** 服务名 booking-service，端口 8083，内部接口不走网关。D 先验证操作人是 APPROVER，再传两个请求头：X-Org-Id 为网关验证的审批员单位，X-Usage-Token 为 C、D 单独约定的服务凭证。不要转发浏览器提供的服务凭证。C 默认未配置，内部请求返回 403。两端在运行环境设置同一个非空 BOOKING_USAGE_TOKEN，勿写入仓库或前端。现有 compose.yaml 没有转发该变量；组长联调时可在根目录另建本地 compose.override.yaml：

~~~yaml
services:
  booking-service:
    environment:
      BOOKING_USAGE_TOKEN: ${BOOKING_USAGE_TOKEN:?required}
      BOOKING_GRACE_MINUTES: ${BOOKING_GRACE_MINUTES:-0}
  usage-service:
    environment:
      BOOKING_USAGE_TOKEN: ${BOOKING_USAGE_TOKEN:?required}
~~~

|方法与路径|请求与返回|
|---|---|
|GET /internal/bookings/{id}|无请求体，查本单位的一笔预约，含资源、申请人、计划时间和首次操作时间|
|POST /internal/bookings/{id}/start|无请求体，办理领取或签到；首次成功返回 IN_USE 和 actualStartTime|
|POST /internal/bookings/{id}/end|无请求体，整单归还或签退；首次成功返回 COMPLETED 和 actualEndTime|

D 按返回的 id 作为唯一 bookingId 保存使用记录。若 C 成功后 D 落库失败，先 GET 查询，用原始时间补录。重复 start 或 end 不会覆盖已有时间，返回当前状态；已完成后重试 start 仍返回 COMPLETED。逾期由 D 比较实际结束与 endTime，或在 IN_USE 时比较当前时间与 endTime。D 的持久化和统计需由 D 实现。

## 数据与验收边界

- [schema.sql](src/main/resources/schema.sql) 在 edushare_booking 建 booking（预约单与首次操作时间）、booking_control（每个资源一行）、booking_review（每单最多一条审批记录）。仅建缺失表，不插演示订单，不读其他库。配置见 [application.properties](src/main/resources/application.properties)。
- PENDING、APPROVED、IN_USE 占用计划区间 [开始, 结束)。开始前可通过、拒绝或本人取消；待审批到开始、已通过到办理截止均变 EXPIRED。按查询和操作触发失效，无需后台任务。宽限分钟数默认 0，表示以预约结束为限；设置正数后取开始加宽限与结束中较早者，提交时存入 deadline。截止时刻不可办理。
- 使用登记独立核对所有 IN_USE 记录，含逾期未归还。完成、取消、拒绝、失效保留历史并释放占用。只锁本库对应资源行，不能跨库锁住 B 的配置，跨服务变更策略需共同维护。
- [BookingTest](src/test/java/edu/zjut/edushare/booking/BookingTest.java) 用 H2 的 MySQL 兼容模式隔离测试数据；pom 仅加了团队已用的 H2 测试依赖，不增加运行时组件。用模拟时间测试到期和逾期，用两个线程检查最后一份余量只能成功一次。H2 不能代替实际 MySQL 并发验证。
