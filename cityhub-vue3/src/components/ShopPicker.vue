<script setup>
import { ref } from 'vue'
import { queryShopsByName } from '@/api/shop'
import { useList } from '@/composables/useList'
import ListState from './ListState.vue'
const props = defineProps({ initial: String })
const keyword = ref(props.initial)
const { items, more, loading, error, finished } = useList((page) =>
  queryShopsByName(props.initial, page)
)
const emit = defineEmits(['search', 'pick'])
</script>
<template>
  <form class="row" @submit.prevent="emit('search', keyword.trim())">
    <input
      v-model="keyword"
      placeholder="搜索商户名称"
      aria-label="搜索商户名称"
      type="search"
    />
    <button class="btn">搜索</button>
  </form>
  <div class="shops">
    <button
      type="button"
      class="between"
      v-for="shop in items"
      :key="shop.id"
      @click="emit('pick', shop)"
    >
      <span>{{ shop.name }}</span
      ><small>{{ shop.area }}</small>
    </button>
    <ListState
      v-bind="{ loading, error, finished }"
      :empty="!items.length"
      hint="未找到店铺，请更换关键词"
      @more="more"
    />
  </div>
</template>
<style scoped>
.shops {
  max-height: 45dvh;
  overflow: auto;
  margin-top: 12px;
}
.shops button {
  width: 100%;
  text-align: left;
  padding: 12px 0;
  border-bottom: 1px solid var(--ch-divider);
}
.shops button:hover {
  color: var(--ch-primary);
}
</style>
