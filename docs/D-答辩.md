# 成员 D · 八段源码答辩手册

练习时先遮住解释和答案，逐行讲出输入、判断、数据库变化和输出，再核对。共同基础：Long 可以为 null，long 不可以；MyBatis 的 `#{参数}` 绑定值，Result.ok 将返回对象包装为统一成功响应。

## 一、领取、签到与归还、签退

审批员选择本单位一单 → 页面提交预约号、操作 → 网关覆盖身份 → Controller 验角色 → Service 查 C 并按需变更 → Mapper 写 D 库 → 返回含首次时间的 Booking。设备和场地共用入口，C 分别检查实际库存和未签退场地。

### 1. 身份门槛

`usage-service/src/main/java/edu/zjut/edushare/usage/controller/UsageController.java` · `require`

```java
    private void require(Long userId, String role, String expected) {
        if (userId == null || userId <= 0) throw new ResponseStatusException(UNAUTHORIZED, "请先登录");
        if (!expected.equals(role)) throw new ResponseStatusException(FORBIDDEN, "无权执行该操作");
```

- 第 20 行：userId 和 role 来自网关请求头，expected 是入口要求的角色。
- 第 21 行：身份缺失或非正数返回 401，业务方法尚未执行。
- 第 22 行：传入角色和要求不符返回 403。登记要求 APPROVER，统计要求 ADMIN。

### 2. 按原状态选择操作

`usage-service/src/main/java/edu/zjut/edushare/usage/service/UsageService.java` · `register`

```java
        Booking order = request(id, orgId, null);
        if (start && "APPROVED".equals(order.status())) {
            order = request(id, orgId, "start");
        } else if (!start && "IN_USE".equals(order.status())) {
            order = request(id, orgId, "end");
        } else if (!"COMPLETED".equals(order.status()) && !(start && "IN_USE".equals(order.status()))) {
            throw new ResponseStatusException(CONFLICT, "当前预约状态不能办理此操作");
```

- 第 34 行：null 代表只查详情。id 来自路径，orgId 来自网关。
- 第 35 行：布尔值 start 为真且已通过才请求开始。
- 第 36 行：C 在资源锁内核实时段和实际占用，返回首次领取或签到时间。
- 第 37 行：结束操作只在使用中发起。
- 第 38 行：C 将整单改成已完成，返回含起止时间的快照。
- 第 39 行：已完成的重放、使用中的重复开始可以直接同步，其他情况不合法。
- 第 40 行：抛出 409，不写使用表。

### 3. 单位归属复核

`usage-service/src/main/java/edu/zjut/edushare/usage/service/UsageService.java` · `request`

```java
        if (!Long.valueOf(orgId).equals(result.data().orgId())) {
            throw new ResponseStatusException(FORBIDDEN, "只能办理本单位资源");
        }
        return result.data();
```

- 第 73 行：每次远端返回都用审批员单位与资源所属单位按值比较，不能拿申请人单位替代。
- 第 74 行：发现不一致即拒绝，防止跨单位补录。
- 第 75 行：结束拒绝分支。
- 第 76 行：把已核对的 Booking 返回上层。

### 4. 乱序与补录

`usage-service/src/main/java/edu/zjut/edushare/usage/mapper/UsageMapper.java` · `save`

```sql
        INSERT INTO usage_record (booking_id, resource_id, resource_name, type, org_id,
                                  end_time, actual_start_time, actual_end_time)
        VALUES (#{id}, #{resourceId}, #{resourceName}, #{type}, #{orgId},
                #{endTime}, #{actualStartTime}, #{actualEndTime})
        ON DUPLICATE KEY UPDATE actual_end_time = COALESCE(actual_end_time, #{actualEndTime})
```

- 第 13 行：booking_id 是主键，保存资源快照和单位。
- 第 14 行：保留计划结束时间作逾期基准，以及两个实际时间。
- 第 15 行：按上面列顺序绑定 C 返回的预约及资源字段。
- 第 16 行：使用首次操作时间，不用重试时刻；尚未结束时最后一项为空。
- 第 17 行：主键冲突时取第一个非空结束时间。开始时间永不覆盖，迟到的开始响应也不能撤销归还。

**易错点**：本地事务无法撤回 C 已提交的发放。D 写入失败要查原预约补录，不能要求再领一次。

**抽查与参考答案**

