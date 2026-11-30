# 第五章过程证据目录

| 编号 | 内容 | 文件 |
|---|---|---|
| E1 | 构建与测试日志、打包日志、产物校验值 | `E1-build/` |
| E2 | Surefire 测试报告与 JaCoCo 覆盖率 | `E2-test-coverage/` |
| E3 | 依赖树和 OSV 漏洞扫描 | `E3-dependency-risk/` |
| E4 | Dependabot 配置及未触发 PR 的说明 | `E4-dependabot/` |
| E5 | AI 提示词、代码理解、文档校验与重构度量 | `E5-ai-engineering/` |
| E6 | 本地模拟 PR 审查记录和静态检查说明 | `E6-code-review/` |

数据口径：2026-11-30 在本机运行。标准 `mvn clean verify` 在沙箱环境中因 javac 关闭依赖 JAR 时出现 `AccessDeniedException`；替代验证使用同一份源码和测试类，直接执行 Surefire，11 个测试全部通过，再用 JaCoCo 生成覆盖率报告。该限制和原始失败日志一并保留。
