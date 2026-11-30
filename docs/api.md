# 接口说明

启动应用后访问：

- Swagger UI：<http://localhost:8080/swagger-ui.html>
- OpenAPI JSON：<http://localhost:8080/v3/api-docs>

除 `/api/auth/login`、静态资源、Swagger 和健康检查外，接口需要：

```http
Authorization: Bearer <token>
```

## 主要接口

| 方法 | 路径 | 角色 | 说明 |
|---|---|---|---|
| POST | `/api/auth/login` | 公开 | 登录 |
| POST | `/api/auth/logout` | 登录用户 | 注销 Token |
| GET | `/api/auth/me` | 登录用户 | 当前用户 |
| GET/POST | `/api/admin/users` | 管理员 | 查询/创建账号 |
| PUT | `/api/admin/users/{id}/status` | 管理员 | 启停账号 |
| GET | `/api/directory/teachers` | 管理员 | 教师选项 |
| GET | `/api/directory/students` | 教师/管理员 | 学生选项 |
| GET/POST | `/api/courses` | 登录用户/管理员 | 查询课程/创建课程 |
| GET/POST | `/api/courses/{id}/members` | 课程成员/教师 | 查询/添加学生 |
| GET | `/api/assignments` | 登录用户 | 查询可访问作业 |
| POST | `/api/courses/{id}/assignments` | 教师 | 创建作业草稿 |
| PUT | `/api/assignments/{id}` | 负责教师 | 修改未发布作业 |
| POST | `/api/assignments/{id}/publish` | 负责教师 | 发布作业 |
| POST | `/api/assignments/{id}/submissions` | 学生 | 提交/重交作业 |
| GET | `/api/assignments/{id}/submissions` | 课程成员 | 查询提交 |
| GET | `/api/submissions/{id}/file` | 作者/教师 | 鉴权下载 |
| POST | `/api/assignments/{id}/review-tasks` | 负责教师 | 生成互评任务 |
| GET | `/api/review-tasks/my` | 学生 | 我的匿名互评 |
| PUT | `/api/review-tasks/{id}/draft` | 任务所属学生 | 保存草稿 |
| POST | `/api/review-tasks/{id}/submit` | 任务所属学生 | 正式互评 |
| GET | `/api/assignments/{id}/grade-workbench` | 负责教师 | 终评复核 |
| POST | `/api/assignments/{id}/grades` | 负责教师 | 保存终评 |
| POST | `/api/assignments/{id}/ai-grading/{studentId}` | 负责教师 | 生成AI评分建议 |
| GET | `/api/assignments/{id}/ai-grading` | 负责教师 | 查询每位学生最新AI建议 |
| POST | `/api/ai-grading/{suggestionId}/accept` | 负责教师 | 记录教师已采用建议 |
| POST | `/api/assignments/{id}/publish-grades` | 负责教师 | 统一发布 |
| GET | `/api/grades/my` | 学生 | 本人已发布成绩 |
| GET | `/api/grades/{assignmentId}/feedback` | 学生 | 本人匿名互评摘要 |
| GET | `/api/assignments/{id}/dashboard` | 负责教师 | KPI 与分数分布 |
| GET | `/api/assignments/{id}/credibility` | 负责教师 | 互评可信度、关系图与置信区间 |
| GET | `/api/assignments/{id}/export.csv` | 负责教师 | 导出成绩 |
| GET | `/api/notifications` | 登录用户 | 通知列表 |
| POST | `/api/notifications/{id}/read` | 通知所有者 | 标为已读 |
| GET | `/api/audit` | 管理员 | 最近 200 条审计 |

## Token 示例

```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"teacher1","password":"123456"}'
```

响应中的 `token` 放入后续请求的 `Authorization` 头。

## 互评可信度响应示例

`GET /api/assignments/{id}/credibility` 只允许该课程的负责教师访问。学生和其他教师返回 403。

```json
{
  "fairnessIndex": 80.9,
  "agreementRate": 78.13,
  "reciprocalPairCount": 1,
  "suspiciousReviewerCount": 2,
  "reviewers": [
    {
      "reviewerId": 4,
      "reviewerName": "学生01",
      "reviewCount": 3,
      "meanDeviation": 24.00,
      "signedBias": -24.00,
      "reliabilityScore": 12,
      "biasLabel": "偏严格",
      "reliabilityLevel": "高风险"
    }
  ],
  "reciprocalPairs": [],
  "confidenceGrades": [
    {
      "studentId": 4,
      "studentName": "学生01",
      "average": 89.50,
      "lowerBound": 78.72,
      "upperBound": 100.00,
      "confidencePercent": 67,
      "reviewCount": 2
    }
  ],
  "reviewEdges": [],
  "calculatedAt": "2026-11-23T18:12:00"
}
```

该接口只提供复核线索，不修改原始成绩，也不会自动处理学生。

## 统一错误结构

```json
{
  "timestamp": "2026-11-04T19:00:00",
  "status": 403,
  "error": "Forbidden",
  "message": "没有执行该操作的权限",
  "path": "/api/admin/users",
  "traceId": "..."
}
```
