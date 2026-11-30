# 数据库设计

## 1. ER 图

```mermaid
erDiagram
    APP_USER ||--o{ AUTH_TOKEN : owns
    APP_USER ||--o{ COURSE : teaches
    COURSE ||--o{ COURSE_MEMBER : contains
    APP_USER ||--o{ COURSE_MEMBER : joins
    COURSE ||--o{ ASSIGNMENT : has
    ASSIGNMENT ||--o{ SUBMISSION : receives
    APP_USER ||--o{ SUBMISSION : submits
    SUBMISSION ||--o{ REVIEW_TASK : reviewed_by
    APP_USER ||--o{ REVIEW_TASK : performs
    REVIEW_TASK ||--o| REVIEW_RECORD : produces
    ASSIGNMENT ||--o{ FINAL_GRADE : produces
    APP_USER ||--o{ FINAL_GRADE : receives
    ASSIGNMENT ||--o{ AI_GRADE_SUGGESTION : receives
    SUBMISSION ||--o{ AI_GRADE_SUGGESTION : analyzed_by
    APP_USER ||--o{ AI_GRADE_SUGGESTION : receives_suggestion
    APP_USER ||--o{ AI_GRADE_SUGGESTION : generates
    APP_USER ||--o{ NOTIFICATION : receives
```

完整 MySQL DDL 位于 [`db/init.sql`](../db/init.sql)。

## 2. 核心表

| 表 | 作用 | 关键约束 |
|---|---|---|
| `app_user` | 统一用户与角色 | 登录名唯一，密码哈希 |
| `auth_token` | 服务端 Token | Token 唯一，关联用户 |
| `course` | 课程 | 课程编号唯一，关联负责教师 |
| `course_member` | 课程学生与分组 | 课程 + 学生唯一 |
| `assignment` | 作业主体与规则 | 时间、人数和权重由服务校验 |
| `submission` | 提交版本 | 作业 + 学生 + 版本号唯一 |
| `review_task` | 谁评价哪份匿名提交 | 提交 + 评价人唯一 |
| `review_record` | 分项、总分与评语 | 一个任务最多一条有效记录 |
| `final_grade` | 教师分、互评分、最终分 | 作业 + 学生唯一 |
| `ai_grade_suggestion` | AI建议分、置信度、证据和分项建议 | 关联作业、提交、学生和生成教师 |
| `notification` | 站内通知 | 关联用户和业务对象 |
| `audit_log` | 关键操作审计 | 包含追踪号、结果和来源 |
| `business_event` | 指标采集事件 | 包含事件类型、对象与属性 |

## 3. 关键业务约束

1. 时间必须满足：发布时间 < 提交截止 < 互评截止。
2. 教师权重 + 互评权重 = 100。
3. 评分量表各维度权重为正，合计 100。
4. 默认每份提交分配 2 个互评任务，范围 1—3。
5. 同一提交不能由作者本人评价；候选充足时优先跨组分配。
6. 学生只保留一个当前提交版本，旧版本仍可追溯。
7. 有效互评数量未达到配置值时，不能保存最终成绩。
8. 最终分 = 教师分 × 教师权重 + 有效互评均分 × 互评权重，保留两位小数。
9. 成绩发布后状态为 `PUBLISHED`，禁止直接覆盖。
10. 关键业务数据不做物理级联删除，审计记录与成绩快照应保留。

## 4. 指标复算 SQL 示例

```sql
-- 有效提交率
SELECT
  ROUND(COUNT(DISTINCT s.student_id) / COUNT(DISTINCT cm.student_id) * 100, 2) AS submission_rate
FROM course_member cm
LEFT JOIN submission s
  ON s.student_id = cm.student_id
 AND s.assignment_id = ?
 AND s.current_version = 1
WHERE cm.course_id = ? AND cm.active = 1;

-- 互评任务完成率
SELECT
  ROUND(
    SUM(status = 'COMPLETED') / COUNT(*) * 100,
    2
  ) AS review_completion_rate
FROM review_task
WHERE assignment_id = ? AND status <> 'CANCELLED';
```
