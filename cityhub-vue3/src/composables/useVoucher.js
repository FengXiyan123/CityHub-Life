import { onBeforeUnmount, ref } from 'vue'
import { ElMessageBox } from 'element-plus'
import {
  issueSeckillAccessToken,
  seckillVoucher,
  getSeckillOrderId,
  getVoucherOrderIdByVoucherId,
  cancelVoucherOrder,
  subscribeVoucher,
  unsubscribeVoucher
} from '@/api/voucher'
import { useUserStore } from '@/stores'
import router, { loginTarget } from '@/router'

// 每张券独立认领自己的受理号。查询超时或请求结果不明确时，只查订单，不重发下单。
export const useVoucher = (id, refresh) => {
  const store = useUserStore()
  const busy = ref(''),
    error = ref(''),
    pending = ref(false),
    confirmed = ref(false)
  let orderId,
    stopped = false,
    timer,
    resume
  onBeforeUnmount(() => {
    stopped = true
    clearTimeout(timer)
    resume?.()
  })
  const confirmOrder = async () => {
    busy.value = '正在确认订单'
    const until = Date.now() + 11000
    do {
      const order = orderId
        ? await getSeckillOrderId(orderId)
        : await getVoucherOrderIdByVoucherId(id)
      if (stopped) return
      if (order) {
        confirmed.value = true
        pending.value = false
        ElMessage.success('领取成功')
        refresh()
        return
      }
      await new Promise((resolve) => {
        resume = resolve
        timer = setTimeout(resolve, 800)
      })
    } while (!stopped && Date.now() < until)
    error.value = '暂未查到订单，请稍后重新查询'
  }
  const buy = async () => {
    const token = await issueSeckillAccessToken(id)
    if (stopped) return
    if (!token) throw new Error('抢购凭证获取失败，请重试')
    try {
      orderId = await seckillVoucher(id, token)
    } catch (e) {
      // 无响应时服务端可能已经受理，业务明确拒绝时则允许重试。
      pending.value =
        !!e.cause && (!e.cause.response || e.cause.response.status >= 500)
      throw e
    }
    pending.value = true
    if (!stopped) await confirmOrder()
  }
  const cancel = async () => {
    const ok = await ElMessageBox.confirm(
      '取消后优惠券将退回库存，确定继续吗？',
      '取消领取',
      {
        confirmButtonText: '确认取消',
        cancelButtonText: '保留优惠券',
        type: 'warning'
      }
    ).then(
      () => true,
      () => false
    )
    if (!ok || stopped) return
    if (String(await cancelVoucherOrder(id)) !== 'true')
      throw new Error('取消失败，请刷新后重试')
    confirmed.value = false
    ElMessage.success('已取消领取')
    refresh()
  }
  const subscribe = async (join) => {
    await (join ? subscribeVoucher(id) : unsubscribeVoucher(id))
    ElMessage.success(join ? '已申请候补' : '已取消候补')
    refresh()
  }
  const run = async (action) => {
    if (!store.token) return router.push(loginTarget())
    if (busy.value) return
    busy.value = '处理中…'
    error.value = ''
    try {
      await action()
    } catch (e) {
      error.value = e.message
    } finally {
      busy.value = ''
    }
  }
  return {
    busy,
    error,
    pending,
    confirmed,
    buy,
    cancel,
    confirmOrder,
    subscribe,
    run
  }
}
