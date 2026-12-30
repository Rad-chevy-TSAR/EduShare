# EduShare 组员交接

## 分支和目录

克隆仓库后执行 `git switch` 并指定下表的分支名。首次开发先运行根目录 start.cmd，检查登录及负责模块的连接状态。每次提交前执行 `git status`，只提交负责的文件，合并请求目标为 dev。组长联调后合入 main。

|成员|分支|服务目录|前端 src/views 子目录|数据库|
|---|---|---|---|---|
|A|feature/user|user-service、gateway-service、edushare-common|user|edushare_user|
|B|feature/resource|resource-service|resource|edushare_resource|
|C|feature/booking|booking-service|booking|edushare_booking|
|D|feature/usage|usage-service|usage|edushare_usage|

- B 先交付资源详情和上下架，C 先交付预约校验和状态接口，D 先交付使用登记。依赖未完成时用测试替身，联调时再接真实接口。各服务已启用 OpenFeign，客户端接口放在本服务主类所在包的 client 子包。
- 服务使用独立数据库账号，账号名为 edu_ 加模块英文名。本机开发库端口 3307，演示密码见 sql/01-databases.sql。各人将建表 SQL 放本服务 resources/schema.sql，使用 IF NOT EXISTS，并设置 spring.sql.init.mode=always。不得跨库读写。
- 前端使用 src/api.js 的 api 方法，路径省略 /api。单独调页面时保持后端容器运行，在 frontend 运行 `npm run dev -- --port 5174`。后端变更先在根目录执行 `mvn package`，再执行 `docker compose up -d --build` 并指定服务名。避免同时启动同名容器服务和 IDEA 服务。
- 仅在 IDEA 调试全套后端时，先停止项目容器，执行 `docker compose up -d mysql nacos`，再逐一运行五个 Application 主类。网关运行配置添加环境变量 SERVER_PORT=18080，其余服务默认 8081 至 8084。仅限本机开发。接口测试在完整 Compose 模式执行。

## 已实现接口

请求和响应采用 JSON。成功为 HTTP 200，返回 code、message、data。请求头使用 Authorization，值为 Bearer 加空格和登录返回的 token。会话有效期 8 小时。每个账号当前只有一个角色。

|方法和路径|参数与用途|
|---|---|
|POST /api/auth/login|username、password，返回 token、user|
|POST /api/auth/logout|注销本次会话|
|GET /api/users/me|返回 id、username、name、orgId、role、enabled，兼容 userId、roles|
|PUT /api/users/me/password|oldPassword、newPassword，成功后重新登录|
|GET /api/users|管理员列表查询，页面按账号、姓名、角色、单位筛选|
|POST /api/users|username、password、name、orgId、role、enabled|
|PUT /api/users/{id}|name、orgId、role、enabled，账号不可更改，禁用或变更权限后重新登录|
|GET /api/orgs|登录后查询学院和单位，parentId 为空表示学院|
|POST /api/orgs|name、parentId，仅允许两级|
|PUT /api/orgs/{id}|仅修改 name|
|DELETE /api/orgs/{id}|仅删除没有子单位、用户的空组织。B 接入资源前需补资源引用检查|
|GET /api/resources/status、/api/bookings/status、/api/usages/status|已登录用户检查服务连接|

角色值 USER、RESOURCE、APPROVER、ADMIN。网关为 B、C、D 覆盖写入 X-User-Id、X-Org-Id、X-Role。各模块必须在后端校验角色、数据归属和所属单位，禁止直接对外暴露业务端口。内部接口不经过网关，新增前须约定服务身份校验。业务接口和状态机以 AGENTS.md 为准，未列为已实现的接口仍待开发。
