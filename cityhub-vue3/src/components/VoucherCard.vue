<script setup>
import { computed, watch } from 'vue'
import { useVoucher } from '@/composables/useVoucher'
import { money } from '@/utils/format'
import { useUserStore } from '@/stores'
const props = defineProps({
  voucher: { type: Object, required: true },
  now: Number,
  locked: Boolean
})
const emit = defineEmits(['refresh'])
const store = useUserStore()
const {
  busy,
  error,
  pending,
  confirmed,
  buy,
  cancel,
  confirmOrder,
  subscribe,
  run
} = useVoucher(props.voucher.id, () => emit('refresh'))
const dateText = (time) => time?.replace('T', ' ').slice(0, 16)
const timestamp = (time) => {
  if (!time) return NaN
  const iso = time.replace(' ', 'T')
  return Date.parse(/Z$|[+-]\d\d:\d\d$/.test(iso) ? iso : iso + '+08:00')
}
const v = computed(() => props.voucher)
const purchased = computed(
  () => confirmed.value || v.value.bought || v.value.subscription === 2
)
watch(v, (next) => {
  if (next.stateError) return
  // 手动刷新或其他终端取消后，以本次服务端查询结果为准。
  confirmed.value = false
  if (next.bought || next.subscription === 2) {
    pending.value = false
    error.value = ''
  }
})
const started = computed(() => timestamp(v.value.beginTime) <= props.now)
const ended = computed(() => timestamp(v.value.endTime) <= props.now)
const discount = computed(() =>
  v.value.actualValue > 0 && +v.value.payValue < +v.value.actualValue
    ? Number(((10 * v.value.payValue) / v.value.actualValue).toFixed(1))
    : null
)
</script>
<template>
  <article>
    <h3>{{ v.title }}</h3>
    <p v-if="v.subTitle" class="muted">{{ v.subTitle }}</p>
    <div class="price row">
      <strong>¥{{ money(v.payValue) }}</strong>
      <span>抵 ¥{{ money(v.actualValue) }}</span>
      <span v-if="discount">{{ discount }} 折</span>
    </div>
    <details v-if="v.rules">
      <summary>使用规则</summary>
      {{ v.rules }}
    </details>
    <template v-if="Number(v.type) === 1">
      <p class="muted" v-if="v.beginTime && v.endTime">
        {{ dateText(v.beginTime) }} 至 {{ dateText(v.endTime) }}
      </p>
      <div class="between action">
        <span v-if="busy" role="status">{{ busy }}</span>
        <button
          v-else-if="v.stateError"
          class="link"
          :disabled="locked"
          @click="emit('refresh')"
        >
          状态查询失败，点击重试
        </button>
        <button class="btn soft" v-else-if="pending" @click="run(confirmOrder)">
          重新查询
        </button>
        <template v-else-if="purchased">
          <b>{{ v.subscription === 2 ? '已领取' : '已购' }}</b>
          <button
            v-if="!ended"
            class="link"
            :disabled="locked"
            @click="run(cancel)"
          >
            取消领取
          </button>
        </template>
        <span v-else-if="ended">已结束</span>
        <template v-else-if="v.subscription === 1">
          <b>已候补</b
          ><button
            class="link"
            :disabled="locked"
            @click="run(() => subscribe(false))"
          >
            取消候补
          </button>
        </template>
        <span v-else-if="!v.beginTime || !v.endTime || v.stock == null"
          >活动信息待更新</span
        >
        <span v-else-if="!started && v.stock > 0">尚未开抢</span>
        <template v-else-if="v.stock > 0">
          <span>剩余 {{ v.stock }} 张</span>
          <button class="btn" :disabled="locked" @click="run(buy)">
            {{ store.token ? '立即抢购' : '登录抢购' }}
          </button>
        </template>
        <template v-else>
          <span>已售罄</span>
          <button
            class="btn soft"
            :disabled="locked"
            @click="run(() => subscribe(true))"
          >
            加入候补
          </button>
        </template>
      </div>
      <p
        class="muted"
        v-if="
          !purchased &&
          !ended &&
          (v.subscription === 1 || Number(v.stock) === 0)
        "
      >
        加入候补后，有库存时可能自动发券，可在消息中查看通知。
      </p>
      <p class="danger" role="alert" v-if="error">{{ error }}</p>
    </template>
    <div v-else class="between">
      <small>普通券暂未开放线上领取</small>
      <button class="btn" disabled>抢购</button>
    </div>
  </article>
</template>
<style scoped>
article {
  display: grid;
  gap: 8px;
  padding: 18px 0;
  border-top: 1px dashed #bfceca;
}
.price {
  background: var(--ch-deal-soft);
  color: var(--ch-deal);
  border-radius: 10px;
  padding: 8px 12px;
  gap: 12px;
  flex-wrap: wrap;
  font-size: 14px;
}
strong {
  font-size: 23px;
}
.action {
  font-size: 14px;
  color: var(--ch-primary);
  min-height: 44px;
}
summary {
  cursor: pointer;
  line-height: 44px;
}
details {
  white-space: pre-line;
  font-size: 14px;
  color: var(--ch-muted);
}
</style>
