# 成员 C 答辩手册：从一张预约单讲起

演示顺序见[接口和操作说明](README.md)。建议先在页面申请，再对照下面 8 段 Java 源码。以下相对路径均从 [booking 包](src/main/java/edu/zjut/edushare/booking) 开始。先遮住解释，用自己的话说出输入、判断和输出，再看答案。

|核心功能|调用顺序与返回|重点段落|
|---|---|---|
|申请、查余量|ApplyDialog.vue → BookingController → BookingService.prepare → B 详情 → BookingRules → BookingMapper。查余量返回整数；申请另写一行 PENDING，返回带 id 的预约。|1、2、3|
|记录、审批、取消|Index.vue → BookingController → BookingService.mine/unit/review/cancel → BookingMapper。列表按本人或资源单位过滤；动作返回新状态。|4、5、6|
|到期与使用状态|InternalController 验证服务凭证 → BookingService.locked/start/end → BookingMapper。输入预约号和审批单位；返回原始操作时间。|4、7、8|

基础语法只记一次：long 是整数，Long、Integer 允许为 null，boolean 只有真和假。LocalDateTime 表示日期加时间。List 是多条记录，for 循环每次取其中一条。if 判断条件，&& 表示都要满足，|| 表示任意一个满足，! 表示取反。return 结束方法并交回结果；throw 在不满足规则时终止操作。MyBatis 的 #{参数名} 会绑定方法传入的值。

## 1. 先锁定再检查

[service/BookingService.java](src/main/java/edu/zjut/edushare/booking/service/BookingService.java) · prepare，由 apply 和 available 调用。

~~~java
        mapper.ensureControl(resourceId);
        mapper.lockResource(resourceId);
        Resource resource = resources.detail(resourceId);
        if (!resource.enabled()) throw new ResponseStatusException(CONFLICT, "该资源已暂停预约");
        LocalDateTime now = clock.now();
        BookingRules.checkTime(start, end, now);
        mapper.expireResource(resourceId, now);
~~~

1. resourceId 来自表单，只是资源编号。首次预约也要先创建一条可锁定的控制行。
2. Mapper 的 SELECT ... FOR UPDATE 锁住这条记录。同资源的第二笔请求需等上一个事务结束。
3. 调 B 的资源详情，获取真实单位、类型和上限。查询失败会停止申请。
4. 检查是否上架，暂停时返回 409。
5. 读取服务器北京时间，避免使用前端电脑的时钟。
6. 因为等锁和远程调用需要时间，再检查一次是否仍是未来整点。
7. 先处理过期订单，再查占用。外层 apply 的事务一直持续到写入完成，查余量本身不保留名额。

## 2. 相邻和重叠

[mapper/BookingMapper.java](src/main/java/edu/zjut/edushare/booking/mapper/BookingMapper.java) · overlaps。

~~~java
    @Select("SELECT start_time,end_time,quantity FROM booking WHERE resource_id=#{resourceId} " +
            "AND status IN ('PENDING','APPROVED','IN_USE') AND start_time<#{end} AND end_time>#{start}")
    List<Booking> overlaps(long resourceId, LocalDateTime start, LocalDateTime end);
~~~

1. 只取同一资源的开始、结束和数量。下划线列名自动映射到 Java 小驼峰属性。
2. 限制三个有效状态。已有订单必须开始得早于本次结束，同时结束得晚于本次开始。10 点结束与 10 点开始不冲突。
3. 返回列表。场地只要列表非空就被占用；设备还要继续计算数量。场地人数与容量、开放时间在 BookingRules 中另查。

## 3. 设备某一小时占了几台

[service/BookingRules.java](src/main/java/edu/zjut/edushare/booking/service/BookingRules.java) · occupiedAt，调用者为 remaining。

~~~java
        int total = 0;
        for (Booking order : orders) {
            if (!hour.isBefore(order.startTime) && hour.isBefore(order.endTime)) {
                total += order.quantity;
            }
        }
        return total;
