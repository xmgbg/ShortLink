<div align="center">
  <img src="docs/assets/shortlink-logo-tech.png" width="170" alt="LinkFlow Logo" />
  <h1>LinkFlow</h1>
  <p>短链接管理与访问分析平台</p>
  <p>让分享更轻便，让访问可追踪。</p>
  <p>短链生成 · 分组管理 · 访问分析 · 全栈管理控制台</p>
  <p>
    <img src="https://img.shields.io/badge/Java-17-2563EB?style=flat-square" alt="Java 17" />
    <img src="https://img.shields.io/badge/Spring_Boot-3-16A34A?style=flat-square" alt="Spring Boot 3" />
    <img src="https://img.shields.io/badge/Vue-3-10B981?style=flat-square" alt="Vue 3" />
    <img src="https://img.shields.io/badge/Redis-Stream-DC2626?style=flat-square" alt="Redis Stream" />
    <img src="https://img.shields.io/badge/RocketMQ-5.x-FF6600?style=flat-square" alt="RocketMQ 5" />
    <img src="https://img.shields.io/badge/ShardingSphere-5-7C3AED?style=flat-square" alt="ShardingSphere 5" />
  </p>
  <p><a href="#系统架构">系统架构</a> · <a href="#核心技术栈">技术栈</a> · <a href="#快速开始">快速开始</a></p>
</div>

## 项目介绍

LinkFlow 是一个短链接管理与访问分析平台：把长链接转换为短链接，提供分组管理、批量创建、有效期控制、回收站与访问分析能力。管理端由 Vue 3 控制台承载建链、分组与数据看板；访问端由 `project` 服务处理跳转，借助 Redis 缓存、布隆过滤器与分布式锁降低热路径的数据库依赖，并将访问事件经 Redis Stream 或 RocketMQ 异步落库，统计 PV、UV、独立 IP 以及地域、设备、浏览器等维度。

## 核心能力

| 能力 | 当前实现 |
| --- | --- |
| 短链创建 | 单条与批量创建、有效期设置、目标地址校验 |
| 链接管理 | 分组、分页查询、编辑、回收站恢复与删除 |
| 快速跳转 | Hash + Base62 短码、Redis 缓存、空值缓存、布隆过滤器及互斥锁 |
| 访问分析 | PV、UV、独立 IP，以及地域、设备、浏览器等维度的分析看板 |
| 异步统计 | 访问事件经 Redis Stream 或 RocketMQ 异步投递，支持双通道对账、消费幂等与失败重试 |
| 接口治理 | Gateway 鉴权、Nacos 服务发现、Sentinel 限流、Redis Lua 用户频控 |

## 系统架构

```mermaid
flowchart LR
    C[Vue 3 管理控制台] --> G[Gateway]
    G --> A[Admin 管理服务]
    A --> P[Project 短链服务]
    V[短链访问者] --> P
    P --> R[Redis 缓存与锁]
    P --> D[ShardingSphere / MySQL]
    P --> Q[消息通道：Redis Stream / RocketMQ]
    Q --> S[统计消费者]
    S --> D
```

本地可使用 Aggregation 合并运行 Admin 与 Project；Gateway 在聚合模式下路由管理接口，短链访问直接到达聚合服务。

## 核心技术栈

| 层次 | 技术与用途 |
| --- | --- |
| 后端服务 | Java 17 · Spring Boot 3 · Spring Cloud：服务组织与业务接口 |
| 数据存储 | MySQL · MyBatis-Plus · ShardingSphere：持久化、分片与短链路由 |
| 缓存与事件 | Redis · Redisson · RocketMQ / Redis Stream：缓存、分布式锁与异步统计 |
| 服务治理 | Gateway · Nacos · Sentinel：入口鉴权、服务发现与流量控制 |
| 前端控制台 | Vue 3 · Vite 8 · Element Plus · ECharts 6：管理交互与可视化 |

具体依赖版本以根目录 `pom.xml` 和 `console-vue/package-lock.json` 为准。

## 关键实现

- **短链生成与跳转**：生成短码时结合布隆过滤器和数据库约束处理重复；访问时优先读取缓存，并结合空值缓存和互斥锁双重检查缓解穿透与击穿。
- **分片与路由**：按分组标识组织短链分表，另设完整短链路由表，兼顾管理端分页查询与跳转定位。
- **异步访问分析**：将统计落库移出跳转主链路，访问事件可经 Redis Stream 或 RocketMQ 异步投递；落库按次事务提交，以访问事件唯一键做幂等，失败重试 3 次后进入死信队列，迁移期支持双通道投递与对账。
- **全栈协作**：管理控制台与后端接口串联创建、分享、查询和分析流程；支持聚合运行与服务拆分两种方式。

