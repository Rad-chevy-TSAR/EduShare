# B 资源管理答辩手册

演示时先用 teacher 查询录播教室并打开详情，再用 resource 新增一条暂停的设备，核对总量后上架。最后说明 B 提供资源总量，C 按时段计算可预约量，D 记录实际使用。接口示例和联调边界见[交接说明](README.md)。

下面八段摘自当前源码。抽查时先遮住讲解，说清输入、判断、数据变化和返回结果，再对照答案。

## 1. load 如何处理快速切换条件

[Index.vue 第 90–92 行](../frontend/src/views/resource/Index.vue#L90-L92)

```js
    const rows = await api('/resources' + (params.size ? '?' + params : ''))
    // 连续切换条件时，仅最后一次查询可以更新列表。
    if (current === requestId) items.value = rows
```

URLSearchParams 只携带已填写条件。api 自动加 /api 和登录头，返回 data 数组。每次请求都有递增序号，响应回来时只有最后一次请求能替换卡片，避免旧结果覆盖新选择。

## 2. search 如何组合查询

[ResourceMapper.java 第 25–38 行](../resource-service/src/main/java/edu/zjut/edushare/resource/mapper/ResourceMapper.java#L25-L38)

```java
    @Select("<script>" + QUERY + """
        <where>
            <if test="name != null and name.length() > 0">
                AND LOCATE(LOWER(#{name}), LOWER(r.name)) > 0
            </if>
            <if test="type != null">AND r.type = #{type}</if>
            <if test="categoryId != null">AND r.category_id = #{categoryId}</if>
            <if test="orgId != null">AND r.org_id = #{orgId}</if>
        </where>
        ORDER BY r.enabled DESC, r.id
        </script>
        """)
    List<Resource> search(@Param("name") String name, @Param("type") String type,
                          @Param("categoryId") Long categoryId, @Param("orgId") Long orgId);
```

Controller.list 接收四个可选参数，Service.list 先检查类型和编号。Mapper 只拼接非空条件，where 去除开头多余的 AND。LOCATE 返回子串位置，正数代表命中。编号用 Long，省略参数时为 null。SQL 保留暂停资源，上架优先。

## 3. detail 如何区分暂停和不存在

[ResourceService.java 第 22–31 行](../resource-service/src/main/java/edu/zjut/edushare/resource/service/ResourceService.java#L22-L31)

```java
    public Resource detail(long id) {
        if (id <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "资源编号必须为正整数");
        }
        // 暂停后仍需保留详情，预约服务根据 enabled 判断能否新约。
        Resource resource = resources.get(id);
        if (resource == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "资源不存在");
        }
        return resource;
```

路径编号必须为正。get 按主键联查本库分类，查无记录才返回 404。暂停资源照常返回，调用方从 enabled 判断能否新约。totalStock 和 capacity 使用 Integer，允许不适用的字段为 null。

## 4. submit 如何提交两种资源

[ResourceEditor.vue 第 43–61 行](../frontend/src/views/resource/ResourceEditor.vue#L43-L61)

```js
  const body = { name: f.name.trim(), type: f.type, categoryId: f.categoryId }
  if (!body.name || !body.categoryId) return ElMessage.warning('请填写名称并选择分类')
  if (f.type === 'EQUIPMENT') {
    if (!f.totalStock) return ElMessage.warning('请填写设备总量')
    if (originalStock.value && f.totalStock < originalStock.value) {
      return ElMessage.warning('暂时无法核对已预约和未归还数量，不能调低设备总量')
    }
    body.totalStock = f.totalStock
  } else {
    if (!f.capacity || !f.openTime || !f.closeTime || f.openTime >= f.closeTime) {
      return ElMessage.warning('请填写容量，结束时间须晚于开始时间')
    }
    body.capacity = f.capacity
    body.openTime = f.openTime
    body.closeTime = f.closeTime
  }
  busy.value = true
  try {
    const saved = f.id ? await api('/resources/' + f.id, 'PUT', body) : await api('/resources', 'POST', body)
```

表单只传业务字段。设备提交总量，场地提交容量及起止时间。固定宽度 HH:mm 可直接比较先后。新增用 POST，编辑用 PUT。前端提示改善操作体验，后端仍会独立校验。

## 5. addCategory 如何避免重复分类

[ResourceService.java 第 85–92 行](../resource-service/src/main/java/edu/zjut/edushare/resource/service/ResourceService.java#L85-L92)

```java
    public Category addCategory(String role, String name) {
        requireManager(role);
        try {
            resources.addCategory(checkedName(name, 64));
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "分类名称已存在，请直接选择");
        }
        return resources.category(resources.insertedId());
```

先核对 RESOURCE 角色，再清理名称并限制长度。分类名有数据库唯一约束，同时提交同名分类也只有一次成功。重复键映射为 409。事务内用当前连接的自增编号回查分类，前端选中新编号。

## 6. lockOwnedResource 如何校验所属单位

[ResourceService.java 第 47–52 行](../resource-service/src/main/java/edu/zjut/edushare/resource/service/ResourceService.java#L47-L52)

```java
    private Resource lockOwnedResource(long id, long orgId) {
        if (id <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "编号必须为正整数");
        Long owner = resources.lockOwner(id);
        if (owner == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "资源不存在");
        if (owner != orgId) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "只能维护本单位的资源");
        return detail(id);
```

调用方 save 和 setEnabled 均已开启本地事务。lockOwner 以 FOR UPDATE 锁定资源行，返回 Long 类型的所属单位。与网关提供的 long orgId 比较时会拆箱。外单位返回 403，单位一致才读取详情。跨单位查询不经过该写入检查。

## 7. save 如何区分新增和编辑

[ResourceService.java 第 121–136 行](../resource-service/src/main/java/edu/zjut/edushare/resource/service/ResourceService.java#L121-L136)

```java
    public Resource save(Long id, String role, long orgId, ResourceForm form) {
        requireManager(role);
        if (id == null) {
            resources.insert(validate(form), orgId);
            return detail(resources.insertedId());
        }
        Resource current = lockOwnedResource(id, orgId);
        if (!current.type().equals(form.type())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "不能修改资源类型");
        }
        ResourceForm checked = validate(form);
        if (current.totalStock() != null && checked.totalStock() < current.totalStock()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "暂时无法核对已预约和未归还数量，不能调低设备总量");
        }
        resources.update(id, orgId, checked);
```

新增时 id 为空，validate 校验分类、正整数和互斥字段，insert 写入网关单位及 FALSE，随后回查。编辑先锁行，禁止切换类型。降低总量需要预约峰值和实际未归还量，当前返回 503，整次编辑均不落库。正常更新不改变单位和上架状态，最后回查详情。

## 8. setEnabled 为什么传目标值

[ResourceService.java 第 56–64 行](../resource-service/src/main/java/edu/zjut/edushare/resource/service/ResourceService.java#L56-L64)

```java
    public Resource setEnabled(long id, String role, long orgId, boolean enabled) {
        requireManager(role);
        Resource current = lockOwnedResource(id, orgId);
        // 重复提交相同目标状态不反转开关。写入时再次限定单位，防止误改。
        if (current.enabled() == enabled) return current;
        if (resources.setEnabled(id, orgId, enabled) != 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "资源已变更，请刷新后重试");
        }
        return detail(id);
```

先验证角色与单位。重复请求同一目标值直接返回，避免网络重试把状态翻回去。更新语句同时按 id 和 org_id 定位，只写 enabled。影响行数异常时返回 409。下架不删除资源或订单。

## 模拟抽查

|题目|参考答案|
|---|---|
|基础题：为什么设备的 capacity 为 null？|该属性只适用于场地，零会被误读为有效容量。|
|业务题：8 台设备中有 3 台已预约，能否直接显示 5 台可用？|还需知道申请时段和每小时同时占用峰值。B 只展示总量，时段计算归 C。|
|权限题：普通师生能查看外单位详情，为什么不能修改？|读接口面向已登录用户，写接口额外核对角色及数据库中的资源单位。|
|修改题：要增加上架状态筛选，如何区分未选和下架？|前端显式判断布尔值，避免丢掉 false。Controller、Service、Mapper 传可空 Boolean，只在非 null 时加入条件，补测未选、true、false 三种情况。|
|联调题：为什么不能先调低总量再检查预约？|已承诺数量可能超过新总量。要先协商占用检查和并发保护，查询失败时保持原值。|

## 演示前自检

从仓库根目录运行 `mvn -pl resource-service -am test`。重点看 ResourceTest 中的 editingPausedResourcePreservesOwnerAndStatus、failedReductionDoesNotChangeOtherFields、searchByNameAndAllFilters。服务刚重启若遇到 503，先看 Nacos 注册记录，再重试连接检查。
