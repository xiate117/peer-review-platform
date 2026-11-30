# 架构与详细设计

![系统架构](diagrams/architecture.png)

## 1. 设计目标

项目采用分层单体架构，在 8—10 周、2 人团队的约束下完成业务闭环。没有为了“微服务”标签拆出无必要的网络调用，而是通过清晰领域边界、事务和测试体现高内聚、低耦合。

## 2. 总体架构

```mermaid
flowchart TB
    Browser[Chrome / Edge<br/>Vue 2 单页应用] -->|HTTPS/JSON| Web[Spring Boot Web API]
    Web --> Security[Token 鉴权 + 方法级权限]
    Security --> Controller[Controller / REST]
    Controller --> Service[Service 业务事务]
    Service --> JPA[Spring Data JPA]
    JPA --> DB[(MySQL 8)]
    Service --> Files[(受保护附件目录)]
    Web --> Actuator[Actuator 健康与指标]
    Web --> OpenAPI[OpenAPI / Swagger]
```

## 3. 分层与边界

| 层 | 包 | 责任 |
|---|---|---|
| Web/API | `api` | HTTP 路由、参数校验、状态码和响应 DTO |
| 安全 | `security`、`config` | Token 验证、角色校验、追踪号和 CORS |
| 应用服务 | `service` | 事务、业务规则、权限范围、审计和事件 |
| 数据访问 | `repository` | JPA 查询与唯一性约束 |
| 领域模型 | `domain` | 用户、课程、作业、提交、互评、终评等实体 |

Controller 不承载业务规则；Service 不依赖页面；Repository 不返回页面结构。

## 4. 模块划分

| 模块 | 主要类 | 核心职责 |
|---|---|---|
| 认证与账号 | `AuthService`、`AuthController` | 登录、Token、退出 |
| 账号管理 | `UserAdminService` | 用户创建、停用、目录查询 |
| 课程与分组 | `CourseService` | 课程、成员、组内职责 |
| 作业 | `AssignmentService` | 草稿、规则校验、发布 |
| 提交 | `SubmissionService` | 版本、文件安全、下载鉴权 |
| 互评分配 | `ReviewService` | 可复现任务分配、同组回避 |
| 匿名互评 | `ReviewService` | 匿名视图、分项评分、草稿和提交 |
| 终评 | `GradeService` | 互评汇总、权重公式、发布 |
| 报表 | `ReportService` | KPI、分数分布、CSV |
| 质量洞察 | `InsightService` | 维度画像、评分离群、短评语、学生风险、材料相似度 |
| 可信互评 | `CredibilityService` | 关系图、双向互评、稳健偏差、置信区间和公平性指数 |
| AI辅助评分 | `AiGradingService` | 受控提示词、模型调用、JSON校验、失败回退和建议留痕 |
| 通知审计 | `NotificationService`、`AuditService` | 待办、业务事件、操作审计 |

## 5. 核心数据流

![业务闭环](diagrams/workflow.png)

### 发布作业

```mermaid
sequenceDiagram
    participant T as 教师
    participant A as AssignmentService
    participant N as NotificationService
    participant D as Database
    T->>A: 创建/更新作业草稿
    A->>A: 校验时间顺序、权重和量表
    T->>A: 发布
    A->>D: 保存已发布作业
    A->>D: 写入审计和业务事件
    A->>N: 生成学生通知
```

### 互评到终评

```mermaid
sequenceDiagram
    participant T as 教师
    participant S as 学生
    participant R as ReviewService
    participant G as GradeService
    participant D as Database
    T->>R: 生成互评任务
    R->>D: 保存任务（无自评、同组回避）
    S->>R: 查看匿名提交并提交评分
    R->>D: 保存分项、总分、评语
    T->>G: 复核并保存教师分
    G->>G: 教师分×70% + 互评均分×30%
    T->>G: 发布成绩
    G->>D: 生成 PUBLISHED 成绩快照
```

## 6. 安全设计

1. 密码使用 BCrypt 加盐哈希，源码和日志不含明文。
2. 登录签发 64 字符随机 Token，服务端保存过期时间；退出立即删除。
3. `AuthorizationInterceptor` 的旧模式改为 Spring Security 过滤器 + 方法级 `@PreAuthorize`。
4. Controller 只允许角色进入相应用例，Service 再校验课程负责人或课程成员范围。
5. 学生互评任务按 `taskId + reviewerId` 查询，不能通过修改任务编号读取他人任务。
6. 文件保存为随机文件名，下载必须经过鉴权接口。
7. 每次请求生成 `X-Trace-Id`；关键动作写入 `audit_log` 和 `business_event`。

## 7. 事务与一致性

- 作业发布、互评任务生成、提交版本切换、终评保存和成绩发布均在 `@Transactional` 内执行。
- `review_task(submission_id, reviewer_id)` 唯一，避免同一学生对同一提交重复评分。
- `submission(assignment_id, student_id, version_no)` 唯一，避免版本冲突。
- `final_grade(assignment_id, student_id)` 唯一，保证一名学生只有一个当前终评。
- 发布成绩前校验有效提交数与终评数一致，避免部分学生发布。

## 8. 部署架构

```mermaid
flowchart LR
    User[浏览器] --> App[Docker: peer-review-app :8080]
    App --> MySQL[(Docker: MySQL 8.4)]
    App --> Volume[(upload-data volume)]
    MySQL --> DBVolume[(mysql-data volume)]
```

生产或服务器演示使用 `mysql` Profile；本地演示使用 H2 内存库，便于快速验证。
