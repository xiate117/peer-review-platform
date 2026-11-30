# 测试报告

## 1. 测试环境

- 操作系统：Windows 11
- JDK：17
- Spring Boot：3.5.16
- 数据库：H2（自动化测试）；MySQL 8.4（部署配置）
- 测试框架：JUnit 5、Spring Boot Test、MockMvc、Spring Security Test

## 2. 测试结果

| 测试用例 | 验证内容 | 结果 |
|---|---|---|
| `completePeerReviewGradeAndReportWorkflow` | 完整互评与终评闭环 | 通过 |
| `submissionVersioningAndFileAuthorizationAreEnforced` | 提交版本、文件越权、角色越权 | 通过 |
| `invalidCredentialsAndInvalidAssignmentAreRejected` | 错误登录、非法时间与权重 | 通过 |
| `adminAccountNotificationUpdateAndExportEndpointsAreCovered` | 账号、通知、更新、CSV | 通过 |
| `accountLocksAfterFiveFailedLogins` | 连续失败锁定与正确密码仍被拒绝 | 通过 |
| 质量洞察端点覆盖 | 维度均值、学生风险、相似材料、学生越权 | 通过 |
| `CredibilityServiceTest.detectsReciprocalReviewsBiasAndConfidenceIntervals` | 双向互评、宽严偏差、可疑评审人、置信区间 | 通过 |
| `CredibilityServiceTest.returnsZeroFairnessWhenNoReviewRecordsExist` | 无互评记录时空结果和公平性下限 | 通过 |
| `CredibilityServiceTest.lowersConfidenceForSingleReviewSample` | 单条互评样本的置信度降级 | 通过 |
| `AiGradingServiceTest.generatesTransparentLocalBaselineWhenNoModelIsConfigured` | 无密钥时的本地演示基线 | 通过 |
| `AiGradingServiceTest.callsOpenAiCompatibleEndpointAndExposesStructuredEvidence` | OpenAI兼容接口、JSON解析和证据输出 | 通过 |
| `AiGradingServiceTest.fallsBackToLocalBaselineWhenRemoteModelFails` | 模型异常自动回退 | 通过 |
| AI建议接口集成覆盖 | 生成、查询、采用和学生越权 | 通过 |

汇总：11 个测试，0 失败，0 错误。

## 3. 覆盖率

测试使用 JaCoCo 采集：

- 全项目行覆盖率：**78.31%**
- 行覆盖：1466
- 未覆盖：406
- 分支覆盖率：51.70%
- `CredibilityService` 行覆盖率：**98.76%**（159/161）
- `AiGradingService` 行覆盖率：**89.40%**（253/283）
- JaCoCo 75% 行覆盖率门禁：**通过**

统计排除了自动生成的 DTO、JPA 实体访问器、Repository 接口、配置类以及测试初始化数据。统计命令与报告位置见 `docs/development-test.md`。

## 4. 已发现并修复的问题

| 编号 | 问题 | 严重级别 | 修复 |
|---|---|---:|---|
| BUG-01 | Token 验证时直接访问延迟加载用户，首次请求返回 500 | 高 | Token 仓储使用 `@EntityGraph` 预取用户 |
| BUG-02 | 方法级权限异常被统一异常处理误转换为 500 | 高 | 增加 `AccessDeniedException` → 403 映射 |
| BUG-03 | 编译产物缺少参数名导致路径变量和请求参数解析失败 | 高 | Maven 与编译配置启用 `-parameters` |
| BUG-04 | CORS Bean 与 MVC Introspector 冲突 | 中 | 使用 `@Qualifier` 精确注入 |
| BUG-05 | 原始项目账号多表、明文密码和字符串关联 | 高 | 统一用户、BCrypt、主外键和 JWT 风格 Token |
| BUG-06 | 登录失败计数随业务异常回滚，无法触发锁定 | 高 | 登录事务对业务异常不执行回滚，并增加锁定回归测试 |
| BUG-07 | 演示数据按旧分组公式生成任务，出现自评和重复评审 | 高 | 改为无自评的循环配对，保留一组可控双向互评 |
| BUG-08 | 可信度初版用同组均值做基准，会误伤给出中位分的正常评审人 | 中 | 改用班级中位数作为稳健基准，并增加算法回归测试 |

## 5. 尚未完成的验证

以下项目需要在安装 Docker 或具备 MySQL 的机器上最终复核：

1. 使用 `docker compose up --build` 完成真实 MySQL 8.4 启动；
2. 在当前 Windows 沙箱环境外使用标准 `mvn clean verify` 复核；本地沙箱在 javac 关闭依赖 JAR 时返回 `AccessDeniedException`，本项目改用同一批源码、测试类和 Surefire 插件直接执行 11 个测试并全部通过；
3. 使用 JMeter 或 k6 执行 50 并发压测；
4. 在 Chrome、Edge 上完成演示录屏。

本仓库已提供对应配置和测试脚本入口，不在测试报告中伪造上述未执行结果。
