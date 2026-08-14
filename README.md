# CityHub-Life

基于 Spring Boot + MyBatis-Plus + Redis + RabbitMQ 的本地生活服务平台后端，功能涵盖商铺浏览、探店博客、用户社交、秒杀优惠券。

[![Java](https://img.shields.io/badge/Java-8-orange?logo=openjdk&logoColor=white)](https://www.oracle.com/java/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-2.3.12-brightgreen?logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![MyBatis-Plus](https://img.shields.io/badge/MyBatis--Plus-3.4.3-blue)](https://baomidou.com/)
[![Redis](https://img.shields.io/badge/Redis-red?logo=redis&logoColor=white)](https://redis.io/)
[![RabbitMQ](https://img.shields.io/badge/RabbitMQ-orange?logo=rabbitmq&logoColor=white)](https://www.rabbitmq.com/)
[![MySQL](https://img.shields.io/badge/MySQL-8.0-blue?logo=mysql&logoColor=white)](https://www.mysql.com/)
[![License](https://img.shields.io/badge/License-MIT-yellow)](LICENSE)

---

## 技术选型 — 从问题到方案

### 1. 数据库性能瓶颈 → Redis 缓存

**问题**：商铺信息、优惠券等热点数据频繁查询 MySQL，数据库压力大，响应慢。

**方案**：引入 Redis 缓存热点数据，设计三级防护：

| 场景 | 问题 | 手段 |
|------|------|------|
| 缓存穿透 | 恶意查询不存在的数据绕过缓存直击数据库 | 空值缓存：查不到的 key 也缓存空值，短期有效 |
| 缓存击穿 | 热点 key 过期瞬间大量请求涌入数据库 | 互斥锁：只让一个线程重建缓存；逻辑过期：旧数据先返回，异步重建 |
| 缓存雪崩 | 大量 key 同时过期 | TTL 加随机偏移，避免集中失效 |

**提升**：数据库访问降低 90%+，接口响应从数十 ms 降至个位数 ms。

---

### 2. 按距离搜商铺 → Redis GEO

**问题**：用户需要查找附近商铺，MySQL 无法高效处理地理空间距离计算。

**方案**：将商铺坐标存入 Redis GEO 数据结构，利用 `GEOSEARCH` 按经纬度查询 5km 内商铺并返回距离排序。

**提升**：地理位置查询由 O(n) 降至 O(log n)，无需引入 PostGIS 等重型扩展。

---

### 3. 秒杀超卖 + 一人一单 → Lua 脚本原子操作

**问题**：秒杀场景下，查询库存和扣减库存分两步执行，并发时会出现超卖；同时要保证一人一单。

**方案**：将"校验库存 → 校验重复下单 → 扣库存 → 记录用户"四步写入一个 Lua 脚本，在 Redis 中一次性原子执行，返回不同错误码区分失败原因。

```lua
-- 一次 Redis 调用完成：库存检查 + 重复判断 + 库存扣减 + 用户记录
```

**提升**：杜绝超卖，校验逻辑网络开销从多次 Redis 往返降为一次，秒杀 TPS 提升数十倍。

---

### 4. 秒杀写库压力 → RabbitMQ 异步削峰

**问题**：秒杀成功后的订单写入 MySQL，高并发下数据库连接池耗尽、写入延迟飙升。

**方案**：Redis 抢券成功后，将订单消息发送 RabbitMQ，异步消费写入 MySQL。普通队列消费失败后 10s 转入死信队列兜底重试，消费者端做幂等判断（订单 ID 查重）。

**提升**：解耦抢券与写库，数据库写入压力可控；死信队列保证订单不丢失。

---

### 5. 分布式场景下的并发互斥 → Redisson + 自定义 Lua 锁

**问题**：多实例部署时，JVM 级别的锁失效，缓存重建等操作需要跨实例互斥。

**方案**：
- **Redisson**：封装了 WatchDog 自动续期、可重入锁，API 贴近 JDK `Lock` 接口
- **自定义锁**（`SimpleRedisLock`）：基于 `SETNX` + Lua 脚本释放，释放时校验线程标识防止误删他人锁

**提升**：分布式环境下保证关键操作互斥，WatchDog 避免业务未完成锁已过期。

---

### 6. 点赞排序 + 关注 Feed 流 → Redis ZSet

**问题**：博文点赞需要按时间排序展示最早点赞的用户；用户关注的博主发新笔记，需要推送给粉丝并支持时间线滚动查询。

**方案**：
- **点赞**：`ZADD blog:liked:{id} userId timestamp`，按 score（时间戳）排序取 Top5
- **Feed 流**：发笔记时写入所有粉丝的收件箱 `ZADD feed:{followerId} blogId timestamp`，粉丝按 `ZREVRANGEBYSCORE` 滚动分页

**提升**：点赞排序和 Feed 流查询均为 O(log n)，无需 MySQL `ORDER BY time` 全表扫描。

---

### 7. 用户签到统计 → Redis BitMap

**问题**：签到数据日积月累，用 MySQL 存储会产生大量行，统计"连续签到天数"需要复杂 SQL。

**方案**：以用户 ID + 年月为 key，每个 bit 代表当天是否签到。`SETBIT` 签到，`BITFIELD` 取整月签到位图，位运算遍历统计连续 1 的个数。

**提升**：一个月签到仅占 31 bit（约 4 字节），1 亿用户也不过几百 MB；连续天数统计全程位运算，极快。

---

### 8. 分布式全局唯一 ID → Redis 自增 + 时间戳

**问题**：订单 ID 需要全局唯一且递增，数据库自增在分库分表或高并发下有瓶颈。

**方案**：`RedisIdWorker` 采用 Snowflake 变体：高 32 位为当前时间戳（相对基准时间），低 32 位为 Redis `INCR` 序列号，按天划分 key 自动重置序列号。

**提升**：全局唯一、趋势递增、不依赖数据库，单机每秒可生成数百万 ID。

---

### 9. 无状态会话认证 → Token + Redis Hash

**问题**：传统 `HttpSession` 依赖应用服务器内存，分布式部署时需做 Session 共享，扩展性差。

**方案**：登录后生成 UUID Token，用户信息存 Redis Hash，客户端每次请求携带 Token。`RefreshTokenInterceptor` 拦截请求刷新 TTL 并存入 ThreadLocal，`LoginInterceptor` 校验登录态。

**提升**：无状态认证，方便水平扩展，Token 30 分钟无操作自动续期。
