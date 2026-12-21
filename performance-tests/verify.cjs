/**
 * @program:CityHub-Life重构版
 * @description: 汇总本次新建的测试券，逐券核对两库四表的有效订单、库存、路由和流水
 * @author:FengXiyan
 */
const assert = require('node:assert/strict')
const { checkLab, redis, sql, union } = require('./lab.cjs')

async function verify() {
  checkLab()
  // 限定压测脚本创建的券，排除两个初始化库内自带的历史数据。
  const ids = sql(union('voucher', 'id', "title LIKE '压测%' AND sub_title='隔离'")).split('\n')
  assert(
    ids.every((id) => /^\d+$/.test(id)),
    '未找到隔离测试券'
  )
  const where = `voucher_id IN (${ids.join(',')})`
  const sales = union('seckill_voucher', 'voucher_id,init_stock,stock', where)
  const orders = union('voucher_order', 'id,user_id,voucher_id', `${where} AND status=1`)
  const routes = union('voucher_order_router', 'order_id,user_id,voucher_id', where)
  const logs = union('voucher_reconcile_log', 'order_id,log_type,reconciliation_status', where)
  const rows = sql(`SELECT s.voucher_id,s.init_stock,s.stock,COUNT(o.id),COUNT(DISTINCT o.user_id)
    FROM (${sales}) s LEFT JOIN (${orders}) o ON s.voucher_id=o.voucher_id
    GROUP BY s.voucher_id,s.init_stock,s.stock`).split('\n')
  assert.equal(rows.length, ids.length)
  const result = { vouchers: rows.length, initial: 0, orders: 0, remaining: 0, rebuilt: 0 }
  for (const row of rows) {
    const [id, initial, stock, count, unique] = row.split('\t')
    assert.equal(count, unique, `券 ${id} 重复下单`)
    assert(+stock >= 0 && +stock + +count === +initial, `券 ${id} 数据库库存不符`)
    assert.equal(redis('ZCARD', `cityhub:seckill:pending:{${id}}`), '0', `券 ${id} 预扣未清空`)
    const key = `cityhub:seckill:stock:{${id}}`
    if (redis('GET', key) === '') {
      const response = await fetch('http://127.0.0.1:48101/voucher/list/1', {
        signal: AbortSignal.timeout(10000)
      })
      assert((await response.json()).success, '券列表读取失败')
      result.rebuilt++
    }
    assert.equal(redis('GET', key), stock, `券 ${id} 缓存库存不符`)
    result.initial += Number(initial)
    result.orders += Number(count)
    result.remaining += Number(stock)
  }
  const missing = sql(`SELECT COUNT(*) FROM (${orders}) o LEFT JOIN (${routes}) r
    ON o.id=r.order_id AND o.user_id=r.user_id AND o.voucher_id=r.voucher_id WHERE r.order_id IS NULL`)
  assert.equal(missing, '0', '订单路由缺失或指向错误')
  result.routes = Number(sql(`SELECT COUNT(*) FROM (${routes}) r`))
  assert.equal(result.routes, result.orders, '路由数与有效订单数不符')
  result.traces = Number(sql(`SELECT COUNT(*) FROM (${logs}) l`))
  assert.equal(
    sql(`SELECT COUNT(*) FROM (${logs}) l WHERE reconciliation_status<>4`),
    '0',
    '流水未全部对账通过'
  )
  assert.equal(
    sql(`SELECT COUNT(*) FROM (${logs}) l JOIN (${orders}) o ON l.order_id=o.id WHERE l.log_type=1`),
    '0',
    '已补偿的原订单仍有效'
  )
  console.log(JSON.stringify({ verified: result }))
}
verify().catch((error) => {
  console.error(error.message)
  process.exitCode = 1
})