~~~

1. 每算一个整点，计数器都从 0 开始。
2. 遍历第 2 段查询得到的订单。
3. 判断该小时是否大于等于开始且小于结束。
4. 满足条件就累加台数，而不是累加订单数。
5. 结束当前条件判断。
6. 循环到下一笔，所有记录处理完才退出。
7. 返回该小时占用量。remaining 先看申请开始，再看区间内各笔订单开始的整点；其余小时没有新增订单，数量不可能更大。用总量减最大值。

易错例：总量 8，22–24 点借 3 台，次日 0–2 点借 4 台，申请 23–次日 1 点还能借 4 台。若另一单 23–次日 1 点借了 2 台，峰值变 6，余量变 2。

## 4. 修改任何订单前再读一次

[service/BookingService.java](src/main/java/edu/zjut/edushare/booking/service/BookingService.java) · locked。

~~~java
        Long resourceId = mapper.resourceOf(id);
        if (resourceId == null) throw new ResponseStatusException(NOT_FOUND, "预约不存在");
        mapper.lockResource(resourceId);
        mapper.expireResource(resourceId, clock.now());
        return mapper.get(id);
~~~

1. id 是预约号，通过预约号找到对应资源号。两个编号作用不同。
2. 没有找到订单则报 404。
3. 和新申请使用同一条资源控制行，保证同资源按顺序处理。
4. 待审批到开始时、已通过到截止时才变 EXPIRED。业务拒绝时也应保留到期更新，数据库写入失败仍需回滚。
5. 在锁内读最新状态和审批记录。READ_COMMITTED 表示能读到等锁期间其他事务已提交的修改。

## 5. 审批决定与记录一起写

[service/BookingService.java](src/main/java/edu/zjut/edushare/booking/service/BookingService.java) · review。进入这里前，控制器已检查角色，服务已检查资源单位和 PENDING 状态。

~~~java
        if (!form.approved() && reason.isBlank()) throw new ResponseStatusException(BAD_REQUEST, "拒绝时请填写原因");
        String next = form.approved() ? "APPROVED" : "REJECTED";
        LocalDateTime now = clock.now();
        checkUpdated(mapper.change(id, "PENDING", next, now));
        mapper.review(id, reviewerId, form.approved(), reason, now);
        return mapper.get(id);
~~~

1. 拒绝并且理由为空时报 400。reason 已去除两端空白。
2. 条件为真时取问号后面的 APPROVED，否则取冒号后面的 REJECTED。
3. 读取一次时间，状态变更和审批记录用同一时间。
4. 只有仍待审批且尚未开始的订单能更新。checkUpdated 要求刚好更新 1 行。
5. 写入审批人编号、决定、原因、时间。reviewerId 来自网关；审批表以预约号为主键，不能重复插入。插入失败时事务撤回状态变更。
6. 返回带审批人和原因的最新订单。拒绝后不再命中第 2 段的查询。

## 6. 本人取消

[service/BookingService.java](src/main/java/edu/zjut/edushare/booking/service/BookingService.java) · cancel。

~~~java
        if (order.userId != userId) throw new ResponseStatusException(FORBIDDEN, "只能取消本人的预约");
        if (!order.status.equals("PENDING") && !order.status.equals("APPROVED")) {
            throw new ResponseStatusException(CONFLICT, "当前状态不能取消");
        }
        checkUpdated(mapper.change(id, order.status, "CANCELLED", clock.now()));
        return mapper.get(id);
~~~

1. 数据库申请人和登录用户比较，后者是 long，按数值比较。不能把请求体里的用户号当身份。
2. 既不待审批、又未处于已通过状态才拦截。这里不能写成 ||。
3. 状态不对时报 409。
4. 结束判断。
5. 按原状态和开始时间更新。即使审批通过，到开始时刻也不能取消。
6. 返回修改后的预约。取消不删除原记录，原审批仍可查。

## 7. 发放前再查实际占用