## 模块导航

| 模块 | 职责 | 默认端口 |
| --- | --- | --- |
| `console-vue` | 链接管理与访问分析界面 | 本文显式指定 8990 |
| `gateway` | 管理 API 路由与身份校验 | 8000 |
| `admin` | 用户、分组与管理端业务入口 | 8002 |
| `project` | 短链创建、跳转与统计处理 | 8001 |
| `aggregation` | 合并 Admin 与 Project，便于本地运行 | 8003 |

## 快速开始

本地首次体验建议采用聚合模式。需要 JDK 17、Maven、MySQL、Redis、Nacos，以及满足 Vite 要求的 Node.js（`20.19+` 的 20.x 或 `22.12+`；本机验证使用 Node.js 24）。

如需切换 RocketMQ（`short-link.mq.type=rocketmq` 或 `both`），还需 NameServer 与 Broker；本地可用 `resources/docker/rocketmq-compose.yml` 启动（无 Docker 时可用二进制包，共用 `resources/docker/broker.conf`）。默认的 `redis-stream` 模式不需要 RocketMQ。

### 1. 获取代码并准备环境

```bash
git clone https://github.com/xmgbg/ShortLink.git
cd ShortLink
```

启动 MySQL、Redis、Nacos；首次运行时创建 `link` 数据库并导入 [建表脚本](resources/database/link.sql)。已有数据时不要重复执行初始化。

已有数据库升级：执行 [增量脚本](resources/database/migrations/001_access_event_key.sql)，为 `t_link_access_logs` 增加 `event_key` 唯一列；历史明细的 `event_key` 为 NULL，不受影响。

参考 [.env.example](.env.example)，为后端进程设置 `SHORTLINK_DB_URL`、`SHORTLINK_DB_USERNAME`、`SHORTLINK_DB_PASSWORD` 和 `SHORTLINK_AES_KEY`。AES Key 使用自己的 16 字节值，同一环境保持一致。Spring Boot 不会自动加载根目录 `.env` 文件。

### 2. 构建并启动后端

在项目根目录执行：

```bash
mvn -DskipTests package
```

分别在两个终端启动服务。聚合服务所在终端需要先配置上述环境变量：

```bash
java -jar aggregation/target/shortlink-aggregation.jar --short-link.domain.default=127.0.0.1:8003
```

```bash
java -jar gateway/target/shortlink-gateway.jar --spring.profiles.active=aggregation
```

### 3. 启动管理控制台

```bash
cd console-vue
npm ci
npm run dev -- --host 127.0.0.1 --port 8990
```

访问 **http://127.0.0.1:8990**，注册用户后创建分组，再创建短链验证跳转和访问统计。目标域名白名单默认关闭。如需启用，先配置 `short-link.goto-domain.white-list.details`，再设置 `DOMAIN_WHITE_LIST_ENABLED=true`。

地域分析需要配置 `AMAP_KEY`；未配置时相关维度可能不完整。

## 消息中间件切换

| `short-link.mq.type` | 生产端 | 消费端 | 用途 |
| --- | --- | --- | --- |
| `redis-stream`（默认） | Redis Stream | Redis Stream 消费者 | 不引入额外中间件 |
| `rocketmq` | RocketMQ（`asyncSend`） | RocketMQ 消费者，失败重试 3 次后进入死信队列 | 需要重试、死信与削峰 |
| `both` | 两个通道同时投递 | 仅 RocketMQ 消费 | 迁移期间对账 |

启动时通过参数切换，不需要改代码：

```bash
java -jar aggregation/target/shortlink-aggregation.jar --short-link.mq.type=rocketmq
```

RocketMQ 本地环境可用 `resources/docker/rocketmq-compose.yml` 启动（NameServer 9876、Broker 10911、Dashboard 8180）。双跑对账脚本见 `resources/rocketmq/reconcile.py`。

## 统计口径

- **PV**：访问次数，同一访客多次访问重复计数。
- **UV**：按短链颁发的 `uv` Cookie 去重，有效期 30 天；换设备或清 Cookie 视为新访客。
- **UIP**：按来源 IP 去重，同一出口 IP 下的多台设备算 1 个。
- **跨日**：以服务器时区（UTC+8）0 点为界。
- **按天趋势与今日快照**：其中的 UV/UIP 为当日首次出现的访客/IP。
- **爬虫与机器访问**：无法识别，会一并计入统计。

## 数据库迁移与测试

- 首次部署导入 `resources/database/link.sql`；增量脚本放在 `resources/database/migrations/`，已有库按顺序执行。
- 运行测试：`mvn test`。
