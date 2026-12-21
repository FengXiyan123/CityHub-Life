/**
 * @program:CityHub-Life重构版
 * @description: 隔离双实例热点查询，按并发槽连续发出请求，记录实际峰值与分位数
 * @author:FengXiyan
 */
const http = require('node:http')
const assert = require('node:assert/strict')
const { performance } = require('node:perf_hooks')
const { setTimeout: sleep } = require('node:timers/promises')
const { checkLab, redis, sql } = require('./lab.cjs')
const ports = [48101, 48102]
const agent = new http.Agent({ keepAlive: true, maxFreeSockets: 550 })
const read = (path, i) =>
  new Promise((resolve) => {
    const req = http.get({ hostname: '127.0.0.1', port: ports[i % 2], path, agent }, (r) => {
      let text = ''
      r.setEncoding('utf8')
      r.on('data', (x) => {
        text += x
      })
      r.on('aborted', () => resolve(false))
      r.on('end', () => {
        try {
          const result = JSON.parse(text)
          const id = String(result.data?.id ?? '')
          const ok = path.startsWith('/voucher/')
            ? result.success && String(result.data?.voucherId) === path.split('/').pop()
            : path === '/shop/1'
              ? result.success && id === '1'
              : !result.success && result.errorMsg === '商铺不存在'
          resolve(r.statusCode === 200 && ok)
        } catch {
          resolve(false)
        }
      })
    })
    req.setTimeout(6000, () => req.destroy())
    req.on('error', () => resolve(false))
  })
async function run(label, path, c, seconds, rate = 0) {
  const times = []
  let fail = 0,
    active = 0,
    peak = 0,
    skips = 0,
    sent = 0
  const start = performance.now()
  const until = start + seconds * 1000
  async function one(i) {
    const then = performance.now()
    peak = Math.max(peak, ++active)
    if (!(await read(path || `/shop/${880000 + i}`, i))) fail++
    times.push(performance.now() - then)
    active--
  }
  if (!rate) {
    await Promise.all(
      Array.from({ length: c }, async (_, i) => {
        do {
          await one(i++)
        } while (performance.now() < until)
      })
    )
  } else {
    while (sent < seconds * rate) {
      const want = Math.min(seconds * rate, Math.floor(((performance.now() - start) * rate) / 1000))
      while (sent < want) {
        if (active < c) one(sent)
        else skips++
        sent++
      }
      if (sent < seconds * rate) await sleep(1)
    }
    while (active) await sleep(1)
  }
  const ms = Math.max(1, Math.round(performance.now() - start))
  const at = Date.now()
  times.sort((a, b) => a - b)
  const n = times.length
  const pct = (p) => +times[Math.ceil((n * p) / 100) - 1].toFixed(2)
  console.log(
    JSON.stringify({
      label,
      at,
      c,
      ms,
      n,
      fail,
      peak,
      skips,
      rate,
      qps: Math.round(((n - fail) * 1000) / ms),
      p50: pct(50),
      p95: pct(95),
      p99: pct(99)
    })
  )
  assert(fail < n * 0.05, '错误过多，停止加压')
}
function fetches() {
  const count =
    sql(`SELECT SUM(count_fetch) FROM performance_schema.table_io_waits_summary_by_index_usage
    WHERE object_schema IN ('cityhub_0','cityhub_1') AND object_name='tb_shop' AND index_name='PRIMARY'`)
  assert(/^\d+$/.test(count), '需要启用 MySQL performance_schema 主键读取计数')
  return Number(count)
}
async function main() {
  checkLab()
  const [mode, id] = process.argv.slice(2)
  const shop = '/shop/1'
  assert((await read(shop, 0)) && (await read(shop, 1)))
  if (mode === 'steps' || mode === 'smoke') {
    const smoke = mode === 'smoke'
    await run('warm', shop, 32, smoke ? 1 : 8)
    assert.equal(redis('DEL', 'cityhub:cache:shop:1'), '1')
    const before = fetches()
    await run('cold', shop, smoke ? 10 : 500, 0)
    const mid = fetches()
    await run('invalid', null, smoke ? 10 : 500, 0)
    console.log(JSON.stringify({ coldFetch: mid - before, invalidFetch: fetches() - mid }))
    if (smoke) return run('shop', shop, 20, 2, 100)
    for (const c of [50, 100, 300, 500, 1000]) await run('shop', shop, c, 60)
  } else if (mode === 'soak') {
    for (let i = 0; i < 10; i++) await run('soak', shop, 300, 60, 2000)
  } else if (mode === 'compare') {
    assert(/^\d+$/.test(id))
    const path = `/voucher/seckill/${id}`
    assert(await read(path, 1))
    for (const [key, target] of [
      ['shop', shop],
      ['voucher', path]
    ]) {
      await run('warm-' + key, target, 50, 8)
      await run(key, target, 50, 30)
    }
  } else if (mode === 'voucher') {
    assert(/^\d+$/.test(id))
    const path = `/voucher/seckill/${id}`
    assert(await read(path, 1))
    await run('voucher', path, 50, 60)
  } else if (mode === 'rate') {
    for (const r of [2000, 5000, 10000]) await run('rate', shop, 500, 20, r)
  } else throw Error('smoke | steps | rate | soak | compare ID | voucher ID')
}
main()
  .catch((error) => {
    console.error(error.message)
    process.exitCode = 1
  })
  .finally(() => agent.destroy())
