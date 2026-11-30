# 开发与测试

## 1. 环境

- JDK 17
- Maven 3.9+（仓库已包含 Maven Wrapper）
- MySQL 8.4（Docker 部署）
- Chrome/Edge 最近两个主版本

本地 H2 演示不要求安装 Node、MySQL 或 Docker。Vue 运行库已放在 `src/main/resources/static/vendor/vue.js`，静态页面由 Spring Boot 直接提供。

## 2. 运行

```bash
.\mvnw.cmd spring-boot:run
```

MySQL Profile：

```bash
SPRING_PROFILES_ACTIVE=mysql \
DB_URL='jdbc:mysql://localhost:3306/peer_review?serverTimezone=Asia/Shanghai&useUnicode=true&characterEncoding=utf8' \
DB_USERNAME=peer \
DB_PASSWORD=peer_password \
mvn spring-boot:run
```

## 3. 测试

```bash
.\mvnw.cmd clean verify
```

测试基于 Spring Boot + MockMvc + H2，覆盖：

- 管理员登录、课程创建、学生入课；
- 作业创建、更新、发布和时间/权重校验；
- 提交、重交、版本唯一和文件鉴权；
- 12 个互评任务的生成与匿名完成；
- 教师终评、权重公式和成绩发布；
- 学生个人成绩；
- 指标看板、CSV、通知和审计；
- 质量洞察、可信度关系图和置信区间；
- AI结构化建议、OpenAI兼容模型桩、失败回退和教师采用；
- 错误密码、越权访问和账号启停。
- 连续失败 5 次后的账号锁定。

## 4. 覆盖率

最近一次本地实测：

| 指标 | 结果 |
|---|---:|
| 测试数量 | 11 |
| 测试失败 | 0 |
| 全项目行覆盖率 | 78.31% |
| 行覆盖数 | 1466 |
| 未覆盖行数 | 406 |
| 分支覆盖率 | 51.70% |
| AI服务行覆盖率 | 89.40% |
| 可信度服务行覆盖率 | 98.76% |

覆盖率 HTML 报告：`target/site/jacoco/index.html`。

## 5. 代码规范

- Controller 仅处理协议和校验，业务规则集中在 Service。
- 关联使用主键和外键，不使用姓名或显示名称。
- 业务写操作使用事务。
- 关键状态变化写审计与事件表。
- 上传文件使用随机存储名，下载接口二次鉴权。
- Git 提交按“功能 + 测试 + 文档”拆分，禁止一次性提交全部文件。
