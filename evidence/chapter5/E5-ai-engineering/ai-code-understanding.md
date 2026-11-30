# AI 代码理解核对记录

核对对象：`AiGradingService` 从教师点击“AI辅助”到建议展示的调用链。

## 1. 调用图

```mermaid
flowchart LR
    UI[app.js 教师终评页] -->|POST /api/assignments/{id}/ai-grading/{studentId}| C[AiGradingController]
    C --> S[AiGradingService.generate]
    S --> A[AssignmentService.requireAssignment]
    S --> P[AccessService.requireCourseTeacher]
    S --> R[SubmissionRepository 当前版本查询]
    S --> G[GradeService.peerSummary]
    S --> D{remoteConfigured}
    D -->|否| L[本地演示基线 local-demo-v1]
    D -->|是| M[OpenAI 兼容 /chat/completions]
    M -->|失败且允许回退| L
    S --> DB[(ai_grade_suggestion)]
    S --> AU[(audit_log)]
    C --> UI
    UI -->|教师点击采用| X[accept 接口]
    X --> UI
    UI -->|教师确认后保存| FG[终评保存接口]
```

## 2. AI 初次解释与源码核对

| AI 初次结论 | 源码核对结果 | 判定 | 偏差原因 |
|---|---|---|---|
| 控制器收到请求后会直接调用外部大模型。 | `AiGradingController` 只调用 `AiGradingService.generate`；服务层按 `AI_MODE` 决定本地基线或远程模型，默认 `demo`。 | 不准确 | AI 根据“AI评分”名称推断，未继续读取配置和 `createDraft` 分支。 |
| 教师点击“采用建议”后，最终成绩立即保存并发布。 | `accept` 只记录建议采用时间；前端仅把建议填入 `gradeInputs`，仍需调用 `saveGrade`，发布由另一个接口完成。 | 不准确 | 把“采用建议”与“保存终评”“发布成绩”三个状态混为一谈。 |
| 只校验登录角色，不校验课程归属。 | Controller 校验 `TEACHER`，Service 进一步调用 `requireCourseTeacher`，其他教师也不能操作该课程。 | 不准确 | AI 只读 Controller 注解，遗漏 Service 的第二层权限校验。 |
| 建议表保存评分、摘要和模型信息。 | `AiGradeSuggestion` 还保存证据 JSON、分项建议、原始响应、提示词版本和教师采用时间。 | 正确但遗漏 | 未继续追踪实体字段，遗漏审计与可解释性数据。 |

## 3. 人工核对结论

AI 能够较快梳理 Controller 到 Service 的主干，但对配置分支、状态转换和跨层权限容易作出过度简化。核对必须至少追到 Repository 和前端事件处理，不能只看类名或单个注解。
