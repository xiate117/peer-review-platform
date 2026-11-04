# 部署与运维

## 1. 本地 H2 演示

```bash
mvn spring-boot:run
```

访问 `http://localhost:8080`。H2 数据在进程重启后清空。

## 2. Docker Compose + MySQL

```bash
cp .env.example .env
docker compose up --build -d
docker compose ps
```

首次启动时 MySQL 自动执行 `db/init.sql`，应用使用 `mysql` Profile 并通过 `ddl-auto=validate` 检查实体与表结构。

停止：

```bash
docker compose down
```

彻底删除演示数据库和附件（会删除数据）：

```bash
docker compose down -v
```

## 3. 配置项

| 变量 | 说明 |
|---|---|
| `SPRING_PROFILES_ACTIVE` | Docker 部署使用 `mysql` |
| `DB_URL` | JDBC 地址 |
| `DB_USERNAME` | 数据库用户 |
| `DB_PASSWORD` | 数据库密码 |
| `APP_STORAGE_ROOT` | 附件存储目录 |
| `APP_SEED_DEMO` | 是否初始化演示账号和数据 |
| `APP_CORS_ORIGIN` | 单页应用来源 |

生产环境必须修改演示密码、数据库密码，并关闭或限制 H2 Console。

## 4. 健康检查

```bash
curl http://localhost:8080/actuator/health
```

关键指标：

```bash
curl http://localhost:8080/actuator/metrics/http.server.requests
```

## 5. 日志与追踪

- 每个请求在响应头返回 `X-Trace-Id`。
- 业务错误响应包含相同 `traceId`。
- 管理员可在“审计日志”页面查看最近 200 条操作记录。
- 容器日志：

```bash
docker compose logs -f app
```

## 6. 备份与恢复

数据库备份：

```bash
docker exec peer-review-mysql mysqldump -uroot -proot_password peer_review > backup.sql
```

附件目录随 `upload-data` 卷保存。正式运维时应同时备份数据库和附件，并定期执行恢复演练。
