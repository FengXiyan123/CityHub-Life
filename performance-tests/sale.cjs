/**
 * @program:CityHub-Life重构版
 * @description: 双实例隔离秒杀压测。只用模拟收件箱登录，会话仅在当前进程内复用。
 * @author:FengXiyan
 */
const http = require('node:http')
const assert = require('node:assert/strict')
const { randomUUID } = require('node:crypto')
const { setTimeout: sleep } = require('node:timers/promises')
const { createInterface } = require('node:readline')
const { checkLab, redis, sql, query, union, adminId } = require('./lab.cjs')
const agent = new http.Agent({ keepAlive: true, maxFreeSockets: 520 })
const sessions = []
let admin
const output = (obj) => console.log(JSON.stringify(obj))

function request(port, path, token, body) {
  const headers = {}
  if (token) headers.Authorization = token
  if (body) headers['Content-Type'] = 'application/json'
  if (path === '/voucher-order/reconciliation/task/all') headers['Idempotency-Key'] = randomUUID()
  return new Promise((resolve, reject) => {
    const r = http.request(
      {
        hostname: '127.0.0.1',
        port: 48101 + port,
        path,
        agent,
        headers,
        method: body === undefined ? 'GET' : 'POST'
      },
      (res) => {
        let raw = ''
        res.setEncoding('utf8')
        res.on('data', (chunk) => {
          raw += chunk
        })
        res.on('aborted', () => reject(Error('aborted')))
        res.on('end', () => {
          try {
            if (res.statusCode !== 200) throw Error('HTTP ' + res.statusCode)
            const data = JSON.parse(raw)
            if (!data.success) throw Error(data.errorMsg || 'business error')
            resolve(data.data)
          } catch (error) {
            reject(error)
          }
        })
      }
    )
    r.setTimeout(120000, () => r.destroy(Error('timeout')))
    r.on('error', reject)
    r.end(body ? JSON.stringify(body) : undefined)
  })
}
async function loginBatch(indices) {
  const phones = indices.map((i) =>
    i === 0
      ? sql(`select phone from cityhub_0.tb_user_phone_0 where user_id=${adminId}`)
      : `13913${String(i).padStart(6, '0')}`
  )
  await Promise.all(phones.map((p, i) => request(i % 2, `/user/code?phone=${p}`, null, null)))
  const codes = redis('MGET', ...phones.map((p) => 'local:sms:inbox:' + p))
    .replaceAll('"', '')
    .split('\n')
  assert(codes.length === phones.length && codes.every((c) => /^\d{6}$/.test(c)))
  await Promise.all(
    phones.map(async (phone, i) => {
      const t = await request(1 - (i % 2), '/user/login', null, { phone, code: codes[i] })
      if (indices[i] === 0) admin = t
      else sessions[indices[i] - 1] = t
    })
  )
}
async function setup(n) {
  assert(
    Number.isInteger(n) && n > 0 && n <= 10000 && n >= sessions.length,
    'setup 账号数范围：1–10000，不能缩减'
  )
  if (!admin) {
    await loginBatch([0])
    assert.equal(String((await request(0, '/user/me', admin)).id), adminId)
  }
  for (let i = sessions.length; i < n; i += 24) {
    await loginBatch(Array.from({ length: Math.min(n - i, 24) }, (_, k) => i + k + 1))
    if ((i + 24) % 1200 === 0) output({ registered: sessions.length })
  }
  const last = '13913' + String(n).padStart(6, '0')
  const users = sql(
    `select count(*),count(distinct id) from (${union('user', 'id', `phone between '13913000001' and '${last}'`)}) u`
  )
  assert.equal(users, `${n}\t${n}`)
  output({ registered: n, distinctDB: n })
}
async function create(stock) {
  assert(admin && Number.isInteger(stock) && stock > 0, '请先 setup，再指定正整数库存')
  const date = (s) =>
    new Date(Date.now() + (28800 + s) * 1000).toISOString().slice(0, 19).replace('T', ' ')
  const id = await request(0, '/voucher/seckill', admin, {
    type: 1,
    status: 1,
    shopId: 1,
    title: `压测${Date.now()}`,
    subTitle: '隔离',
    rules: '压测',
    payValue: 1290,
    actualValue: 4000,
    stock,
    beginTime: date(-200),
    endTime: date(7200)
  })
  assert(/^\d+$/.test(id))
  return id
}
const issue = (port, id, user) => request(port, `/voucher-order/seckill/token/${id}`, user)
const order = (port, id, user, ticket) =>
  request(port, `/voucher-order/seckill/${id}?accessToken=${encodeURIComponent(ticket)}`, user, null)
