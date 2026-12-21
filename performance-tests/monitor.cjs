/**
 * @program:CityHub-Life重构版
 * @description: 每两秒采集两实例 JVM、连接池、Redis 和 MySQL 指标，输出 JSON Lines
 * @author:FengXiyan
 */
const { setTimeout: sleep } = require('node:timers/promises')
const { checkLab, redis, sql } = require('./lab.cjs')

async function instance(port) {
  const res = await fetch(`http://127.0.0.1:${port}/actuator/prometheus`, {
    signal: AbortSignal.timeout(3000)
  })
  if (!res.ok) throw Error(`管理端口 ${port} 返回 ${res.status}`)
  const lines = (await res.text()).split('\n')
  function sum(name, label = '') {
    const values = lines
      .filter(
        (line) => (line.startsWith(`${name}{`) || line.startsWith(`${name} `)) && line.includes(label)
      )
      .map((line) => Number(line.trim().split(/\s+/).at(-1)))
      .filter(Number.isFinite)
    return values.length ? values.reduce((a, b) => a + b, 0) : null
  }
  return {
    cpu: sum('process_cpu_usage'),
    heapBytes: sum('jvm_memory_used_bytes', 'area="heap"'),
    gcCount: sum('jvm_gc_pause_seconds_count'),
    gcSeconds: sum('jvm_gc_pause_seconds_sum'),
    connections: sum('hikaricp_connections_active'),
    consumerLagMax: sum('kafka_consumer_fetch_manager_records_lag_max', 'create_voucher_order')
  }
}

async function main() {
  checkLab()
  while (true) {
    const at = Date.now()
    const apps = await Promise.allSettled([instance(48201), instance(48202)])
    const info = redis('INFO')
      .split(/\r?\n/)
      .filter((line) => /^(used_memory|instantaneous_ops_per_sec|blocked_clients):/.test(line))
    const rows = sql(`SHOW GLOBAL STATUS WHERE Variable_name IN
      ('Com_commit','Threads_running','Slow_queries','Innodb_row_lock_waits','Innodb_rows_inserted')`)
    const counters = (pairs) => Object.fromEntries(pairs.map(([k, v]) => [k, Number(v)]))
    console.log(
      JSON.stringify({
        at,
        apps: apps.map((r) => (r.status === 'fulfilled' ? r.value : { unavailable: true })),
        redis: counters(info.map((line) => line.split(':'))),
        mysql: counters(rows.split('\n').map((line) => line.split('\t')))
      })
    )
    await sleep(Math.max(0, 2000 - (Date.now() - at)))
  }
}
main().catch((error) => {
  console.error(error.message)
  process.exitCode = 1
})
