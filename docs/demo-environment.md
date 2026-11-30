# 演示环境使用说明

## 当前演示方式

演示环境使用：

- Java 17
- 已完成编译的后端代码
- H2 内存数据库
- 本地浏览器

演示不需要安装 MySQL，也不需要安装 Docker。每次重新启动后，系统会自动恢复管理员、教师、学生及演示作业数据。

## 一键操作

| 文件 | 作用 |
|---|---|
| 桌面“师生共评作业管理平台” | 一键启动并自动打开网页 |
| `启动演示.cmd` | 启动服务并自动打开浏览器 |
| `停止演示.cmd` | 停止当前演示服务 |
| `检查演示状态.cmd` | 检查服务和健康状态 |

双击 `启动演示.cmd` 后等待几秒，浏览器会打开：

```text
http://localhost:8080
```

如果桌面快捷方式被删除，可重新创建：

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass `
  -File ".\scripts\create-desktop-shortcut.ps1"
```

## 演示账号

| 角色 | 账号 | 密码 |
|---|---|---|
| 管理员 | `admin` | `admin123` |
| 教师 | `teacher1` | `123456` |
| 学生 | `student01` | `123456` |

## 运行文件

启动脚本会自动记录：

- 进程编号：`.demo-runtime/application.pid`
- 正常日志：`.demo-runtime/application.out.log`
- 错误日志：`.demo-runtime/application.err.log`

如果启动失败，可以先查看错误日志。

## 常见问题

### 页面打不开

1. 双击 `检查演示状态.cmd`；
2. 如果显示 `STOPPED`，双击 `启动演示.cmd`；
3. 浏览器使用 `http://localhost:8080`，不要使用 `https`；
4. 尝试按 `Ctrl + F5` 强制刷新。

### 8080 端口被占用

先双击 `停止演示.cmd`，再重新启动。脚本只终止由本项目记录或明确匹配本项目的进程。

### 想恢复初始演示数据

双击 `停止演示.cmd`，再双击 `启动演示.cmd`。H2 是内存数据库，重启后会重新创建演示账号和作业数据。

### 找不到 Java

如果系统提示缺少 Java，可以通过以下命令使用项目工作区中的 JDK 17：

```powershell
$env:JAVA_HOME='C:\Users\18238\Documents\Codex\2026-11-04\xiqo\work\tools\temurin17\jdk-17.0.21.0.2+1'
```

然后重新运行启动脚本。

## AI 辅助评分配置

默认 `AI_MODE=demo`，页面会标注“本地演示基线”，不需要 API 密钥。接入真实 OpenAI 兼容服务时，在启动前设置：

```powershell
$env:AI_MODE='remote'
$env:AI_BASE_URL='https://api.openai.com/v1'
$env:AI_API_KEY='你的API密钥'
$env:AI_MODEL='你的模型名称'
.\启动演示.cmd
```

模型密钥不会写入项目文件。教师采用AI建议后仍需手工保存成绩；模型失败且启用回退时，系统会显示明确提示。

## MySQL / Docker 模式

课程验收如果要求连接 MySQL，可在安装 Docker Desktop 后进入项目目录执行：

```bash
docker compose up --build
```

本地演讲和功能演示优先使用一键启动脚本，避免现场等待 MySQL 容器初始化。
