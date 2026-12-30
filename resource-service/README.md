# B 组交接 · 教学资源服务

资源服务维护设备总量、场地容量、开放时段和上下架状态。C 在提交预约前按资源 ID 读取详情，按时段计算余量。D 记录实际使用情况。各服务只访问自己的库。

## 快速接入

浏览器经过 Gateway，在本地访问 http://127.0.0.1:5173/api/resources 。请求头使用 `Authorization: Bearer <token>`，登录流程见[团队交接](../docs/HANDOFF.md)。Vue 的 `api('/resources/1')` 已自动添加前缀和登录头。网关校验身份并覆盖写入 X-Role、X-Org-Id 和 X-User-Id。业务容器不对宿主机开放端口。

服务名为 `resource-service`。下表均为对外路径。内部调用的身份校验仍需与 A、C 确认，当前未定义独立的内部写接口。请勿将服务直接暴露到公网。

|方法与路径|调用条件|请求及成功时的 data|
|---|---|---|
|GET /api/resources/status|已登录|返回服务名，只验证连接|
|GET /api/resources|已登录，可跨单位|可按下文四项条件查询，返回资源数组|
|GET /api/resources/{id}|已登录，可跨单位|返回单个资源，暂停的资源也能查到|
|GET /api/resources/categories|已登录|返回分类数组，每项含 id、name|
|POST /api/resources/categories|RESOURCE|传入 `{"name":"音响设备"}`，返回新分类|
|POST /api/resources|RESOURCE|传入完整资源表单，返回本单位新资源，默认暂停|
|PUT /api/resources/{id}|本单位 RESOURCE|替换可编辑字段，返回更新后的详情|
|PUT /api/resources/{id}/enabled|本单位 RESOURCE|传入 `{"enabled":true}` 上架或 `{"enabled":false}` 下架，返回更新后的详情|

### C 接入时先读详情

例如查询录播教室，成功响应为 HTTP 200。以下编号及数据来自初始示例库，运行时以实际响应为准。

```json
{
  "code": 200,
  "message": "成功",
  "data": {
    "id": 2, "name": "录播教室 A101", "type": "VENUE",
    "orgId": 2, "enabled": true,
    "totalStock": null, "capacity": 40,
    "openTime": "08:00:00", "closeTime": "21:00:00",
    "categoryId": 2, "categoryName": "教学场地"
  }
}
```

1. 先检查 HTTP 状态和业务结果。缺失详情或请求失败时停止新预约，不能用缓存总量推算余量。仅 `enabled=true` 的资源接受新申请。下架保留详情和已有订单。
2. 使用资源的 `orgId` 确定审批单位。ID 在 Java 中为 Long。设备为 EQUIPMENT，读取正整数 totalStock。场地为 VENUE，读取正整数 capacity 和北京时间当天的 openTime、closeTime。两类不适用字段为 null。
3. B 不返回可借数量。C 需计算申请区间内逐小时占用峰值。场地按整间独占，人数不超容量，时间不能超出开放时段。
4. 调低总量前须核对最大承诺占用与实际未归还量。C、D 尚未提供核对和并发协调方案，B 目前拒绝调低。A 删除组织前也需与 B 协商资源引用检查。场地规则变更对已有订单的处理需在联调前确认。

### 查询及维护

`GET /api/resources?name=a101&type=VENUE&categoryId=2&orgId=2` 按四个条件取交集。name 去首尾空白，按片段匹配，忽略英文大小写。type 必须为 EQUIPMENT 或 VENUE，两个编号须为正整数。省略全部条件时列出全部资源，上架优先，同状态按编号升序。没有匹配返回空数组。当前不分页。

以下分别是设备和场地的表单示例。编辑时需传完整表单，不能切换类型、转移单位或借编辑改变上架状态。

```json
{"name":"微单相机","type":"EQUIPMENT","categoryId":1,"totalStock":8}
```

```json
{"name":"录播教室 A101","type":"VENUE","categoryId":2,"capacity":40,"openTime":"08:00","closeTime":"21:00"}
```

资源名去首尾空白后为 1 至 100 个字符。分类名为 1 至 64 个字符，全校共享且唯一。新增分类立即生效，不随资源表单取消而撤销。场地只允许当天的有效时段，开始早于结束，输入精确到分钟。设备按整类上下架。

|HTTP 状态|调用方处理|
|---|---|
|400|检查类型、编号、分类、数量、时间或 enabled 的布尔类型|
|401|登录失效或未登录，重新登录|
|403|核对 RESOURCE 角色和所属单位|
|404|资源不存在，刷新列表|
|409|分类重名或记录变更，刷新后重选|
|503|依赖不可用或目前无法核对预约与未归还数量，停止提交|

## 数据和验证

`edushare_resource` 使用 [schema.sql](src/main/resources/schema.sql) 中的 resource_category 和 teaching_resource。分类外键只关联本库，org_id 保存单位编号。[data.sql](src/main/resources/data.sql) 为空表准备示例，默认实验中心为 2，非默认环境请先核对组织编号。H2 只用于测试，运行使用 MySQL 8。

从仓库根目录执行 `mvn -pl resource-service -am test`，用 [ResourceTest](src/test/java/edu/zjut/edushare/resource/ResourceTest.java) 验证。整套启动见[根目录说明](../README.md)。用 teacher 验证跨单位查询和详情，用 resource 新增暂停的设备、上架、编辑、再下架。分别验证重复分类、无效时段、越权和调低总量失败。四账号 smoke 只覆盖连接及账号流程，不能替代上述业务测试。

[答辩手册](DEFENSE.md)
