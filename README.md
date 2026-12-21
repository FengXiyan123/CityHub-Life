# CityHub-Life

![Java 17](https://img.shields.io/badge/Java-17-ED8B00?style=flat-square&logo=openjdk&logoColor=white)
![Spring Boot 3.5.4](https://img.shields.io/badge/Spring_Boot-3.5.4-6DB33F?style=flat-square&logo=springboot&logoColor=white)
![MySQL](https://img.shields.io/badge/MySQL-4479A1?style=flat-square&logo=mysql&logoColor=white)
![Redis](https://img.shields.io/badge/Redis-DC382D?style=flat-square&logo=redis&logoColor=white)
![Apache Kafka](https://img.shields.io/badge/Apache_Kafka-231F20?style=flat-square&logo=apachekafka&logoColor=white)
![Vue.js 3](https://img.shields.io/badge/Vue.js-3-4FC08D?style=flat-square&logo=vuedotjs&logoColor=white)
![Vite 6](https://img.shields.io/badge/Vite-6-646CFF?style=flat-square&logo=vite&logoColor=white)
![Maven](https://img.shields.io/badge/Maven-C71A36?style=flat-square&logo=apachemaven&logoColor=white)

**本地生活服务平台 · 商铺发现、探店社区与限量优惠券抢购**

[1. 项目简介](#1-项目简介) · [2. 项目运行截图](#2-项目运行截图) · [3. 项目解决的问题](#3-项目解决的问题) · [4. 技术亮点与创新点](#4-技术亮点与创新点) · [5. 项目结构](#5-项目结构) · [6. 本地启动](#6-本地启动) · [7. 开发者说明](#7-开发者说明) · [8. 压测说明](#8-压测说明)

<details>
<summary>展开完整目录</summary>

- [1. 项目简介](#1-项目简介)
  - [1.1 业务功能](#11-业务功能)
  - [1.2 技术栈](#12-技术栈)
- [2. 项目运行截图](#2-项目运行截图)
  - [2.1 移动端：发现附近好店](#21-移动端发现附近好店)
  - [2.2 桌面端：查看商铺与抢购优惠券](#22-桌面端查看商铺与抢购优惠券)
- [3. 项目解决的问题](#3-项目解决的问题)
- [4. 技术亮点与创新点](#4-技术亮点与创新点)
  - [4.1 商铺与秒杀券采用不同的缓存策略](#41-商铺与秒杀券采用不同的缓存策略)
  - [4.2 从抢购受理到订单确认](#42-从抢购受理到订单确认)
  - [4.3 让每次预扣都能追踪到最终结果](#43-让每次预扣都能追踪到最终结果)
  - [4.4 让退回的库存按候补顺位重新分配](#44-让退回的库存按候补顺位重新分配)
    - [4.4.1 候补自动发券实测](#441-候补自动发券实测)
  - [4.5 分库分表后的订单定位](#45-分库分表后的订单定位)
- [5. 项目结构](#5-项目结构)
- [6. 本地启动](#6-本地启动)
  - [6.1 准备环境与数据库](#61-准备环境与数据库)
  - [6.2 启动后端和前端](#62-启动后端和前端)
    - [6.2.1 启动后端](#621-启动后端)
      - [6.2.1.1 使用 IntelliJ IDEA 启动](#6211-使用-intellij-idea-启动)
      - [6.2.1.2 使用命令行打包运行](#6212-使用命令行打包运行)
    - [6.2.2 启动前端](#622-启动前端)
  - [6.3 登录并体验业务](#63-登录并体验业务)
- [7. 开发者说明](#7-开发者说明)
  - [7.1 接口约定与常用入口](#71-接口约定与常用入口)
  - [7.2 管理操作与配置](#72-管理操作与配置)
- [8. 压测说明](#8-压测说明)
  - [8.1 测试环境与口径](#81-测试环境与口径)
  - [8.2 商铺详情热点查询](#82-商铺详情热点查询)
  - [8.3 秒杀抢购与实际落库](#83-秒杀抢购与实际落库)
  - [8.4 故障验证与最终对账](#84-故障验证与最终对账)
  - [8.5 如何复跑](#85-如何复跑)

</details>

## 1. 项目简介

CityHub-Life 是一个前后端分离的本地生活服务项目。用户可以查找附近的商铺，阅读和发布探店笔记，关注感兴趣的作者，也可以在商铺详情页抢购限量优惠券。券售罄后，用户可以加入候补；有人取消领取或商家补货时，系统会按顺序为符合条件的用户自动发券。

项目围绕两个高并发场景展开：**大量用户同时查一家店时，如何减少数据库回源；大量用户同时抢一张券时，如何确认券发给了谁、库存是否正确。** 前者通过分层缓存和互斥重建降低读压力，后者通过 Redis 预扣、Kafka 异步落单、超时补偿和分片对账跟踪每一份库存。

**本地双实例实测**：商铺详情在 100 并发下达到 **23,803 QPS**，P95 为 **7.34 ms**；10,000 个独立账号按每秒 180 次提交抢购，全部落库。更高压力下出现了消费积压，详见[压测结果与适用范围](#8-压测说明)。

### 1.1 业务功能

| 场景 | 已实现的功能 |
| --- | --- |
| 用户与会员 | 验证码注册登录、跨实例共享会话、退出、个人资料查询、会员等级、签到与连续天数统计 |
| 商铺发现 | 分类浏览、名称搜索、商铺详情、基于 Redis GEO 的 5 km 附近商铺查询与距离分页 |
| 探店社区 | 图文笔记、上传与删除未发布图片、热门笔记、点赞与点赞名单、关注与共同关注、关注动态滚动分页 |
| 优惠券 | 商铺券列表、开抢提醒、会员资格判断、限量抢购、订单确认与取消、候补自动发券、站内通知 |
| 运营管理 | 管理员接口支持商铺维护、会员调级、发券、调整库存、调度提醒和手动对账 |

### 1.2 技术栈

| 层次 | 技术选型 |
| --- | --- |
| 前端 | Vue 3、JavaScript、Vite、Vue Router、Pinia、Axios、Element Plus |
| 后端 | Java 17、Spring Boot 3.5.4、MyBatis-Plus 3.5.7、Maven |
| 存储与分片 | MySQL、ShardingSphere-JDBC 5.3.2 |
| 缓存与并发控制 | Caffeine、Redis、Lua、Redisson |
| 异步处理与监控 | Kafka、Spring Kafka、Spring Boot Actuator、Micrometer、Prometheus |

## 2. 项目运行截图

### 2.1 移动端：发现附近好店

| 首页与热门探店 | 附近商铺按距离排序 | 图文笔记与关注 |
| :---: | :---: | :---: |
| ![首页分类和热门探店笔记](images/screenshots/home.png) | ![杭州示例位置附近的美食商铺](images/screenshots/nearby.jpg) | ![探店笔记详情和作者关注入口](images/screenshots/note.png) |

### 2.2 桌面端：查看商铺与抢购优惠券

商铺详情页并排展示店铺信息和可领取的优惠券。下图中的限量券仅剩 1 张，售罄后的操作见[候补自动发券实测](#441-候补自动发券实测)。

![桌面端商铺详情与双人晚餐代金券抢购入口](images/screenshots/shop.png)

<details>
<summary>查看更多：验证码登录、发布笔记、站内通知</summary>

| 验证码登录 | 发布探店笔记 | 自动发券通知 |
| :---: | :---: | :---: |
| ![验证码登录与注册](images/screenshots/login.png) | ![上传照片、填写笔记和关联商铺](images/screenshots/publish.png) | ![候补发券成功后收到的站内通知](images/screenshots/notice.png) |

</details>

## 3. 项目解决的问题

| 业务问题 | CityHub-Life 的处理方式 |
| --- | --- |
| 热门商铺缓存刚过期，数百个请求同时到达，谁来查库？ | 按商铺 ID 加锁，拿到锁后再次查缓存。首个请求完成回填后，其余请求复用结果。 |
| 大量不存在的商铺或券 ID 反复请求，如何避免无效查询？ | 布隆过滤器拦截确定不存在的 ID；数据库确认查无记录时，再写入短期空值标记。 |
| 券详情可以缓存，库存却一直在变，如何避免读到旧库存后重复售卖？ | 详情快照不包含实时库存。抢购时由 Redis Lua 检查活动、库存和已购资格，数据库落单时再做条件扣减。 |
| 客户端重复点击，或拿同一张凭证反复请求怎么办？ | 签发和下单分别按 IP、用户限流。一次性令牌绑定用户和券，预扣时再检查一人一券。 |
| Redis 已经扣了库存，订单却没写进 MySQL，库存去哪了？ | 预扣时写入可追踪的待确认记录。发送失败、消费超时或写库失败时，核对订单和预扣归属，再决定确认或退还。 |
| 订单分散在多个库表，用户只有订单号，怎么查单？ | 按订单号查路由表，取回用户 ID 和券 ID，定位订单分片并核对当前用户。 |
| 售罄后零星退回的券，怎样分给排队用户？ | 取消和补货触发候补分配，按顺位复核资格。自动发券复用正常下单流程，订单提交后才通知用户。 |

## 4. 技术亮点与创新点

### 4.1 商铺与秒杀券采用不同的缓存策略

| 查询入口 | 详情读取顺序 | 过期策略 |
| --- | --- | --- |
| [商铺详情](cityhub-core-service/src/main/java/com/cityhub/service/impl/ShopServiceImpl.java) `GET /shop/{id}` | Redis → MySQL | 30 分钟加 0～59 秒随机偏移，分散批量过期时间 |
| [秒杀券详情](cityhub-core-service/src/main/java/com/cityhub/service/impl/SeckillVoucherServiceImpl.java) `GET /voucher/seckill/{id}` | Caffeine → Redis → 秒杀券表与优惠券表 | Redis 按活动结束时间过期；本地最多 10,000 条，每条最长 60 秒 |

两条路径都在回源前检查布隆过滤器和空值标记，在重建锁内再次检查缓存。过滤器初始化完成前放行查询，避免刚启动时把有效 ID 拦掉。数据库确认不存在的记录在 Redis 中标记 2 分钟。

秒杀券变更时，[失效发布器](cityhub-core-service/src/main/java/com/cityhub/cache/SeckillVoucherCacheInvalidationPublisher.java)清理缓存并通过 Kafka 通知其他实例。**订单消息由同一消费组分担，缓存失效消息由每个实例独立接收**。失效广播发送失败会退避重试，耗尽后进入死信主题供审计；漏收广播的实例依靠本地短过期时间淘汰旧快照。

![商铺与秒杀券的缓存读取、重建和跨实例失效](images/architecture/cache.svg)

### 4.2 从抢购受理到订单确认

**抢购接口返回的订单号表示请求已受理。前端只有查到已提交的有效订单，才显示“领取成功”。**

1. **领令牌。** [抢购入口](cityhub-core-service/src/main/java/com/cityhub/controller/VoucherOrderController.java)从登录会话获取用户身份，为当前用户和券签发默认有效期 60 秒的令牌。重复申请复用未消费的令牌，不延长有效期。
2. **限流与核销。** 下单先限流，再通过 Lua 原子校验并删除令牌。限流拒绝不会消耗有效令牌；令牌核销后，如需重新下单必须重新申请。
3. **预扣库存。** [抢购服务](cityhub-core-service/src/main/java/com/cityhub/service/impl/VoucherOrderServiceImpl.java)检查会员资格。[Lua 脚本](cityhub-core-service/src/main/resources/lua/seckillVoucher.lua)以 Redis 时间判断活动窗口，在同一次执行中扣库存、占用领取资格、记录归属订单、扣减流水和待确认项。
4. **异步落单。** [Kafka 消费者](cityhub-core-service/src/main/java/com/cityhub/kafka/consumer/SeckillVoucherConsumer.java)核对消息 UUID 和预扣流水，执行数据库库存条件扣减，写入订单、路由和对账日志。业务处理或补偿完成后再手动确认消费位点。
5. **确认结果。** [前端抢购逻辑](cityhub-vue3/src/composables/useVoucher.js)优先按受理号查单。网络中断导致未拿到受理号时，可按券 ID 查本人订单；结果不明确时提供“重新查询”，避免再次提交抢购。

![动态令牌、Redis 预扣、Kafka 落单和前端查单时序](images/architecture/seckill.svg)

### 4.3 让每次预扣都能追踪到最终结果

假设数据库还有 10 张券，Redis 已受理 8 笔，消费者尚未落单。此时库存缓存失效，如果直接把数据库的 10 张写回 Redis，就会把正在排队的 8 张再次出售。项目重建库存时扣除待确认份额，得到 **10 − 8 = 2 张可售券**。这也是双实例暂停消费者验收时实际验证过的场景。

| 异常场景 | 处理机制 |
| --- | --- |
| 发送失败、消费超过默认 10 秒窗口、数据库写入失败 | [补偿组件](cityhub-core-service/src/main/java/com/cityhub/cache/RedisVoucherData.java)先查有效订单。已提交的补确认，未落单的核对归属后撤销预扣，避免旧消息释放用户后续新单的资格。 |
| 进程在预扣后退出，回调未执行 | [待确认巡检](cityhub-core-service/src/main/java/com/cityhub/task/SeckillPendingTask.java)默认每 30 秒扫描超时流水。回滚重试耗尽后记录到 `tb_rollback_failure_log`。 |
| 订单、库存和流水不一致 | [对账任务](cityhub-core-service/src/main/java/com/cityhub/service/impl/ReconciliationTaskServiceImpl.java)核对有效订单的一次扣减、取消订单的一扣一还，并独立扫描没有对应订单的恢复流水。依据数据库记录补回缺失流水，发现库存偏差时使缓存失效并重建。 |

订单、库存和路由可能位于不同分库。当前使用 Spring 事务，未配置跨库 XA。跨库部分提交或 Redis 数据丢失时，仍需根据订单、路由和流水核验异常记录。

![预扣确认、失败补偿与库存对账流程](images/architecture/reconciliation.svg)

### 4.4 让退回的库存按候补顺位重新分配

**开抢提醒**和**到券候补**是两种不同的业务。前者只发通知，后者允许系统代用户领券。

- **开抢前**：[提醒任务](cityhub-core-service/src/main/java/com/cityhub/reminder/ConsumerDelayedVoucherReminder.java)默认提前 120 秒触发，结合会员等级与店铺近 30 天活跃买家筛选接收人，同一用户、同一张券、同一场次去重。
- **售罄后**：[订阅脚本](cityhub-core-service/src/main/resources/lua/voucherSubscription.lua)维护候补顺序和订阅状态。重复订阅保留顺位，退出再加入排到队尾。加入候补不预留库存。
- **取消或补货后**：[分配任务](cityhub-core-service/src/main/java/com/cityhub/task/VoucherAllocationTask.java)按释放数量挑选符合条件的用户。扣减前再次校验排队顺位，防止退订后旧任务仍然发券。订单提交后才移出队列、写入站内通知并更新每日买家排行。

#### 4.4.1 候补自动发券实测

在本地隔离环境创建一张仅有 1 份库存的双人晚餐代金券。账号 A 抢到后，账号 B 加入候补。A 取消领取后，B 刷新券卡即可看到“已领取”，并收到[站内通知](images/screenshots/notice.png)。下图均为账号 B 的视角。

| ① 售罄，加入候补 | ② 已候补，可退出 | ③ 自动发券，已领取 |
| :---: | :---: | :---: |
| ![售罄后出现加入候补入口](images/screenshots/sold-out.png) | ![候补成功后可取消候补](images/screenshots/waitlist.png) | ![库存释放后自动领取成功](images/screenshots/issued.png) |

### 4.5 分库分表后的订单定位

[ShardingSphere 规则](cityhub-core-service/src/main/resources/shardingsphere.yaml)将 `ds_0`、`ds_1` 映射到 `cityhub_0`、`cityhub_1`，配置 8 张逻辑分片表和 7 张广播表。每张逻辑分片表在每个库内各有两张物理表。

| 数据 | 分片依据 | 典型操作 |
| --- | --- | --- |
| 用户、用户资料、手机号映射 | 用户 ID 或手机号 | 先按手机号找用户，再用用户 ID 读资料 |
| 优惠券、秒杀券 | 券 ID | 根据同一个券 ID 读取基础信息和活动规则 |
| 优惠券订单 | 用户 ID 分库、券 ID 分表 | 查询当前用户对某张券的有效订单 |
| 订单路由、对账流水 | 订单 ID | 由订单号反查订单位置、核对扣减和恢复记录 |

[雪花 ID 生成器](cityhub-id-generator-framework/src/main/java/com/cityhub/toolkit/SnowflakeIdGenerator.java)配合 Redis 分配和续租节点编号。前后端以字符串传递长整型 ID，避免 JavaScript 数值精度损失。

![双库分片、订单路由表与按订单号查单](images/architecture/sharding.svg)

## 5. 项目结构

后端以 [`com.cityhub:cityhub-life`](pom.xml) 为根项目，直接聚合 8 个模块，含嵌套模块共 20 个子模块。业务服务统一从 `cityhub-core-service` 启动。前端、初始化 SQL 和压测脚本独立于 Maven 构建。

| 目录 | 职责 |
| --- | --- |
| [cityhub-core-service](cityhub-core-service/) | Spring Boot 入口、Controller、业务服务、实体、Mapper、Kafka 收发、定时任务及 Lua 脚本 |
| [cityhub-common](cityhub-common/) | 公共常量、枚举、异常与工具类 |
| [cityhub-parameter](cityhub-parameter/) | 接口请求 DTO、响应 VO 等参数模型 |
| [cityhub-sharding](cityhub-sharding/) | ShardingSphere 依赖与兼容代码，分片规则由核心服务配置 |
| [cityhub-id-generator-framework](cityhub-id-generator-framework/) | 雪花 ID、Redis 节点编号分配、续租与回收 |
| [cityhub-redis-tool-framework](cityhub-redis-tool-framework/) | Redis 键管理、缓存读写、GEO、令牌桶、滑动窗口限流与违规统计 |
| [cityhub-redisson-framework](cityhub-redisson-framework/) | 布隆过滤器、分布式锁、防重复执行、支持认领与超时接管的延迟队列 |
| [cityhub-mq-framework](cityhub-mq-framework/) | 消息封装、Kafka 生产与消费模板、失败处理和手动确认 |
| [cityhub-vue3](cityhub-vue3/) | Vue 3 页面、公共组件、状态管理、路由与 API 封装 |
| [sql](sql/) | 建库脚本、两个分库的表结构与演示数据 |
| [performance-tests](performance-tests/) | 隔离环境启动、场景脚本、资源采样与跨库核对 |
| [images](images/) | README 使用的运行截图、架构示意图与压测图表 |

## 6. 本地启动

### 6.1 准备环境与数据库

准备 JDK 17、Maven、MySQL、Redis、Kafka、Node.js 和 pnpm。以下命令均从项目根目录开始执行。仅编译后端时，使用 `mvn -v` 确认 JDK 版本后执行 `mvn compile` 即可，无需启动中间件。

**只在新建或可覆盖的开发库中初始化。** 两份分库脚本包含 `DROP TABLE IF EXISTS`，重复导入会替换同名表及其数据。已有数据的环境请跳过此步。将 `YOUR_MYSQL_USER` 换成本地数据库用户名。

```sh
mysql -h 127.0.0.1 -P 3306 -u YOUR_MYSQL_USER -p < sql/1_create_database.sql
mysql -h 127.0.0.1 -P 3306 -u YOUR_MYSQL_USER -p < sql/cityhub_0.sql
mysql -h 127.0.0.1 -P 3306 -u YOUR_MYSQL_USER -p < sql/cityhub_1.sql
```

| 配置文件 | 启动前需要核对的内容 |
| --- | --- |
| [shardingsphere.yaml](cityhub-core-service/src/main/resources/shardingsphere.yaml) | 分别设置 `ds_0`、`ds_1` 的 JDBC 地址与本地账号，确认连接到 `cityhub_0`、`cityhub_1` |
| [application.yml](cityhub-core-service/src/main/resources/application.yml) | Redis 默认 `127.0.0.1:6379`、DB 0，Kafka 默认 `localhost:9092`；按本地环境调整地址和认证配置 |

若 Kafka 禁止自动创建主题，请先创建 `cityhub-seckill_voucher_topic`、`cityhub-seckill_voucher_cache_invalidation_topic` 和 `cityhub-seckill_voucher_cache_invalidation_topic.DLQ`。

### 6.2 启动后端和前端

#### 6.2.1 启动后端

以下两种方式任选一种。

##### 6.2.1.1 使用 IntelliJ IDEA 启动

在 IntelliJ IDEA 中导入根 `pom.xml`，选择 `cityhub-core-service` 模块，运行 [CityHubLifeApplication](cityhub-core-service/src/main/java/com/cityhub/CityHubLifeApplication.java)。

##### 6.2.1.2 使用命令行打包运行

```sh
mvn -DskipTests package
java -jar cityhub-core-service/target/cityhub-core-service-0.0.1-SNAPSHOT.jar
```

#### 6.2.2 启动前端

另开终端执行以下命令，访问 [CityHub-Life 首页](http://localhost:5173/index)。若端口被占用，以 Vite 输出的地址为准。

```sh
cd cityhub-vue3
pnpm install
pnpm dev
```

### 6.3 登录并体验业务

默认环境和 `local` 环境使用[本地模拟短信收件箱](cityhub-core-service/src/main/java/com/cityhub/service/impl/LocalLoginCodeSender.java)，不发送真实短信。进入登录页，输入演示手机号并点击获取验证码，在已连接到应用所用 Redis 的客户端中执行以下命令，将占位符替换为该手机号：

```redis
GET local:sms:inbox:<演示手机号>
```

将读到的验证码填回页面。验证码有效期 2 分钟，60 秒内不能重复发送，验证成功后失效。首次登录自动注册。密码登录、普通券线上领取等预留入口尚未开放。

体验候补时，可用两个账号打开同一家商铺，选择一张活动进行中、仅剩一份库存且双方均有资格的秒杀券。账号 A 领取成功后，账号 B 刷新并加入候补。A 取消领取后，B 可在站内通知和商铺券卡查看自动发券结果。若初始化活动已过期，先通过下方管理员接口创建新活动。

## 7. 开发者说明

### 7.1 接口约定与常用入口

下表使用后端原始路径。直接调试时，`POST /user/login` 的请求体包含 `phone` 和 `code`，将成功响应中的 `data` 放入后续请求的 `authorization` 请求头。抢购令牌 `accessToken` 只用于当前用户与当前券，不能替代登录会话。

| 操作 | 方法与路径 | 关键参数或返回值 |
| --- | --- | --- |
| 获取验证码 / 当前用户 | `POST /user/code?phone=手机号` · `GET /user/me` | 发码接口不返回验证码；当前用户信息包含用户 ID |
| 商铺券列表 | `GET /voucher/list/{shopId}` | 查询上架券与秒杀可售数量 |
| 申请令牌 | `GET /voucher-order/seckill/token/{id}` | `id` 为券 ID，读取响应 `data` |
| 提交抢购 | `POST /voucher-order/seckill/{id}` | 请求参数 `accessToken`，返回受理号 |
| 按受理号查单 | `POST /voucher-order/get/seckill/voucher/order-id` | `{"orderId":"订单号"}` |
| 按券查本人订单 | `POST /voucher-order/get/seckill/voucher/order-id/by/voucher-id` | `{"voucherId":"券ID"}` |
| 加入 / 退出候补 | `POST /voucher/subscribe` · `POST /voucher/unsubscribe` | `{"voucherId":"券ID"}`，退出候补不会取消已生成的订单 |
| 批量查询候补状态 | `POST /voucher/get/subscribe/status/batch` | `voucherIdList` 最多 100 项；`0` 未订阅、`1` 排队中、`2` 已领取 |
| 取消领取 | `POST /voucher-order/cancel` | `{"voucherId":"券ID"}`，取消本人的有效订单 |
| 站内通知 | `GET /voucher/subscribe/notifications` | 查询开抢提醒和自动发券结果 |

接口实现见 [Controller 目录](cityhub-core-service/src/main/java/com/cityhub/controller/)，前端调用与页面入口见 [API 封装](cityhub-vue3/src/api/) 和 [路由表](cityhub-vue3/src/router/index.js)。

### 7.2 管理操作与配置

默认没有管理员。先登录取得用户 ID，再为后端设置 `CITYHUB_ADMIN_USER_IDS` 并重启；多个 ID 用逗号分隔。管理请求支持 `Idempotency-Key`：重试同一次操作时复用该值，发起新操作时换新值。

- **创建活动**：`POST /voucher/seckill`，请求体见 [SeckillVoucherDto](cityhub-parameter/src/main/java/com/cityhub/dto/SeckillVoucherDto.java)。金额单位为分，时间格式为 `yyyy-MM-dd HH:mm:ss`，秒杀券类型为 `1`，上架状态为 `1`。
- **调整库存**：`POST /voucher/update/seckill/stock` 传入 `voucherId` 和 `initStock`。后者是调整后的初始总量，例如从 100 张补到 120 张应传 `120`。直接修改数据库会绕过缓存维护与候补分配。
- **触发对账**：`POST /voucher-order/reconciliation/task/all`。定时任务默认每轮结束后间隔 10 秒执行，核对到龄阈值默认 120 秒。

| 配置 | 用途与默认行为 |
| --- | --- |
| `CITYHUB_BLOG_DIR` | 笔记图片默认存入 `${user.home}/.cityhub-life/blogs`。单张最大 5 MB，每篇最多 9 张；多实例需能访问同一图片目录。 |
| `rate-limit.enable-sliding-window` | 默认 `false`，使用令牌桶；设为 `true` 使用滑动窗口。默认 IP 每 5 秒 3 次、用户每 60 秒 5 次。 |
| `rate-limit.issue`、`rate-limit.seckill` | 分别覆盖签发和下单配额。`rate-limit.enable-penalty` 可开启违规临时封禁。 |
| `seckill.message-delay-ms`、`seckill.pending-scan-ms` | 分别控制订单消息有效窗口与待确认巡检间隔，默认 `10000`、`30000` 毫秒。 |
| `CITYHUB_MANAGEMENT_PORT` | 管理端口默认仅监听 `127.0.0.1:9081`，提供 [健康检查](http://127.0.0.1:9081/actuator/health)、[Prometheus 指标](http://127.0.0.1:9081/actuator/prometheus) 和 `/actuator/info`。 |

排查抢购延迟时，先看 `cityhub-create_voucher_order` 消费组的积压量，再按券核对 Redis 待确认数量、有效订单和恢复流水。只看 HTTP 接口耗时，无法判断订单是否已经落库。

## 8. 压测说明

### 8.1 测试环境与口径

- **硬件与部署**：Apple M1 Pro，10 核、16 GB。压测客户端、中间件和两个 JDK 17 应用实例同机运行，每个实例最大堆 768 MiB。
- **中间件**：MySQL 9.6.0 单实例双逻辑库，关闭 binlog；Redis 8.8.0 关闭持久化；Kafka 3.9.1 KRaft 单节点，订单主题单分区。
- **容量测试**：仅在隔离环境调高 IP 和用户限流阈值，保留动态令牌签发与核销。订单消费窗口 10 秒，待确认巡检间隔缩短到 1.5 秒。默认限流策略另行验证。
- **统计口径**：一次抢购包括申请令牌和提交订单。接口耗时截至收到响应；落库耗时截至首次从 MySQL 查到已提交订单，包含轮询间隔。账号数、并发数、每秒提交次数分别统计。以下结果用于本地对照，不代表生产容量。

### 8.2 商铺详情热点查询

预热后对 `GET /shop/{id}` 进行五档阶梯压测，每档 60 秒。共完成 **6,805,261 次请求，失败 0 次**。

| 并发数 | 成功请求数 | QPS | P95（ms） | P99（ms） |
| ---: | ---: | ---: | ---: | ---: |
| 50 | 1,399,882 | 23,331 | 4.04 | 5.76 |
| 100 | 1,428,207 | 23,803 | 7.34 | 10.19 |
| 300 | 1,254,592 | 20,908 | 24.35 | 41.18 |
| 500 | 1,412,964 | 23,545 | 34.03 | 51.53 |
| 1,000 | 1,309,616 | 21,818 | 71.19 | 116.17 |

清除热点商铺缓存后，500 并发冷读只增加 **1 次 MySQL 主键行读取**；请求 500 个无效 ID，主键行读取增量为 **0**。

另做了一轮相同接口、不同缓存策略的对照，每组 50 并发，预热 8 秒、采样 30 秒。商铺详情从直查 MySQL 的 13,426 QPS 提升到 Redis 缓存的 24,013 QPS（+78.9%）；秒杀券详情从 Redis 单级缓存的 9,554 QPS 提升到 Caffeine + Redis 的 12,526 QPS（+31.1%）。

![商铺详情在五档并发下的成功请求数与 P95 响应时间](images/benchmarks/shop.png)

### 8.3 秒杀抢购与实际落库

下表中，限量场景只将成功预扣的请求计入受理量，售罄请求不计入补偿。定速场景备有足量库存，补偿表示库存已经恢复，用户未获得该张券。

| 场景 | 受理（笔） | 落库（笔） | 补偿（笔） | 接口 P95（ms） |
| --- | ---: | ---: | ---: | ---: |
| 1,000 人抢 100 张，100 并发 | 100 | 100 | 0 | 159 |
| 5,000 人抢 500 张，500 并发 | 500 | 500 | 0 | 556 |
| 10,000 人抢 1,000 张，1,000 并发 | 1,000 | 692 | 308 | 1,026 |
| 每秒提交 180 次 | 10,000 | 10,000 | 0 | 9 |
| 每秒提交 200 次 | 5,000 | 5,000 | 0 | 7 |
| 每秒提交 300 次 | 5,000 | 4,201 | 799 | 9 |
| 每秒提交 500 次 | 5,000 | 2,144 | 2,856 | 10 |
| 每秒提交 1,000 次 | 5,000 | 1,497 | 3,503 | 56 |

从首笔请求到最后一笔订单可见，每秒提交 200 次的 5,000 笔用时 25.77 秒，实际约 **194.02 单/秒**。每秒提交 180 次的万单复验用时 60.45 秒，实际约 **165.44 单/秒**，落库 P95 为 4.615 秒。订单主题只有一个分区，测试中观察到消费积压；锁等待、数据库写入和 Redis 交互各自占用的时间尚未单独测量。

![不同提交速率下的实际落库与超时补偿比例](images/benchmarks/orders.png)

### 8.4 故障验证与最终对账

| 验证场景 | 实测结果 |
| --- | --- |
| 重投 1,000 条已处理的订单消息 | 未重复扣减库存或生成重复有效订单 |
| 积压 10,000 条历史消息后终止当前消费者 | 另一实例约 9.21 秒后开始推进提交位点，约 12.25 秒后清空积压 |
| 临时拒绝 50 笔订单写入 | 50 笔均补偿；恢复数据库写入后，同一批账号重新抢购，50 笔全部落库 |
| 令牌桶、滑动窗口与一次性令牌 | 两种限流策略均验证通过，重放已核销令牌被拒绝 |

跨两个分库核对 31 张测试券：**58,692 张初始库存 = 42,738 笔有效订单 + 15,954 张剩余库存**。首次核对时有一张券缺少 Redis 库存键，查询券列表触发重建后，各券的 Redis 与 MySQL 余量一致。57,712 条对账流水均核对通过，最终超卖、重复有效订单、回滚失败、待确认预扣和 Kafka 积压均为 0。

### 8.5 如何复跑

在 macOS 或 Linux 上使用普通用户运行。准备 JDK 17 并设置 `JAVA_HOME`，安装 Maven、Python 3.10+、Node.js 22+、MySQL 8/9 的服务端与客户端、`redis-server` 和 `redis-cli`。脚本通过独立的 [Kafka 依赖配置](performance-tests/kafka-pom.xml)准备 Kafka，无需启动前端。

```sh
mvn -q -DskipTests package
python3 performance-tests/run.py smoke
```

`smoke` 会创建临时双库、Redis、Kafka 和两个应用实例，执行冷读、无效 ID、热点查询、20 人抢 10 张券与对账。正常结束时，末行 `verified` 应显示 10 笔有效订单、10 条路由、剩余库存 0。脚本结束后清理临时环境。

| 其他场景（每次运行一个） | 验证内容 |
| --- | --- |
| `python3 performance-tests/run.py steps` | 50～1,000 并发阶梯查询、冷读与无效 ID |
| `python3 performance-tests/run.py rate` | 每秒 2,000、5,000、10,000 次定速查询 |
| `python3 performance-tests/run.py soak` | 每秒 2,000 次，持续查询 10 分钟 |
| `python3 performance-tests/run.py limits` | 默认限流策略、滑动窗口和令牌重放 |
| `python3 performance-tests/run.py sale` | 万账号限量、足量、重复、多券及定速抢购，分批对账 |

故障注入、历史消息重放和临时缓存对照构建是单独执行的实验，默认脚本不会自动执行。隔离端口、离线模式、资源采样和结果字段见 [performance-tests 使用说明](performance-tests/使用说明.md)。
