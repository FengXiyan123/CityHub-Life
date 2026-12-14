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
| [`cityhub-redis-tool-framework`](cityhub-redis-tool-framework/) | Redis 键管理、缓存读写、令牌桶和滑动窗口限流、违规统计及临时封禁。 |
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

`mvn test-compile` 可编译全部模块的主代码和测试代码。运行 [Redis 限流测试](cityhub-redis-tool-framework/cityhub-redis-rate-limit-framework/src/test/java/com/cityhub/RedisRateLimitHandlerTest.java)时需要可用的 Redis，可通过 `-Dspring.data.redis.port=端口号` 指定本地测试实例。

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

## 秒杀动态令牌与防刷

[抢购入口](cityhub-core-service/src/main/java/com/cityhub/controller/VoucherOrderController.java)要求已有登录态，用户身份由 `authorization` 请求头对应的会话确定。访问令牌只用于当前用户和当前券，不能代替登录。

1. `GET /voucher-order/seckill/token/{id}` 领取访问令牌，从响应的 `data` 取值。默认有效期 60 秒；重复申请返回同一枚未使用的令牌，不延长有效期。
2. `POST /voucher-order/seckill/{id}` 将令牌作为 `accessToken` 请求参数传入。先限流，放行后再用 Lua 原子校验并删除令牌。限流或令牌不匹配不会核销有效令牌；核销后即使抢购失败，再次下单也要重新领取。

[RedisRateLimitHandler](cityhub-redis-tool-framework/cityhub-redis-rate-limit-framework/src/main/java/com/cityhub/execute/RedisRateLimitHandler.java) 按券、入口及身份分别计数，先检查 IP 再检查用户。IP 使用 Servlet 容器解析后的地址；部署在反向代理后时，应由可信代理和容器配置真实客户端地址。

| [配置项](cityhub-core-service/src/main/resources/application.yml) | 默认行为 |
| --- | --- |
| `rate-limit.enable-sliding-window` | `false` 使用令牌桶：IP 容量 3，每 5 秒补 3 枚；用户容量 5，每 60 秒补 5 枚。`true` 使用滑动窗口，统计最近窗口内的尝试次数。 |
| `rate-limit.issue`、`rate-limit.seckill` | 分别覆盖签发和下单的 `ip-window-millis`、`ip-max-attempts`、`user-window-millis`、`user-max-attempts`。省略的字段继承全局值，两个入口不共用配额。 |
| `rate-limit.ip-whitelist`、`rate-limit.user-whitelist` | 默认均为空。白名单免限流，仍需登录并按要求核销令牌。 |
| `rate-limit.enable-penalty` | 默认关闭。开启后，同一券下 IP 或用户在 60 秒内累计超限 5 次，临时封禁该维度 300 秒。封禁在签发和下单间共享。 |
| `seckill.access-token.enabled`、`seckill.access-token.ttl-seconds` | 默认开启下单令牌校验，有效期 60 秒。 |

Micrometer 指标 `seckill_rate_limit` 记录入口尝试、放行和拦截。`seckill_access_token_*` 统计新签发、复用、核销成功与失败。

## 异步优惠券抢购

抢购接口返回的是**受理号**，只有查询到已提交的正常订单才表示购买成功。

| POST 路径 | 参数 | 返回值 |
| --- | --- | --- |
| `/voucher-order/seckill/{id}` | 路径中的券 ID 和请求参数 `accessToken` | Redis 预扣成功并提交异步发送后的订单号 |
| `/voucher-order/get/seckill/voucher/order-id` | `{"orderId":"订单号"}` | 当前用户已落库的订单号，否则为空 |
| `/voucher-order/get/seckill/voucher/order-id/by/voucher-id` | `{"voucherId":"券ID"}` | 当前用户购买该券的有效订单号，否则为空 |

