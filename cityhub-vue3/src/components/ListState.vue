<script setup>
import { onMounted, onUnmounted, ref } from 'vue'
const props = defineProps({
  error: String,
  loading: Boolean,
  finished: Boolean,
  empty: Boolean,
  hint: { type: String, default: '暂无内容' },
  auto: Boolean
})
const emit = defineEmits(['more'])
const end = ref()
let observer
onMounted(() => {
  if (!props.auto) return
  observer = new IntersectionObserver(([entry]) => {
    if (
      entry.isIntersecting &&
      !props.loading &&
      !props.error &&
      !props.finished
    )
      emit('more')
  })
  observer.observe(end.value)
})
onUnmounted(() => observer?.disconnect())
</script>
<template>
  <div ref="end" class="state muted" role="status">
    <template v-if="loading"
      ><span class="skeleton" v-if="empty" />正在加载…</template
    >
    <template v-else-if="error"
      >{{ error }}
      <button class="link" @click="emit('more')">重试</button></template
    >
    <template v-else-if="finished">{{ empty ? hint : '已经到底了' }}</template>
    <button v-else class="link" @click="emit('more')">加载更多</button>
  </div>
</template>
<style scoped>
.state {
  text-align: center;
  padding: 16px 0;
}
.skeleton {
  display: block;
  height: 110px;
  margin-bottom: 16px;
  background: var(--ch-divider);
  border-radius: 12px;
}
</style>