[service/BookingService.java](src/main/java/edu/zjut/edushare/booking/service/BookingService.java) · start。

~~~java
        if (order.actualStartTime != null) return order;
        if (!order.status.equals("APPROVED") || clock.now().isBefore(order.startTime)) {
            throw new ResponseStatusException(CONFLICT, "预约未通过或不在办理时段内");
        }
        long inUse = mapper.inUse(order.resourceId);
~~~

1. 有首次领取或签到时间就直接返回。不重新发放，也不覆盖时间。
2. 只有已通过且到达开始时间才可继续；第 4 段已经处理了截止失效。
3. 不满足条件返回 409。
4. 结束判断。
5. SQL 汇总同资源的全部 IN_USE，包括计划已结束但实际未归还的订单。场地只要非零就拒绝；设备要求 inUse 加本单数量不超过 B 返回的当前总量。最终 UPDATE 再次检查开始时间 ≤ 现在 < 截止时间。

## 8. 整单结束

[service/BookingService.java](src/main/java/edu/zjut/edushare/booking/service/BookingService.java) · end。

~~~java
        Booking order = locked(id);
        checkOrg(order, orgId);
        if (order.actualEndTime != null) return order;
        checkUpdated(mapper.end(id, clock.now()));
        return mapper.get(id);
~~~

1. 用预约编号锁定对应资源并查最新订单。
2. 核对 D 传来的审批员单位是否与资源单位一致。
3. 已经结束时返回原数据，D 可补录首次操作时间。
4. 只让 IN_USE 变为 COMPLETED，同时写入实际结束时间。超时仍能归还。
5. 把最新记录交给 D。若跨服务调用中断，D 先查询 C，不能用补录时刻冒充首次时间。

## 课堂抽查（先回答再对照）

**申请与余量**

1. 基础：resourceId、userId、orgId 分别来自哪里？答：资源选择、网关验证的登录信息、B 返回的资源所属单位。
2. 基础：为什么 9–10 点与 10–11 点能相邻？答：结束时刻不属于前一单。SQL 使用严格小于和大于。
3. 基础：库存 8，9–11 点借 3，10–12 点借 4，9–12 点还能借多少？答：峰值 7，还能借 1。
4. 追问：为什么提交时还查一次？答：页面显示余量后别人可能下单，所以必须在同一个事务里锁定、复查和插入。
5. 改代码：用途改为最多 100 字要看哪些位置？答：后端 apply 校验和提示、前端 maxlength、接口说明与边界测试。原有 300 字历史记录保留。

**记录、审批与取消**

1. 基础：谁看得到我的预约？答：本人通过 mine 查询，本单位资源的审批员通过 unit 查询；这里的单位是资源所属单位。
2. 基础：审批通过后再取消，审批记录会消失吗？答：不会，booking.status 改变，booking_review 仍保留。
3. 基础：审批更新影响 0 行能继续写记录吗？答：不能，checkUpdated 抛出 409。
4. 追问：隐藏按钮就够了吗？答：不够，后端还要查角色、本人或资源所属单位、原状态和时间。
5. 改代码：审批员希望默认看全部记录怎么做？答：Index.vue 中 filter 初始化为空字符串，后端仍只返回本单位数据。

**到期与使用**

1. 基础：开始 9 点，结束 10 点，宽限 90 分钟，几点截止？答：10 点，10 点整不可办理。
2. 基础：逾期没归还是什么状态？答：仍是 IN_USE，逾期由 D 另行判断。
3. 基础：重复归还会刷新结束时间吗？答：不会。actualEndTime 有值就直接返回。
4. 追问：计划库存够，为什么仍不能领取？答：上批设备可能逾期，实际可发量还要减去所有未归还量。
5. 改代码：宽限改为 15 分钟怎么做？答：设置 BOOKING_GRACE_MINUTES=15 并重启。新订单按配置计算，已有订单使用原 deadline。补测开始后第 14 分钟和正好第 15 分钟。
