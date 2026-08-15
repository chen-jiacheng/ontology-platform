# 本体智能平台

面向互联网支付公司内部财务业务伙伴和管理层的一期实现，覆盖本体可视化建模、MySQL 版本化存储、数仓字段映射、智能问数、利润归因、预算预测与情景建议。

## 已实现的一期闭环

- Vue 3 + Element Plus + Vue Flow 建模台：对象、属性、关系编辑，自动保存，画布布局持久化和结构校验。
- MySQL 8 元数据存储：草稿、不可变发布版本、标准术语、数据映射、权限策略与审计日志。
- 审核发布：乐观并发、提交审核、批准/驳回、语义版本历史及版本差异。
- 外部数据映射：数据源逻辑注册、JDBC 元数据同步、表字段映射；连接凭据不进入本体库。
- 本体智能：受控查询 DSL、参数化 SQL、可替换模型网关和指标、版本、数据源证据。
- Java 分析工具：实际对预算利润归因、线性趋势预测、95% 区间、WAPE、情景模拟和规则化建议。
- 治理：内部 SSO 身份头契约、基于角色的操作授权和 API 审计。

## 目录

完整的从零部署、数据库初始化、启动和验证说明见 [GUIDE.md](GUIDE.md)；产品、架构和技术设计文档见 [docs/README.md](docs/README.md)。

- `frontend/`：Vue 3 Web 应用。
- `backend/`：Java 21 / Spring Boot 模块化单体。
- `db/migration/`：Flyway MySQL 迁移。
- `templates/`：支付收入与利润本体模板。
- `specs/openapi.yaml`：一期 API 契约。
- `docs/`：产品、架构、查询 DSL 和分析算法设计。

## 本地运行

后端的本地数据库连接保存在被 Git 忽略的 `backend/.env.local.ps1`。不要提交密码；生产环境应使用企业密钥系统，并由内部 SSO/API 网关签发可信身份上下文。

```powershell
cd backend
.\run-mysql-local.ps1
```

```powershell
cd frontend
pnpm install
pnpm dev
```

默认访问 `http://127.0.0.1:5173`，前端将 `/api` 代理到 `http://localhost:18080`。

## 验证

```powershell
cd backend
mvn test

cd ..\frontend
pnpm run typecheck
pnpm run build
```

当前演示身份由前端注入，仅用于本机一期演示；部署时必须由可信内部网关注入并清除客户端自报身份头。
