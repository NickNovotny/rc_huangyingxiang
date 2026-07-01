# API 通知投递服务

企业内部通知投递服务：接收业务系统提交的 HTTP 通知请求，可靠投递到外部供应商 API。

## 对问题的理解

多个业务系统需要在关键事件发生时通知外部供应商。核心诉求：**稳定、可靠地送达**。业务系统不关心返回值，只关心投递结果。本质上是一个异步 HTTP 任务队列 + 重试系统。

## 整体架构

```
业务系统 --POST--> /api/v1/notify/submit --> MySQL (PENDING)
                                       |
                                  ThreadPool
                                       |
                                  RestTemplate (按业务类型独立配置)
                                       |
                                  HTTP --> 外部供应商 API
                                       |
                                  MySQL (SUCCESS / FAILED)
                                       ↑
                                  RetryScheduler (定时扫描重试)
```

### 核心组件

| 组件 | 技术选型 | 说明 |
|------|---------|------|
| Web 服务 | Spring Boot | REST 接口接收通知任务 |
| 持久化 | MySQL + JPA | 投递任务表，记录状态/重试次数/错误信息 |
| 异步队列 | 内存线程池 | 任务入库后立即投递到线程池执行 |
| HTTP 客户端 | RestTemplate（按业务类型独立实例） | 每种业务类型独立配置超时，互不干扰 |
| 定时重试 | Spring @Scheduled | 扫描超时的 FAILED 任务重新投递 |

## 系统边界

### 解决的问题
- **异步投递**：业务系统提交后立即返回，不阻塞
- **可靠重试**：外部 API 失败时自动重试，指数退避
- **按业务类型隔离**：不同供应商独立的 HTTP 客户端配置（超时、连接池）
- **状态查询**：提供任务状态查询接口和看板接口

### 明确不解决的问题
- **幂等保证**：不替业务系统保证幂等。投递语义为"至少一次"，外部 API 自身需要处理重复通知
- **消息排序**：同一业务事件的通知不保证严格顺序
- **加密/签名**：不在本层做请求签名或加密，由业务系统在 headers/body 中自行处理
- **多机部署**：当前为单机部署，定时重试在同一实例执行。多机会有重复投递风险（但结合"至少一次"语义可以接受）

## 可靠性与失败处理

### 投递语义：**至少一次（At-Least-Once）**

选择理由：
- 业务系统只关心"送达"，不关心"恰好一次"
- "至多一次"意味着失败即丢弃，不符合需求
- "恰好一次"需要外部 API 配合幂等键，复杂度与收益不成正比

### 失败策略

1. **即时重试窗口**：任务失败后进入 FAILED 状态，记录 nextRetryAt
2. **指数退避**：重试间隔 10s → 30s → 1min → 5min → 10min（上限10分钟）
3. **最大重试次数**：默认 5 次，提交时可自定义
4. **超时隔离**：不同业务类型独立配置连接/读取超时，慢的供应商不影响其他

### 长期不可用的外部系统

超过最大重试次数后任务标记为最终 FAILED，不再自动重试。运维通过 dashboard 接口发现并决策（人工介入或修改配置重新提交）。

## 关键工程决策与取舍

### 为什么选 MySQL 而不是消息队列？

| 方案 | 优点 | 缺点 |
|------|------|------|
| MySQL（当前选择） | 无额外中间件、状态可查、天然持久化 | 高并发下有锁竞争 |
| RabbitMQ/Kafka | 削峰、多机消费 | 引入运维复杂度、需要额外组件 |

MVP 阶段 MySQL 足够，且任务本身就需要持久化记录状态。加消息队列是"为了用而用"。

### 为什么按业务类型独立 HTTP 客户端？

拒绝所有业务共享一个 RestTemplate。原因：
- 广告 API 响应快但偶尔超时，适合短超时（2s/3s）
- CRM API 处理慢，需要较长超时（3s/5s）
- 库存 API 要求快速失败，超时最短（1s/2s）
- 独立客户端使一个供应商的慢请求不会占满连接池影响其他

### 为什么不用 Spring Retry？

Spring Retry 适合同步调用链中的即时重试。本场景需要**定时扫描 + 持久化 + 指数退避**，与 Spring Retry 的内存模型不匹配。

## 演进方向

如果流量/复杂度显著增长：

1. **引入消息队列**：MySQL → RabbitMQ/Kafka 做任务队列，MySQL 只存状态不当事务队列
2. **多机部署**：定时重试改为分布式调度（Redis lock 或 XXL-JOB）避免重复消费
3. **可观测性**：接入 Prometheus 指标（投递成功率、延迟分布）+ 告警
4. **动态配置**：将业务类型客户端配置从 yaml 迁移到配置中心，支持热更新

## 快速开始

### 前置条件
- JDK 21+
- MySQL 8.x

### 初始化数据库
```sql
CREATE DATABASE notification CHARACTER SET utf8mb4;
```

### 修改配置
编辑 `src/main/resources/application.yml` 中的数据库连接信息。

### 启动
```bash
mvn spring-boot:run
```

### API 示例

提交通知：
```bash
curl -X POST http://localhost:8080/api/v1/notify/submit \
  -H "Content-Type: application/json" \
  -d '{
    "url": "https://ad-vendor.example.com/webhook/register",
    "method": "POST",
    "businessType": "ad",
    "headers": "{\"Content-Type\":\"application/json\"}",
    "body": "{\"userId\":123,\"event\":\"register\"}",
    "maxAttempts": 5
  }'
```

查询状态：
```bash
curl http://localhost:8080/api/v1/notify/status?id=1
```

查看看板：
```bash
curl http://localhost:8080/api/v1/notify/dashboard
```