const percentile = (arr) => {
  arr.sort((a, b) => a - b)
  return [50, 95, 99].map((p) => arr[Math.ceil((arr.length * p) / 100) - 1] ?? null)
}
function totals(ids) {
  const where = `voucher_id in (${ids})`
  const orders = union('voucher_order', 'id,user_id,voucher_id', where + ' and status=1')
  const routes = union('voucher_order_router', 'order_id,user_id,voucher_id', where)
  const logs = union('voucher_reconcile_log', 'order_id,log_type,business_type', where)
  const stored = sql(`select id from (${orders}) o`).split('\n').filter(Boolean)
  const restored = sql(`select order_id from (${logs}) l where log_type=1`).split('\n').filter(Boolean)
  const [duplicates, missing, routeCount, deduct, timeouts, failures] = sql(`select
    (select count(*)-count(distinct user_id,voucher_id) from (${orders}) o),
    (select count(*) from (${orders}) o left join (${routes}) r on o.id=r.order_id and o.user_id=r.user_id and o.voucher_id=r.voucher_id where r.order_id is null),
    (select count(*) from (${routes}) r),
    (select count(*) from (${logs}) l where log_type=-1),
    (select count(*) from (${logs}) l where business_type=2),
    (select count(*) from (${logs}) l where business_type=3)`)
    .split('\t')
    .map(Number)
  return { stored, restored, duplicates, missing, routeCount, deduct, timeouts, failures }
}
async function sale(label, n, stock, c, rate = 0, vouchers = 1, copies = 1, port = -1) {
  assert(
    /^[\w-]+$/.test(label) &&
      [n, stock, c, vouchers, copies].every((v) => Number.isSafeInteger(v) && v > 0)
  )
  assert(c <= 1000 && vouchers <= 100 && copies <= 10 && Number.isSafeInteger(rate) && rate >= 0)
  assert([-1, 0, 1].includes(port), '仅支持两个隔离实例')
  assert(n <= sessions.length && n % vouchers === 0 && stock % vouchers === 0)
  const ids = []
  for (let i = 0; i < vouchers; i++) ids.push(await create(stock / vouchers))
  const pending = () =>
    ids.reduce((s, id) => s + Number(redis('ZCARD', `cityhub:seckill:pending:{${id}}`)), 0)
  const starts = new Map(),
    observed = new Map(),
    times = [],
    counts = {}
  const where = `voucher_id in (${ids}) and status=1`
  const pollSQL = union('voucher_order', 'id', where)
  output({ label, ids, n, stock, c, rate, vouchers, copies })
  let active = 0,
    peak = 0,
    next = 0,
    done = false,
    maxGap = 0,
    peakPending = 0,
    prev = Date.now()
  const start = Date.now()
  // 从隔离库轮询已提交的主键，记录首次观察时间。此延迟包含轮询误差。
  const poll = (async () => {
    while (!done) {
      const stdout = await query(pollSQL)
      const now = Date.now()
      maxGap = Math.max(maxGap, now - prev)
      prev = now
      for (const id of stdout.trim().split('\n')) if (id && !observed.has(id)) observed.set(id, now)
      peakPending = Math.max(peakPending, pending())
      await sleep(125)
    }
  })()
  async function one(i) {
    const k = Math.floor(i / copies),
      user = sessions[k],
      id = ids[k % vouchers],
      dest = port < 0 ? i % 2 : port
    const t = Date.now()
    peak = Math.max(peak, ++active)
    let state = 'accepted'
    try {
      const ticket = await issue(dest, id, user)
      const oid = await order(dest, id, user, ticket)
      starts.set(String(oid), t)
    } catch (e) {
      state =
        {
          秒杀优惠券库存不足: 'soldOut',
          秒杀优惠券已领取: 'duplicate',
          令牌校验失败或令牌已失效: 'badToken'
        }[e.message] || 'unexpected'
      if (state === 'unexpected' && !counts[state]) output({ problem: e.message.slice(0, 60) })
    }
    counts[state] = (counts[state] || 0) + 1
    times.push(Date.now() - t)
    active--
  }
  await Promise.all(
    Array.from({ length: c }, async () => {
      while (next < n * copies) {
        const i = next++
        if (rate) {
          const delay = start + (1000 * i) / rate - Date.now()
          if (delay > 0) await sleep(delay)
        }
        await one(i)
      }
    })
  )
  const end = Date.now(),
    ms = Math.max(1, end - start)
  output({
    label,
    at: end,
    ms,
    peak,
    counts,
    rps: Math.round((times.length * 1000) / ms),
    acceptedRate: +((starts.size * 1000) / ms).toFixed(2),
    api: percentile(times)
  })
  while (pending() && Date.now() - end < 180000) await sleep(250)
  await sleep(350)
  done = true
  await poll
  const { stored, restored, ...checks } = totals(ids)
  const final = new Set([...stored, ...restored])
  const match =
    final.size === starts.size &&
    [...starts.keys()].every((id) => final.has(id)) &&
    final.size === stored.length + restored.length
  const inventory = []
  for (const id of ids) {
    const db = Number(sql(union('seckill_voucher', 'stock', `voucher_id=${id}`)))
    const count = Number(
      sql(`select count(*) from (${union('voucher_order', 'id', `voucher_id=${id} and status=1`)}) a`)
    )
    let cached = redis('GET', `cityhub:seckill:stock:{${id}}`)
    if (!cached) {
      await request(0, '/voucher/list/1', sessions[0])
      cached = redis('GET', `cityhub:seckill:stock:{${id}}`)
    }
    inventory.push([count, db, cached])
  }
  const visible = stored.map((id) => observed.get(id)).filter(Boolean)
  const elapsed = visible.length ? Math.max(...visible) - start : 0
  const remaining = pending()
  output({
    label,
    at: Date.now(),
    stored: stored.length,
    restored: restored.length,
    ...checks,
    match,
    peakPending,
    pending: remaining,
    inventory,
    visible: visible.length,
    maxGap,
    elapsed,
    tps: elapsed ? +((visible.length * 1000) / elapsed).toFixed(2) : 0,
    e2e: percentile(
      stored
        .filter((id) => observed.has(id) && starts.has(id))
        .map((id) => observed.get(id) - starts.get(id))
    )
  })
  assert(!counts.unexpected && counts.accepted === starts.size && match, '受理请求与订单/补偿不匹配')
  if (label === 'smoke') {
    assert.equal(stored.length, Math.min(n, stock), '快速验证未完成预期落单')
    assert.equal(restored.length, 0, '快速验证发生了意外补偿')
  }
  assert(
    !remaining &&
      !checks.duplicates &&
      !checks.missing &&
      checks.routeCount === stored.length &&
      checks.deduct === stored.length &&
      visible.length === stored.length,
    '订单、路由、扣减或待处理状态异常'
  )
  assert(
    inventory.every(
      ([count, db, cached]) => db >= 0 && count + db === stock / vouchers && String(db) === cached
    ),
    '库存不一致'
  )
}
async function limits(p) {
  assert([0, 1].includes(p) && sessions.length >= 30, '限流测试需要至少 30 个账号和实例编号 0 或 1')
  const id = await create(5),
    results = {}
  for (const kind of ['ip', 'user']) {
    const vid = kind === 'ip' ? id : await create(5)
    const counts = {}
    for (let i = 0; i < (kind === 'ip' ? 30 : 7); i++) {
      try {
        await issue(p, vid, sessions[kind === 'ip' ? i : 0])
        counts.pass = (counts.pass || 0) + 1
      } catch (e) {
        counts[e.message] = (counts[e.message] || 0) + 1
      }
      if (kind === 'user') await sleep(1800)
    }
    results[kind] = counts
  }
  const vid = await create(1),
    u = sessions[1],
    t = await issue(p, vid, u)
  await order(p, vid, u, t)
  try {
    await order(p, vid, u, t)
    results.replay = 'accepted'
  } catch (e) {
    results.replay = e.message
  }
  output({ limits: p, results })
  assert.equal(results.ip.pass, 3)
  assert.equal(results.user.pass, 5)
  assert.equal(results.ip['请求过于频繁，请稍后再试'], 27)
  assert.equal(results.user['操作过于频繁，请稍后再试'], 2)
  assert.equal(results.replay, '令牌校验失败或令牌已失效')
}
async function audit() {
  const logs = union('voucher_reconcile_log', 'reconciliation_status')
  await sleep(1200)
  // 每轮最多处理 200 条恢复流水，按最坏情况下的总预扣数预留轮次。
  const maxRounds = Math.ceil(Number(sql(`SELECT COUNT(*) FROM (${logs}) l`)) / 200) + 40
  for (let i = 0; i <= maxRounds; i++) {
    const count = Number(sql(`SELECT COUNT(*) FROM (${logs}) l WHERE reconciliation_status=1`))
    output({ round: i, pending: count, at: Date.now() })
    if (!count) {
      assert.equal(
        sql(`SELECT COUNT(*) FROM (${logs}) l WHERE reconciliation_status<>4`),
        '0',
        '存在对账异常'
      )
      return
    }
    if (i === maxRounds) throw Error('对账超过轮次上限，检查是否仍有未到龄的流水')
    await request(0, '/voucher-order/reconciliation/task/all', admin, null)
    await sleep(300)
  }
}
async function main() {
  checkLab()
  const input = createInterface({ input: process.stdin })
  for await (const line of input) {
    if (!line.trim() || line.trimStart().startsWith('#')) continue
    const [mode, label, ...nums] = line.trim().split(/\s+/)
    try {
      if (mode === 'quit') break
      if (mode === 'setup') await setup(+label)
      else if (mode === 'create') output({ id: await create(+label) })
      else if (mode === 'sale') await sale(label, ...nums.map(Number))
      else if (mode === 'limits') await limits(+label)
      else if (mode === 'audit' && admin) await audit()
      else throw Error('支持 setup、create、sale、limits、audit、quit，请先 setup')
      output({ done: mode })
    } catch (e) {
      output({ error: e.message.slice(0, 100) })
      if (!process.stdin.isTTY) throw e
    }
  }
}
main()
  .catch((e) => {
    console.error(e.message)
    process.exitCode = 1
  })
  .finally(() => {
    agent.destroy()
    process.stdin.pause()
  })
