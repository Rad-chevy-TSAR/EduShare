# EduShare 高校教学资源共享与预约管理平台

当前版本完成 A 的用户、组织、权限与部署。B、C、D 各有独立服务、数据库和页面入口，仅提供连接检查，尚不能预约、审批或借还。

## Windows 启动

准备 JDK 17、Maven 3.8.6 或更高版本、Node.js 22/24、Docker Desktop（Linux 容器）。在 IDEA 打开根目录并按 Maven 导入，项目 SDK 选 17。启动 Docker Desktop 后，在项目根目录运行：

```powershell
.\start.cmd
```

首次运行需联网下载依赖和镜像。脚本执行 Maven 测试和打包、npm ci、前端构建、Compose 启动及登录入口检查。访问 http://127.0.0.1:5173 。修改代码后重新运行脚本。已有构建产物时可直接执行 `docker compose up -d --build`。

|演示账号|角色|初始组织|
|---|---|---|
|admin|平台管理员|教育学院|
|teacher|普通师生|教育学院|
|resource|资源管理员|教育技术实验中心|
|approver|审批人员|教育技术实验中心|

仅供本机课程演示，初始密码统一为 `EduShare2026!`。首次建库前可用环境变量 DEMO_PASSWORD 替换。改密后旧会话失效，重启不会重置密码。不要使用真实个人信息或对公网部署。

## 测试与停止

- `mvn test` 执行 H2 测试，不修改演示库。
- `node scripts/smoke.mjs` 经前端、网关测试四类初始账号、越权、注销、三个业务服务连接。需初始账号密码未修改。
- `docker compose ps` 查看容器，`docker compose logs --tail 60 user-service` 查看用户服务日志。若启动后短暂 503，等待 Nacos 注册完成再试。
- `docker compose stop` 停止项目，`docker compose start` 恢复。保留 data 卷。初始化脚本只在空卷运行。
- 本机端口为前端 5173、网关 18080、MySQL 3307、Nacos 8848 和 9848。业务服务不直接映射到宿主机。

阅读 [分工与交接](docs/HANDOFF.md)、[开发规范](AGENTS.md) 和 [组员手册](docs/组员开发手册.docx)。答辩逐行学习资料按组长要求留到开发后整理。
