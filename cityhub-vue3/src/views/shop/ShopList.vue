<script setup>
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getShopTypeList, getShopList, queryShopsByName } from '@/api/shop'
import { useList, useResource } from '@/composables/useList'
import PageTitle from '@/components/PageTitle.vue'
import SearchBox from '@/components/SearchBox.vue'
import ShopItem from '@/components/ShopItem.vue'
import ListState from '@/components/ListState.vue'

const router = useRouter()
// 列表以完整 URL 为缓存键，每个实例持有独立的查询快照和页码。
const { type, name, keyword = '' } = useRoute().query
const { data: types, error: typeError, load } = useResource(getShopTypeList)
const changeType = (event) => {
  const selected = types.value.find((t) => String(t.id) === event.target.value)
  router.push({
    path: '/shopList',
    query: selected ? { type: selected.id, name: selected.name } : {}
  })
}
const order = ref('')
const { items, loading, error, finished, more } = useList(
  (current) => {
    if (!type) return queryShopsByName(keyword, current)
    // 保留杭州演示坐标，距离不代表设备实时定位。
    return getShopList({ typeId: type, current, x: 120.149993, y: 30.334229 })
  },
  type ? 5 : 10
)
const sorted = computed(() =>
  order.value
    ? [...items.value].sort(
        (a, b) => (b[order.value] || 0) - (a[order.value] || 0)
      )
    : items.value
)
</script>
<template>
  <section class="narrow">
    <PageTitle>{{
      keyword ? `搜索「${keyword}」` : name || '全部商铺'
    }}</PageTitle>
    <SearchBox :initial="keyword" />
    <div class="between filters">
      <select
        v-if="types"
        :value="type || ''"
        aria-label="商铺分类"
        @change="changeType"
      >
        <option value="">{{ keyword ? '搜索结果' : '全部商铺' }}</option>
        <option v-for="t in types" :key="t.id" :value="t.id">
          {{ t.name }}
        </option>
      </select>
      <button class="link" v-else-if="typeError" @click="load">重试分类</button>
      <div class="chips">
        <button
          v-for="(label, key) in {
            '': type ? '距离' : '默认',
            comments: '人气',
            score: '评分'
          }"
          :key="key"
          :aria-pressed="order === key"
          @click="order = key"
        >
          {{ label }}
        </button>
      </div>
    </div>
    <p v-if="order || type" class="muted hint">
      {{
        order ? '对已加载的商铺排序' : '按杭州示例位置展示附近 5 公里内的商铺'
      }}
    </p>
    <div class="panel">
      <ShopItem v-for="shop in sorted" :key="shop.id" :shop="shop" />
      <ListState
        v-bind="{ loading, error, finished }"
        :empty="!items.length"
        hint="没有匹配的店铺，换个关键词或分类试试"
        auto
        @more="more"
      />
    </div>
  </section>
</template>
<style scoped>
.filters {
  margin: 16px 0;
  flex-wrap: wrap;
}
select {
  width: auto;
  max-width: 44%;
  font-size: 14px;
}
.chips button {
  padding: 0 8px;
}
.hint {
  margin: -6px 0 12px;
}
.panel {
  padding-block: 4px;
}
</style>
