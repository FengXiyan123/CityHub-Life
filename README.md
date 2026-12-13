# CityHub-Life

CityHub-Life 是一个正在重构的本地生活服务项目，围绕商铺查询、探店笔记、用户关注和优惠券订单组织业务。后端使用 Java 17、Spring Boot 3、MyBatis-Plus 和 ShardingSphere-JDBC；前端使用 Vue 3、Vite、Pinia 和 Element Plus。

**当前状态：** 后端主代码可以编译，但还不能完成前后端业务联调。例如，前端已调用 `/user/login`，而后端尚无对应的控制器，[登录服务](cityhub-core-service/src/main/java/com/cityhub/service/impl/UserServiceImpl.java)也尚未实现。

## 项目结构

后端根项目为 [`com.cityhub:cityhub-life`](pom.xml)。它直接聚合 8 个模块，加上嵌套的子模块共 20 个。`cityhub-vue3` 和 `sql` 独立于 Maven 构建。

| 目录 | 用途 |
| --- | --- |
| [`cityhub-core-service`](cityhub-core-service/) | Spring Boot 启动入口，包含业务实体、Mapper、服务接口及实现。 |
| [`cityhub-common`](cityhub-common/) | 公共常量、枚举、异常和工具类。 |
| [`cityhub-parameter`](cityhub-parameter/) | 优惠券、订单和订阅等业务使用的 DTO、VO。 |
| [`cityhub-sharding`](cityhub-sharding/) | 分库分表相关依赖和兼容代码；实际分片规则在核心服务中。 |
| [`cityhub-id-generator-framework`](cityhub-id-generator-framework/) | 分布式 ID 生成器模块，待实现。 |
| [`cityhub-mq-framework`](cityhub-mq-framework/) | `MessageExtend` 封装消息 UUID、业务键、生产时间和载荷；具体抢购消息的收发在核心服务。 |
| [`cityhub-redis-tool-framework`](cityhub-redis-tool-framework/) | `RedisKeyManage` 定义键模板，`RedisKeyBuild` 生成业务键，`RedisCache` 负责读写和删除。限流模块待实现。 |
| [`cityhub-redisson-framework`](cityhub-redisson-framework/) | 商铺和秒杀券共用的 ID 布隆过滤器，以及分布式锁、幂等、延迟队列等模块。 |
| [`cityhub-vue3`](cityhub-vue3/) | 商铺、探店笔记和用户页面。 |
| [`sql`](sql/) | 本地开发用的 MySQL 建库脚本和两个分库的数据脚本。 |

## 编译后端

在根 `pom.xml` 所在目录执行以下命令。先用 `mvn -v` 确认 Maven 使用的是 JDK 17。仅编译主代码不需要启动 MySQL、Redis 或 Kafka。

```sh
mvn -v
mvn validate
mvn compile
```

`validate` 和 `compile` 已在 JDK 17 下通过。完整测试目前会停在测试编译阶段：[Redis 限流测试](cityhub-redis-tool-framework/cityhub-redis-rate-limit-framework/src/test/java/com/cityhub/RedisRateLimitHandlerTest.java)引用的 `RateLimitHandler` 和 `RateLimitScene` 尚未实现。

## 商铺与秒杀券详情缓存

| 接口 | 读取路径 | 过期策略 |
| --- | --- | --- |
| `GET /shop/{id}` | Redis → 商铺表 | 30 分钟，额外随机增加 0～59 秒 |
| `GET /voucher/seckill/{id}` | Caffeine → Redis → 秒杀券表和优惠券表 | Redis 按活动结束时间过期，本地最多 60 秒、10,000 条；详情不提供实时库存 |

从 [ShopServiceImpl.queryByIdV4](cityhub-core-service/src/main/java/com/cityhub/service/impl/ShopServiceImpl.java) 和 [SeckillVoucherServiceImpl.queryByVoucherId](cityhub-core-service/src/main/java/com/cityhub/service/impl/SeckillVoucherServiceImpl.java) 可以直接查看两条查询流程。启动时按每批 500 条加载两个布隆过滤器。过滤器就绪前放行查询；就绪后拦截确定不存在的 ID。缓存未命中时按 ID 加锁，拿到锁后再次检查详情和空值。等待锁超过 2 秒会返回繁忙，避免所有请求同时查库。

只有数据库确认不存在时才写入独立的空值标记，Redis 保存 2 分钟。以券 21 为例，`cityhub:seckill:voucher:{21}`、`cityhub:seckill:voucher_null:{21}` 和 `cityhub:seckill:stock:{21}` 分别存放详情、空值标记和独立库存。三个键使用相同的 `{21}`，能在 Redis Cluster 的同一槽位内一起失效。

业务写入使用 `saveShop`、`update`、`addSeckillVoucher` 和 `updateSeckillVoucher`，由 Spring 事务在提交后清理缓存。直接执行 SQL 会绕过过滤器和缓存维护，批量导入后应重新预热过滤器并清理受影响的缓存。

秒杀券变更通过 [失效发布器](cityhub-core-service/src/main/java/com/cityhub/cache/SeckillVoucherCacheInvalidationPublisher.java) 清理当前实例和 Redis，再交给 [Kafka 生产者](cityhub-core-service/src/main/java/com/cityhub/kafka/producer/SeckillVoucherInvalidationProducer.java) 通知各实例。默认主题为 `cityhub-seckill_voucher_cache_invalidation_topic`，死信主题追加 `.DLQ`。若集群不允许自动建主题，请提前创建这两个主题。

