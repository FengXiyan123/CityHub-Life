<script setup>
import { Bell } from '@element-plus/icons-vue'
import { useResource } from '@/composables/useList'
import { getNotifications } from '@/api/voucher'
import ListState from './ListState.vue'
const { data, loading, error, load } = useResource(getNotifications)
</script>
<template>
  <section class="panel">
    <div class="between">
      <h2>站内通知</h2>
      <button class="link" :disabled="loading" @click="load">刷新</button>
    </div>
    <ListState
      v-if="error || !data?.length"
      v-bind="{ loading, error }"
      finished
      empty
      hint="还没有开抢或到券通知"
      @more="load"
    />
    <article v-for="(notice, i) in data" :key="i" class="row">
      <Bell />
      <div>
        {{ notice.content }}
        <p class="muted" v-if="notice.voucherId">券号 {{ notice.voucherId }}</p>
        <p v-if="notice.orderId" class="muted">订单号 {{ notice.orderId }}</p>
      </div>
    </article>
  </section>
</template>
<style scoped>
article {
  border-top: 1px solid var(--ch-divider);
  padding: 16px 0;
  gap: 16px;
}
svg {
  color: var(--ch-primary);
}
</style>