1. 基础：设备借 8 台要写几行？一行，主键是预约编号，不按单台拆分。
2. 追问：场地结束时 D 中没有开始行怎么办？从 C 的完整快照一次插入两项时间，不能伪造开始时间。
3. 修改：要把办理宽限期设成 30 分钟改哪里？由 C 设置 BOOKING_GRACE_MINUTES，截止取开始加 30 分钟和计划结束的较早者，D 不另建倒计时规则。

## 二、逾期判断、次数与排行

审批员查看本单位列表提示；管理员请求 stats → Service 传入北京当前时间 → Mapper 按资源分组 → Service 汇总 → UsageStats.vue 展示。输入只含已开始预约，未领取的已审批单不在表内。

### 5. 页面逾期提示

`frontend/src/views/usage/Index.vue` · `overdue`

```js
function overdue(row) {
  if (!row.actualStartTime) return false
  return row.actualEndTime ? row.actualEndTime > row.endTime : now.value > instant(row.endTime)
```

- 第 21 行：row 是 C 的本单位订单。
- 第 22 行：未实际开始的订单不计逾期。
- 第 23 行：已结束时比较统一格式的本地时间；否则把计划结束按东八区转成毫秒，与浏览器时钟比较。此处只控制标签。

### 6. 资源维度计数

`usage-service/src/main/java/edu/zjut/edushare/usage/mapper/UsageMapper.java` · `ranking`

```sql
            SELECT resource_id, MAX(booking_id) AS sample_id, COUNT(*) AS total,
                   SUM(CASE WHEN actual_end_time IS NULL THEN 1 ELSE 0 END) AS active,
                   SUM(CASE WHEN actual_end_time IS NULL AND #{now} > end_time THEN 1 ELSE 0 END) AS current_overdue,
                   SUM(CASE WHEN actual_end_time > end_time THEN 1 ELSE 0 END) AS historical_overdue
            FROM usage_record GROUP BY resource_id
        ) t JOIN usage_record r ON r.booking_id = t.sample_id
        ORDER BY t.total DESC, r.resource_id
```

- 第 25 行：同一资源合并，最大预约号用于回查显示名。主键防重，因此 COUNT(*) 即使用次数。
- 第 26 行：未结束计为使用中，CASE 每行贡献 1 或 0。
- 第 27 行：仅未结束且北京当前时间严格晚于计划结束才计当前逾期。
- 第 28 行：有实际结束且晚于计划才计历史逾期；NULL 比较不为真。
- 第 29 行：按资源 ID 分组，不因同名合并不同资源。
- 第 30 行：通过主键连接样本行，取名称和类型，每组返回一条。
- 第 31 行：次数从多到少，相同次数按资源 ID 升序。

### 7. 全校汇总

`usage-service/src/main/java/edu/zjut/edushare/usage/service/UsageService.java` · `stats`

```java
        long total = 0, active = 0, current = 0, history = 0;
        for (Statistics.Rank row : rows) {
            total += row.total();
            active += row.active();
            current += row.currentOverdue();
            history += row.historicalOverdue();
        }
        return new Statistics(total, active, current, history, rows);
```

- 第 86 行：四个 long 计数器从零开始，空表也能返回全零。
- 第 87 行：逐项读取已排好序的 Rank。
- 第 88 行：累加各资源使用次数。
- 第 89 行：累加未结束次数。
- 第 90 行：累加当前逾期，已包含在使用中。
- 第 91 行：累加已结束的历史逾期。
- 第 92 行：遍历完成。
- 第 93 行：返回四个计数和原排行列表，不再查询第二次。

### 8. 汇总权限

`usage-service/src/main/java/edu/zjut/edushare/usage/controller/UsageController.java` · `stats`

```java
            @RequestHeader(value="X-Role", required=false) String role) {
        require(userId, role, "ADMIN");
        return Result.ok(service.stats());
```

- 第 36 行：从网关获取角色，缺失时交给 require 统一判断。
- 第 37 行：只允许 ADMIN；审批员不能利用登记权限读取全校数据。
- 第 38 行：通过校验后调用统计服务，结果交给前端指标卡和排行表。

**易错点**：逾期是时间判断，不是新状态。当前逾期不能加到使用中后再计算总数。数据库故障应报 503，不能返回零使用。

**抽查与参考答案**

1. 基础：刚好 11:00 归还计划 11:00 结束的设备算逾期吗？不算，判断用严格大于。
2. 追问：两个资源同名会合并吗？不会，按 resource_id 分组；同一 ID 改名也只算一组。
3. 修改：只展示前五名时能否直接在现有 SQL 加 LIMIT 5？不能，汇总会漏掉其他资源。保留完整统计，只在展示排行时取前五项。