每个实例独立消费广播；发送失败时按 `cache.invalidation` 配置退避重试，[死信消费者](cityhub-core-service/src/main/java/com/cityhub/kafka/consumer/SeckillVoucherInvalidationDlqConsumer.java)仅审计，不自动重放。发送任务保存在进程内，最多同时处理 1,024 条；超限记录 `AUDIT` 和 `seckill_invalidation_overload`。进程异常退出、过载或 Kafka 故障可能导致漏收通知，本地缓存以短过期时间兜底。

## 异步优惠券抢购

以下接口需要登录态，用户身份来自 `authorization` 请求头对应的会话。抢购接口返回的是**受理号**，只有查询到已提交的正常订单才表示购买成功。现有前端下单前还会请求动态令牌；令牌签发、限流、取消和候补发券属于后续模块。

| POST 路径 | 参数 | 返回值 |
| --- | --- | --- |
| `/voucher-order/seckill/{id}` | 路径中的券 ID | Redis 预扣成功并提交异步发送后的订单号 |
| `/voucher-order/get/seckill/voucher/order-id` | `{"orderId":"订单号"}` | 当前用户已落库的订单号，否则为空 |
| `/voucher-order/get/seckill/voucher/order-id/by/voucher-id` | `{"voucherId":"券ID"}` | 当前用户购买该券的有效订单号，否则为空 |

1. [抢购服务](cityhub-core-service/src/main/java/com/cityhub/service/impl/VoucherOrderServiceImpl.java)校验会员等级，按需加载库存。[预扣脚本](cityhub-core-service/src/main/resources/lua/seckillVoucher.lua)使用 Redis 时间校验活动窗口，在同一槽位完成库存扣减、已购标记、扣减流水和待确认记录。
2. [订单消费者](cityhub-core-service/src/main/java/com/cityhub/kafka/consumer/SeckillVoucherConsumer.java)使用固定消费组读取 `cityhub-seckill_voucher_topic`，核对 UUID 和预扣流水后，在事务中执行库存条件扣减、写订单、写路由及对账日志。提交后订单缓存保留 60 秒，过期后可按路由查库。若 Kafka 禁止自动建主题，需先创建该主题。
3. 消息超过 `seckill.message-delay-ms`（默认 10 秒）、投递失败或消费失败时，[补偿组件](cityhub-core-service/src/main/java/com/cityhub/cache/RedisVoucherData.java)先查有效订单，再决定补确认、保留已购资格或撤销预扣。库存失效后按数据库库存减去尚未确认的数量重建。
4. [待处理巡检](cityhub-core-service/src/main/java/com/cityhub/task/SeckillPendingTask.java)默认每 30 秒扫描一次，每张券每轮最多处理 100 条超时流水。回滚失败按 `seckill.rollback` 配置退避重试，耗尽后写 `tb_rollback_failure_log` 并上报指标。短信、邮件目前仅保留日志扩展点。

库存、订单和路由可能落在不同库。当前工程使用 Spring 事务，未配置跨库 XA；跨库提交中断、Redis 数据丢失等场景仍需结合对账流水核验。

## 初始化本地数据库

**仅在新建的开发库或可覆盖的测试库中导入。** 两个分库脚本都包含 `DROP TABLE IF EXISTS`，重新执行会替换同名表及其数据。以下命令从项目根目录执行，把 `YOUR_MYSQL_USER` 换成有建库、建表权限的本地 MySQL 用户名；`-p` 会提示输入密码。

```sh
mysql -h 127.0.0.1 -P 3306 -u YOUR_MYSQL_USER -p < sql/1_create_database.sql
mysql -h 127.0.0.1 -P 3306 -u YOUR_MYSQL_USER -p < sql/cityhub_0.sql
mysql -h 127.0.0.1 -P 3306 -u YOUR_MYSQL_USER -p < sql/cityhub_1.sql
```

[ShardingSphere 配置](cityhub-core-service/src/main/resources/shardingsphere.yaml)将 `ds_0`、`ds_1` 分别映射到 `cityhub_0`、`cityhub_1`。导入后，请把两个数据源的连接地址和账号调整为本机配置。[应用配置](cityhub-core-service/src/main/resources/application.yml)中，后端端口为 `8081`，Redis 默认为 `127.0.0.1:6379`，Kafka 默认为 `localhost:9092`。

## 本地开发入口

**后端：** 在 IntelliJ IDEA 中用根 `pom.xml` 导入整个项目，选择 `cityhub-core-service` 模块，运行 [`CityHubLifeApplication`](cityhub-core-service/src/main/java/com/cityhub/CityHubLifeApplication.java) 的 `main` 方法。

**前端：** 安装 Node.js 和 pnpm 后，从项目根目录执行：

```sh
cd cityhub-vue3
pnpm install
pnpm dev
```

打开终端中 Vite 输出的本地地址。[开发代理](cityhub-vue3/vite.config.js)会把 `/api` 请求转发到 `http://localhost:8081` 并去掉 `/api` 前缀；页面可以独立开发，接口联调取决于相应后端业务的实现进度。

## 许可证

[Apache License 2.0](LICENSE)
