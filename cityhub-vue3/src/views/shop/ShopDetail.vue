<script setup>
import { ref, onBeforeUnmount } from 'vue'
import { useRoute } from 'vue-router'
import {
  Location,
  Clock,
  StarFilled,
  Trophy,
  ArrowRight,
  Phone
} from '@element-plus/icons-vue'
import { useUserStore } from '@/stores'
import { useResource } from '@/composables/useList'
import { getShopById } from '@/api/shop'
import {
  getVoucherList,
  getVoucherOrderIdByVoucherId,
  getSubscribeStatusBatch
} from '@/api/voucher'
import { scoreText } from '@/utils/format'
import PageTitle from '@/components/PageTitle.vue'
import PhotoGallery from '@/components/PhotoGallery.vue'
import ListState from '@/components/ListState.vue'
import VoucherCard from '@/components/VoucherCard.vue'
import ReviewPreview from '@/components/ReviewPreview.vue'
import ShareButton from '@/components/ShareButton.vue'
import MapPreview from '@/components/MapPreview.vue'

const route = useRoute()
const id = route.params.id || route.query.id
const store = useUserStore()
const now = ref(Date.now())
const showMap = ref(false)
const showRanking = ref(false)
const showDetails = ref(false)
const timer = setInterval(() => (now.value = Date.now()), 1000)
onBeforeUnmount(() => clearInterval(timer))
const {
  data: shop,
  loading,
  error,
  load
} = useResource(async () => {
  if (!id) throw new Error('请选择商铺')
  return getShopById(id)
})
const queryVouchers = async () => {
  if (!id) return []
  const list = (await getVoucherList(id)) || []
  if (!store.token) return list
  const sales = list.filter((v) => Number(v.type) === 1)
  // 批量订阅状态接口最多接收 100 个 ID，已购状态只对秒杀券查询。
  for (let i = 0; i < sales.length; i += 100) {
    const group = sales.slice(i, i + 100)
    let states
    try {
      states = await getSubscribeStatusBatch(group.map((v) => v.id))
    } catch {
      group.forEach((v) => (v.stateError = true))
      continue
    }
    const byId = new Map(
      states.map((s) => [String(s.voucherId), Number(s.subscribeStatus)])
    )
    await Promise.all(
      group.map(async (v) => {
        v.subscription = byId.get(String(v.id))
        try {
          v.bought = !!(await getVoucherOrderIdByVoucherId(v.id))
        } catch {
          // 单券状态未知时只冻结这张券，保留其他券的操作。
          v.stateError = true
        }
      })
    )
  }
  return list
}
const {
  data: vouchers,
  error: voucherError,
  loading: refreshing,
  load: reload
} = useResource(queryVouchers)
// 不同券并行操作成功时，最后一次刷新必须覆盖所有变更。
let again = false
const refresh = async () => {
  if (refreshing.value) {
    again = true
    return
  }
  do {
    again = false
    await reload()
  } while (again)
}
</script>
<template>
  <section>
    <PageTitle
      ><template #action><ShareButton v-if="shop" /></template
    ></PageTitle>
    <ListState
      v-if="!shop"
      v-bind="{ error, loading }"
      empty
      finished
      hint="商铺不存在"
      @more="load"
    />
    <div class="split" v-else>
      <div class="stack">
        <PhotoGallery :images="shop.images" :title="shop.name" kind="shop" />
        <div class="panel stack">
          <h1>{{ shop.name }}</h1>
          <div class="row muted stats">
            <b><StarFilled />{{ scoreText(shop.score) }}</b>
            <span v-if="shop.comments != null">{{ shop.comments }} 条评价</span>
            <span v-if="shop.avgPrice != null">人均 ¥{{ shop.avgPrice }}</span>
          </div>
          <div class="ranking">
            <button class="between" @click="showRanking = true">
              <span class="row"><Trophy />拱墅区好评榜第 3 名</span>
              <span class="row"
                ><span class="sample-tag">示例</span><ArrowRight
              /></span>
            </button>
            <div class="row muted stats">
              <span>口味 4.9</span><span>环境 4.8</span><span>服务 4.7</span>
            </div>
          </div>
          <div class="between">
            <button class="row address" @click="showMap = true">
              <Location />{{ shop.address || shop.area || '暂无地址' }}
            </button>
            <button
              class="icon-btn soft"
              aria-label="商铺电话"
              @click="showDetails = true"
            >
              <Phone />
            </button>
          </div>
          <div class="between">
            <p class="row"><Clock />{{ shop.openHours || '营业时间未提供' }}</p>
            <button class="link" @click="showDetails = true">查看详情</button>
          </div>
        </div>
      </div>
      <aside class="panel">
        <div class="between">
          <h2>店铺优惠</h2>
          <button class="link" :disabled="refreshing" @click="refresh">
            {{ refreshing ? '查询中…' : '刷新' }}
          </button>
        </div>
        <ListState
          v-if="voucherError || !vouchers?.length"
          :error="voucherError"
          :loading="refreshing"
          :empty="!vouchers?.length"
          finished
          hint="这家店暂时没有优惠券"
          @more="refresh"
        />
        <VoucherCard
          v-for="v in vouchers"
          :key="v.id"
          :voucher="v"
          :now="now"
          :locked="refreshing || !!voucherError"
          @refresh="refresh"
        />
      </aside>
      <ReviewPreview shop class="shop-reviews" />
      <MapPreview v-model="showMap" :shop="shop" />
      <el-dialog v-model="showRanking" title="拱墅区好评榜" append-to-body>
        <div class="stack">
          <p class="muted">榜单和分项评分仅供展示，不参与店铺实际评分。</p>
          <div
            class="row rank-item"
            v-for="(name, i) in ['小河茶室', '桥西小馆', shop.name]"
            :key="i"
          >
            <b>{{ i + 1 }}</b
            >{{ name }}<span class="sample-tag">示例</span>
          </div>
        </div>
      </el-dialog>
      <el-dialog v-model="showDetails" title="商铺详情" append-to-body>
        <div class="stack">
          <h2>{{ shop.name }}</h2>
          <p>营业时间：{{ shop.openHours || '暂未提供' }}</p>
          <p>地址：{{ shop.address || shop.area || '暂未提供' }}</p>
          <p>电话：{{ shop.phone || '商家暂未提供联系电话' }}</p>
          <button class="btn soft" @click="showDetails = false">
            返回商铺
          </button>
        </div>
      </el-dialog>
    </div>
  </section>
</template>
<style scoped>
.stats {
  flex-wrap: wrap;
  gap: 16px;
}
.stats b {
  color: var(--ch-deal);
}
p svg {
  color: var(--ch-primary);
}
aside .between {
  margin-bottom: 8px;
}
.ranking {
  padding: 4px 12px 12px;
  border-radius: 10px;
  background: var(--ch-canvas);
}
.ranking button {
  width: 100%;
  font-weight: 600;
  font-size: 14px;
  color: var(--ch-primary);
  text-align: left;
}
.ranking .stats {
  gap: 6px 16px;
}
.rank-item {
  border-top: 1px solid var(--ch-divider);
  padding-top: 12px;
}
.rank-item b {
  color: var(--ch-deal);
}
.rank-item .sample-tag {
  margin-left: auto;
}
.address {
  text-align: left;
}
.address svg {
  color: var(--ch-primary);
}
.link {
  flex: none;
}
@media (min-width: 1024px) {
  .split {
    grid-template-rows: auto 1fr;
  }
  aside {
    grid-area: 1/2/3/3;
  }
  .shop-reviews {
    grid-area: 2/1;
  }
}
</style>
