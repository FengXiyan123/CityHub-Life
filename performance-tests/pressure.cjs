/**
 * @program:CityHub-Life重构版
 * @description: 第 12 步双实例验收基线，沿用旧端口，登录态只保存在内存中。
 * @author:FengXiyan
 */
const assert = require('node:assert/strict')
const { execFileSync } = require('node:child_process')
const { setTimeout: wait } = require('node:timers/promises')

const targets = ['http://127.0.0.1:38081', 'http://127.0.0.1:38082']
const redis = (...args) =>
  execFileSync('redis-cli', ['-p', '36380', '--raw', ...args], {
    encoding: 'utf8'
  }).trim()

async function request(index, path, token, body) {
  const response = await fetch(targets[index % 2] + path, {
    method: body === undefined ? 'GET' : 'POST',
    headers: {
      ...(token ? { Authorization: token } : {}),
      ...(body ? { 'Content-Type': 'application/json' } : {})
    },
    body: body ? JSON.stringify(body) : undefined,
    redirect: 'error',
    signal: AbortSignal.timeout(6000)
  })
  if (!response.ok) throw new Error(`HTTP ${response.status}`)
  const result = await response.json()
  if (!result.success) throw new Error(result.errorMsg || '业务调用失败')
  return result.data
}

async function login(number) {
  const phone = '13912' + String(number).padStart(6, '0')
  await request(number, `/user/code?phone=${phone}`, null, null)
  const code = redis('GET', `local:sms:inbox:${phone}`).replaceAll('"', '')
  if (!/^\d{6}$/.test(code)) throw new Error('请核对隔离收件箱和服务端口')
  return request(number + 1, '/user/login', null, { phone, code })
}

async function measure(label, concurrency, duration, action) {
  const durations = []
  const counts = {}
  const start = performance.now()
  await Promise.all(
    Array.from({ length: concurrency }, async (_, lane) => {
      for (let i = 0; !i || performance.now() - start < duration; i++) {
        const t = performance.now()
        let result
        try {
          result = await action(lane, i)
        } catch {
          result = 'unexpected'
        }
        durations.push(performance.now() - t)
        counts[result] = (counts[result] || 0) + 1
      }
    })
  )
  const seconds = (performance.now() - start) / 1000
  durations.sort((a, b) => a - b)
  const n = durations.length
  const p = (q) => +durations[Math.ceil(n * q) - 1].toFixed(2)
  const summary = {
    label,
    concurrency,
    seconds: +seconds.toFixed(3),
    n,
    perSecond: +(n / seconds).toFixed(2),
    p50: p(0.5),
    p95: p(0.95),
    p99: p(0.99),
    counts
  }
  console.log(JSON.stringify(summary))
  assert((counts.unexpected || 0) / n < 0.01, '非预期错误率超标')
  return summary
}

async function hot() {
  const query = async (lane, i) => {
    const shop = await request(lane + i, '/shop/1')
    return String(shop.id) === '1' ? 'ok' : 'unexpected'
  }
  await query(0, 0)
  assert.equal(redis('EXISTS', 'cityhub:cache:shop:1'), '1')
  redis('DEL', 'cityhub:cache:shop:1')
  await measure('cold', 32, 0, query)
  await measure('invalid', 16, 0, async (lane) => {
    try {
      await request(lane, `/shop/${880000 + lane}`)
    } catch (e) {
      if (e.message === '商铺不存在') return 'rejected'
    }
    return 'unexpected'
  })
  const stats = await measure('hot', 32, 30000, query)
  assert(stats.p95 <= 200 && stats.p99 <= 500, '热读延迟超标')
}

// 一轮包含单次令牌签发和抢购，计时不含 Kafka 落单；结束后按订单号验证。
async function sale(admin) {
  const users = []
  for (let i = 1; i <= 40; i += 4) {
    users.push(...(await Promise.all([i, i + 1, i + 2, i + 3].map(login))))
  }
  const date = (seconds) =>
    new Date(Date.now() + (seconds + 28800) * 1000).toISOString().slice(0, 19).replace('T', ' ')
  const voucherId = await request(0, '/voucher/seckill', admin, {
    type: 1,
    status: 1,
    shopId: 1,
    title: `验收券${Date.now()}`,
    subTitle: '双实例',
    rules: '仅供测试',
    payValue: 1290,
    actualValue: 4000,
    stock: 10,
    beginTime: date(-180),
    endTime: date(7200)
  })
  const accepted = []
  const stats = await measure('sale', 40, 15000, async (lane, i) => {
    const token = users[lane]
    const ticket = await request(lane + i, `/voucher-order/seckill/token/${voucherId}`, token)
    try {
      const url = `/voucher-order/seckill/${voucherId}?accessToken=${encodeURIComponent(ticket)}`
      const id = await request(lane + i, url, token, null)
      accepted.push({ lane, id })
      return 'accepted'
    } catch (e) {
      if (e.message === '秒杀优惠券库存不足') return 'soldOut'
      if (e.message === '秒杀优惠券已领取') return 'duplicate'
      throw e
    }
  })
  assert.equal(accepted.length, 10)
  assert.equal(new Set(accepted.map((x) => x.lane)).size, 10)
  assert.equal(new Set(accepted.map((x) => x.id)).size, 10)
  const pending = `cityhub:seckill:pending:{${voucherId}}`
  for (let i = 0; i < 75 && redis('ZCARD', pending) !== '0'; i++) await wait(200)
  assert.equal(redis('ZCARD', pending), '0')
  for (const { lane, id } of accepted) {
    for (const index of [0, 1]) {
      const stored = await request(index, '/voucher-order/get/seckill/voucher/order-id', users[lane], {
        orderId: id
      })
      assert.equal(stored, id)
    }
  }
  assert.equal(redis('GET', `cityhub:seckill:stock:{${voucherId}}`), '0')
  console.log('已核实双实例订单查询与缓存库存，待核对数据库的券号：', voucherId)
  assert(stats.p95 <= 500 && stats.p99 <= 1000, '抢购延迟超标')
}

async function main() {
  const mode = process.argv[2]
  if (process.env.CITYHUB_QA !== 'isolated' || !['admin', 'hot', 'sale'].includes(mode)) {
    throw new Error('请先按 performance-tests/使用说明.md 配置第 12 步隔离环境，选择 admin、hot 或 sale')
  }
  if (mode === 'hot') return hot()
  const admin = await login(0)
  if (mode === 'admin') {
    const me = await request(0, '/user/me', admin)
    console.log('临时管理员 ID：', me.id)
    return request(1, '/user/logout', admin, null)
  }
  await sale(admin)
}
main().catch((error) => {
  console.error(error.message)
  process.exitCode = 1
})
