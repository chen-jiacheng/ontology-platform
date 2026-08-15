# 本体智能平台开发指南

本文档用于开发、测试和部署一期本体智能平台。项目面向互联网支付公司财务团队，当前包含本体可视化建模、数据源元数据与映射、指标口径、智能问数、归因分析和预算预测。

## 1. 项目结构

```text
ontology-project/
├─ backend/                         # Java 21 + Spring Boot 后端
│  ├─ src/main/java/.../catalog      # 本体目录、创建、编辑、删除
│  ├─ src/main/java/.../modeling     # 草稿模型、实体/属性/关系/指标命令
│  ├─ src/main/java/.../mapping      # 外部数据源和字段映射
│  ├─ src/main/java/.../intelligence # LLM、智能问数、同义词
│  ├─ src/main/java/.../analysis     # 归因、预测和建议
│  ├─ src/main/java/.../publication  # 审核、发布、版本
│  ├─ src/main/resources/            # Spring 配置
│  └─ src/test/                      # 后端单元测试
├─ frontend/                         # Vue 3 + Element Plus + Vue Flow
│  └─ src/
│     ├─ api/                        # Axios API 客户端和类型
│     ├─ views/                      # 首页、目录、建模、映射、问数、分析页面
│     └─ styles.css                  # 全局样式
├─ db/migration/                     # Flyway 数据库迁移，按 V001~V008 顺序执行
├─ templates/                        # 可选本体模板
├─ docs/                             # 方案、架构、DSL、分析设计文档
├─ specs/openapi.yaml                # API 契约
└─ scripts/                          # 演示数据和环境辅助脚本
```

## 2. 软件要求

- Windows PowerShell 5+ 或 PowerShell 7
- JDK 21（默认路径：`C:\Program Files\Java\jdk-21.0.12`）
- Maven 3.9+
- Node.js 20+
- pnpm 9+
- MySQL 8.0+

## 3. 从零创建数据库

应用不会自动创建 MySQL 数据库本身，首次部署前先使用管理员账号执行：

```sql
CREATE DATABASE ontology_project_db
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

CREATE USER 'ontology_app'@'%' IDENTIFIED BY '请替换为强密码';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES
  ON ontology_project_db.* TO 'ontology_app'@'%';
FLUSH PRIVILEGES;
```

如果使用已有数据库账号，只需要创建数据库并授予该账号同等权限。不要把密码写入 Git；使用环境变量或企业密钥系统。

## 4. 初始化表结构和演示数据

后端 MySQL profile 启动时由 Flyway 自动执行 `db/migration/` 下的迁移：

1. `V001` 创建本体、草稿、权限等核心表。
2. `V002~V003` 创建版本投影和草稿快照结构。
3. `V004` 创建支付财务演示业务库表和样例数据。
4. `V005~V007` 写入默认权限、映射回填和版本修正数据。
5. `V008` 创建外部数据源连接配置表。

启动后可以检查迁移状态：

```sql
USE ontology_project_db;
SELECT installed_rank, version, description, success
FROM flyway_schema_history
ORDER BY installed_rank;
```

如果要单独准备业务分析数据，可执行：

```powershell
mysql -h <host> -P 3306 -u <user> -p ontology_project_db `
  < db/payment_finance_business_demo.sql
```

## 5. 配置后端

复制并编辑本地配置文件：

```powershell
Copy-Item backend/.env.local.example.ps1 backend/.env.local.ps1
```

如果仓库中没有 example 文件，则直接创建 `backend/.env.local.ps1`，至少配置：

```powershell
$env:ONTOLOGY_DB_HOST = '127.0.0.1'
$env:ONTOLOGY_DB_PORT = '3306'
$env:ONTOLOGY_DB_NAME = 'ontology_project_db'
$env:ONTOLOGY_DB_USERNAME = 'ontology_app'
$env:ONTOLOGY_DB_PASSWORD = '请替换为强密码'
$env:ONTOLOGY_DB_URL = "jdbc:mysql://$($env:ONTOLOGY_DB_HOST):$($env:ONTOLOGY_DB_PORT)/$($env:ONTOLOGY_DB_NAME)?useUnicode=true&characterEncoding=utf8&serverTimezone=UTC&useSSL=false&allowPublicKeyRetrieval=true"
$env:PORT = '18080'
```

如需启用 DeepSeek 或公司内部模型，再配置 `DEEPSEEK_BASE_URL`、`DEEPSEEK_API_KEY`、模型名称和 `ONTOLOGY_CONNECTION_ENCRYPTION_KEY`。生产环境禁止把这些值提交到仓库。

## 6. 启动项目

先启动后端：

```powershell
cd backend
.\run-mysql-local.ps1
```

后端默认地址：`http://127.0.0.1:18080`。

再启动前端：

```powershell
cd frontend
pnpm install
pnpm dev -- --host 127.0.0.1
```

前端默认地址：`http://127.0.0.1:5173`，开发代理会把 `/api` 转发到后端 18080 端口。

## 7. 验证启动是否成功

```powershell
Invoke-WebRequest http://127.0.0.1:5173/ontologies
Invoke-WebRequest http://127.0.0.1:18080/actuator/health
```

健康检查应返回 HTTP 200。页面可依次验证：本体列表、创建空白本体、可视化建模、数据源映射、指标口径、智能问数和归因预测。

## 8. 开发检查

```powershell
cd backend
mvn -s ..\.mvn\settings.xml test

cd ..\frontend
pnpm run typecheck
pnpm run build
```

代码修改后，重启前后端服务，确认新代码已加载，再进行页面验证。

## 9. 数据和安全边界

- 本体模型、草稿、版本和映射存储在 `ontology_project_db`。
- 外部业务库/数仓通过数据源配置连接，业务数据不复制到本体库。
- 原始财务数据不应进入前端或日志。
- 生产环境应移除前端演示身份头，改由内部网关或 SSO 注入可信身份。
- 提交 Git 前检查 `git status`，确认 `.env.local.ps1`、日志、构建目录和密钥没有被暂存。

