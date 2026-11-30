# 师生共评作业管理平台

面向《高级软件工程》课程的 Web 项目，覆盖课程成员、作业发布、提交版本、匿名互评、教师终评、成绩发布、质量洞察、可信互评、AI 辅助评分、通知和审计。桌面端与移动端共用同一套 Spring Boot API。

## 快速开始

### 环境要求

- JDK 17
- Chrome 或 Edge 最近两个主版本
- 本地 H2 演示不要求单独安装 Maven、Node、MySQL 或 Docker

仓库已包含 Maven Wrapper。若系统没有 JDK 17，请先安装并设置 `JAVA_HOME`。

### 一键演示

双击 `启动演示.cmd`，脚本会启动服务并打开桌面端。双击 `启动手机版演示.cmd`，会直接打开 `/m`。

也可以执行：

```powershell
.\mvnw.cmd spring-boot:run
```

常用地址：

- 桌面端：<http://localhost:8080/>
- 移动端：<http://localhost:8080/m>
- Swagger UI：<http://localhost:8080/swagger-ui.html>
- 健康检查：<http://localhost:8080/actuator/health>
- H2 控制台：<http://localhost:8080/h2-console>

手机与电脑连接同一 Wi-Fi 时，应把 `localhost` 换成电脑的局域网 IP。

### 演示账号

| 角色 | 账号 | 密码 |
|---|---|---|
| 管理员 | `admin` | `admin123` |
| 教师 | `teacher1` | `123456` |
| 教师 | `teacher2` | `123456` |
| 学生 | `student01` 至 `student12` | `123456` |

系统内置两份演示作业：

- “任务分配演示作业”可现场生成 24 个互评任务；
- “阶段作业：软件需求分析”已完成互评，可直接演示终评、成绩发布和匿名反馈。

## 核心功能

1. 统一账号、Token 鉴权、角色权限与课程负责人二次校验；
2. 课程、学生名单、分组和组内职责管理；
3. 作业发布、时间顺序、评分权重和量表校验；
4. 提交版本、文件类型、文件大小与下载鉴权；
5. 可复现互评任务分配、同组回避和匿名提交；
6. 分项评分、评语、草稿与正式提交；
7. 教师复核、70/30 终评公式和成绩快照；
8. KPI、分数分布、CSV 导出、通知与操作审计；
9. 可解释质量洞察：评分离群、短评语、学生风险和材料相似复核；
10. 可信互评：关系图、双向互评、稳健偏差、置信区间和公平性指数；
11. AI 辅助评分：结构化建议、原文证据、置信度和教师确认；
12. 完整移动端工作区，教师、学生和管理员均可使用核心功能。

## AI 辅助评分

默认 `AI_MODE=demo`，使用确定性本地基线，不调用外部模型，适合离线演示和自动化测试。接入 OpenAI 兼容服务时：

```powershell
$env:AI_MODE="remote"
$env:AI_BASE_URL="https://api.openai.com/v1"
$env:AI_API_KEY="你的API密钥"
$env:AI_MODEL="你的模型名称"
$env:AI_TIMEOUT_SECONDS="25"
$env:AI_FALLBACK_ENABLED="true"
.\启动演示.cmd
```

本地 Ollama 等服务可将 `AI_BASE_URL` 指向 `http://127.0.0.1:11434/v1`。AI 只生成建议，不直接保存或发布最终成绩；教师必须核对材料、修改评分并执行原终评保存流程。

详细说明见 [AI 辅助评分设计](docs/ai-grading.md)。

## 构建与验证

一条命令完成清理、编译、测试、覆盖率检查和打包：

```powershell
.\mvnw.cmd clean verify
```

构建产物：`target/peer-review-platform-1.0.0.jar`。

测试报告：`target/surefire-reports/`。

覆盖率报告：`target/site/jacoco/index.html`。

最近一次实测为 11 个测试、0 失败、0 错误，全项目行覆盖率 78.31%，满足 JaCoCo 75% 门禁。

## MySQL 部署

```powershell
Copy-Item .env.example .env
docker compose up --build
```

数据库初始化脚本为 [`db/init.sql`](db/init.sql)。部署细节见 [部署说明](docs/deployment.md)。

## 项目结构

```text
src/main/java        Spring Boot 后端
src/main/resources   配置、Vue 页面、静态资源
src/test             单元测试和集成测试
db/init.sql          MySQL 初始化脚本
docs                 架构、接口、测试和课程证据
evidence/chapter5    第五章可执行证据和报告副本
.github              CI 与 Dependabot 配置
scripts              文档检查、演示启动和快捷方式脚本
```

## 文档

- [需求文档 Markdown](docs/requirements-concise.md)
- [架构与详细设计](docs/architecture.md)
- [数据库设计](docs/database.md)
- [接口说明](docs/api.md)
- [开发与测试](docs/development-test.md)
- [测试报告](docs/test-report.md)
- [部署与运维](docs/deployment.md)
- [变更记录](CHANGELOG.md)
- [架构决策记录](docs/adr/0001-layered-monolith.md)
- [AI 代码理解核对](docs/chapter5/ai-code-understanding.md)
- [AI 文档一致性校验](docs/chapter5/ai-document-validation.md)
- [移动端代码审查记录](docs/chapter5/code-review-record.md)
- [AI 使用记录](docs/chapter5/ai-usage-log.md)

## 常见问题

### 页面打不开或健康检查失败

先执行 `检查演示状态.cmd`。若服务未启动，查看 `.demo-runtime/application.err.log`。端口 8080 被占用时，可先执行 `停止演示.cmd`，再重新启动。

### Maven 提示 `JAVA_HOME` 不正确

确认 `JAVA_HOME` 指向 JDK 17 的安装目录，而不是 `bin` 目录。重新打开终端后再执行构建。

### 手机无法访问 `localhost`

`localhost` 在手机上指手机自身。应在同一 Wi-Fi 下访问电脑局域网 IP，例如 `http://192.168.1.10:8080/m`，并确认防火墙允许 8080 端口。

### AI 页面显示“本地演示基线”

这是默认的安全演示模式，并不代表远程模型失败。设置 `AI_MODE=remote`、接口地址、密钥和模型名后重启服务即可。

### 为什么 AI 建议没有直接写入成绩

AI 输出可能受材料长度和模型能力影响。系统只把建议填入教师评分表单，最终保存、复核和发布仍由教师完成，并留下审计记录。
