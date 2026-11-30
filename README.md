# 师生共评作业管理平台

这是一个面向《高级软件工程》课程的完整 Web 项目，用于课程作业发布、学生提交、匿名互评、教师终评、成绩发布、统计和审计。

## 快速启动

### 本地演示（H2，无需安装 MySQL）

环境要求：JDK 17+。项目已包含 Maven Wrapper，不需要单独安装 Maven。

**一键启动：** 双击根目录的 `启动演示.cmd`。脚本会自动启动后端并打开浏览器。

桌面上已创建“师生共评作业管理平台”快捷方式，点击后会隐藏启动环境并自动打开网页。
另有一个“师生共评作业管理平台 - 手机版”快捷方式，点击后会自动启动环境并直接打开移动端页面。

- `启动演示.cmd`：启动网站；
- `启动手机版演示.cmd`：启动网站并直接打开移动端页面；
- `停止演示.cmd`：关闭网站；
- `检查演示状态.cmd`：查看服务是否运行；
- `.demo-runtime/`：保存演示进程编号和运行日志。

详细说明见 [演示环境使用说明](docs/demo-environment.md)。

也可以使用命令启动：

```bash
# Windows PowerShell
.\mvnw.cmd spring-boot:run

# macOS / Linux
./mvnw spring-boot:run
```

打开：

- 业务页面：<http://localhost:8080/>
- 手机版页面：<http://localhost:8080/m>（手机与电脑连同一 Wi-Fi 时，把 `localhost` 换成电脑的局域网 IP）
- Swagger UI：<http://localhost:8080/swagger-ui.html>
- 健康检查：<http://localhost:8080/actuator/health>
- H2 控制台：<http://localhost:8080/h2-console>（JDBC URL：`jdbc:h2:mem:peerreview`，用户名 `sa`）

### Docker + MySQL

```bash
cp .env.example .env
docker compose up --build
```

## 演示账号

| 角色 | 账号 | 密码 |
|---|---|---|
| 管理员 | `admin` | `admin123` |
| 教师 | `teacher1` | `123456` |
| 教师 | `teacher2` | `123456` |
| 学生 | `student01`—`student12` | `123456` |

系统内置两份可直接演示的作业：

- “任务分配演示作业”：教师可现场生成 24 个互评任务；
- “阶段作业：软件需求分析”：互评已经完成，可直接演示教师终评、成绩发布和匿名反馈。

## 核心功能

1. 统一账号、JWT 式 Token、角色与资源权限；
2. 课程、学生名单和分组管理；
3. 作业发布、时间与评分规则校验；
4. 提交版本、文件类型与下载鉴权；
5. 可复现互评任务分配、同组回避；
6. 匿名互评、分项评分、评语和草稿；
7. 教师复核、70/30 终评公式和成绩快照；
8. 学生个人成绩与反馈；
9. 提交率、互评完成率、覆盖率和分数分布；
10. 可解释的互评质量洞察，包括评分离群、短评语、学生风险和材料相似复核；
11. 互评可信度引擎，包括关系图建模、评审人宽严偏差、双向互评检测和置信区间；
12. AI 辅助评分，生成结构化评分建议、原文证据、分项建议和置信度，由教师确认后填入；
13. 站内通知、业务事件和操作审计。

## AI 辅助评分配置

默认 `AI_MODE=demo`，使用明确标注的本地演示基线，不调用外部模型，适合离线答辩。接入 OpenAI 兼容接口时设置：

```powershell
$env:AI_MODE="remote"
$env:AI_BASE_URL="https://api.openai.com/v1"
$env:AI_API_KEY="你的API密钥"
$env:AI_MODEL="你的模型名称"
.\启动演示.cmd
```

本地 Ollama 等兼容服务可以把 `AI_BASE_URL` 指向 `http://127.0.0.1:11434/v1`。AI 只生成建议，不能保存或发布最终成绩。

## 验证命令

```bash
.\mvnw.cmd clean verify
```

该命令会运行自动化测试并执行 JaCoCo 75% 行覆盖率门禁。覆盖率 HTML 位于 `target/site/jacoco/index.html`。

## 文档

- [精简需求文档（Word）](docs/师生共评作业管理平台_需求文档_精简版.docx)
- [课程汇报 PPT（5 页）](docs/师生共评作业管理平台_汇报PPT_5页.pptx)
- [课程汇报演讲稿（Word）](docs/师生共评作业管理平台_演讲稿.docx)
- [精简需求文档 Markdown 源稿](docs/requirements-concise.md)
- [早期详细需求规格说明书](docs/课程需求规格说明书.docx)
- [架构与详细设计](docs/architecture.md)
- [数据库设计](docs/database.md)
- [接口说明](docs/api.md)
- [开发与测试](docs/development-test.md)
- [测试报告](docs/test-report.md)
- [5—8 分钟演示脚本](docs/demo-script.md)
- [两人团队分工](docs/team-division.md)
- [部署与运维](docs/deployment.md)
- [项目总结](docs/project-summary.md)
- [质量洞察说明](docs/quality-insights.md)
- [互评可信度引擎设计](docs/credibility-engine.md)
- [AI 辅助评分设计与配置](docs/ai-grading.md)
- [界面与创新功能升级说明](docs/ui-upgrade.md)
- [界面截图](docs/screenshots/)

## 目录结构

```text
src/main/java        Spring Boot 后端
src/main/resources   配置、Vue 页面、静态资源
src/test             集成测试
db/init.sql          MySQL 初始化脚本
docs                 课程交付文档
compose.yaml         MySQL + 应用一键部署
```