1. [抢购服务](cityhub-core-service/src/main/java/com/cityhub/service/impl/VoucherOrderServiceImpl.java)校验会员等级，按需加载库存。[预扣脚本](cityhub-core-service/src/main/resources/lua/seckillVoucher.lua)使用 Redis 时间校验活动窗口，在同一槽位完成库存扣减、已购标记、扣减流水和待确认记录。
2. [订单消费者](cityhub-core-service/src/main/java/com/cityhub/kafka/consumer/SeckillVoucherConsumer.java)使用固定消费组读取 `cityhub-seckill_voucher_topic`，核对 UUID 和预扣流水后，在事务中执行库存条件扣减、写订单、写路由及对账日志。提交后订单缓存保留 60 秒，过期后可按路由查库。若 Kafka 禁止自动建主题，需先创建该主题。
3. 消息超过 `seckill.message-delay-ms`（默认 10 秒）、投递失败或消费失败时，[补偿组件](cityhub-core-service/src/main/java/com/cityhub/cache/RedisVoucherData.java)先查有效订单，再决定补确认、保留已购资格或撤销预扣。库存失效后按数据库库存减去尚未确认的数量重建。
4. [待处理巡检](cityhub-core-service/src/main/java/com/cityhub/task/SeckillPendingTask.java)默认每 30 秒扫描一次，每张券每轮最多处理 100 条超时流水。回滚失败按 `seckill.rollback` 配置退避重试，耗尽后写 `tb_rollback_failure_log` 并上报指标。短信、邮件目前仅保留日志扩展点。

库存、订单和路由可能落在不同库。当前工程使用 Spring 事务，未配置跨库 XA；跨库提交中断、Redis 数据丢失等场景仍需结合对账流水核验。

## 到券提醒与候补发券

商铺页通过 `GET /voucher/list/{shopId}` 获取上架券。下列接口均要求登录，用户身份从当前会话获取。**到券提醒意味着同意自动领券**，订阅成功只代表排队，不预留库存。

| 接口 | 请求体 | 用途 |
| --- | --- | --- |
| `POST /voucher/subscribe` | `{"voucherId":"21"}` | 售罄后加入候补，重复订阅保留顺位 |
| `POST /voucher/unsubscribe` | `{"voucherId":"21"}` | 退出队列，不取消已经生成的订单 |
| `POST /voucher/get/subscribe/status` | `{"voucherId":"21"}` | `0` 未订阅或已取消，`1` 排队中，`2` 已领取 |
| `POST /voucher/get/subscribe/status/batch` | `{"voucherIdList":["21","22"]}` | 最多 100 项，按首次出现顺序返回 `voucherId`、`subscribeStatus` |
| `POST /voucher-order/cancel` | `{"voucherId":"21"}` | 取消本人有效订单，恢复一份库存并排除本次取消人 |
| `GET /voucher/subscribe/notifications` | 无 | 查询本人的自动领券成功通知，最新在前，最多 100 条，连续 30 天无新通知后过期 |

[订阅脚本](cityhub-core-service/src/main/resources/lua/voucherSubscription.lua)在 Redis 中同步维护成员集合、按先后排序的候补队列和状态，过期时间与活动结束时间对齐。退订后再加入会排到队尾，旧申请不能使用新顺位。

订单取消或商家调用 `IVoucherService.updateSeckillVoucherStock` 增加初始库存后，[分配任务](cityhub-core-service/src/main/java/com/cityhub/task/VoucherAllocationTask.java)在事务提交后按释放份数挑选最早符合条件的用户。库存调整仅提供服务层入口。自动发券复用抢购预扣与 Kafka 落单，跳过已购、预扣中和不满足会员规则的用户。订单提交后才移除候补位置、写入站内通知并异步更新店铺每日买家排行。取消时按原下单日回退统计，排行保留 90 天。

发送或消费失败时，补偿不会删除原顺位。Redis 按券合并重试，默认延迟 5 秒、每秒扫描一次，由 `seckill.subscription` 配置。通知写入站内收件箱，未接入外部短信或推送服务。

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
