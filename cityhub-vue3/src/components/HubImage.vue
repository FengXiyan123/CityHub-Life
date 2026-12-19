<script setup>
import { Picture, Shop, User } from '@element-plus/icons-vue'
import { computed, ref, watch, onBeforeUnmount } from 'vue'
import { blogImage } from '@/utils/blogImage'
const props = defineProps({
  path: String,
  alt: { type: String, default: '' },
  kind: String
})
const src = computed(() => blogImage(props.path))
const failed = ref('')
const emit = defineEmits(['unavailable'])
let timer
const unavailable = () => {
  if (!src.value || failed.value === src.value) return
  failed.value = src.value
  emit('unavailable', props.path)
}
// 历史商铺使用站外图片。超时后展示占位，避免一直留白。
watch(
  src,
  (url) => {
    clearTimeout(timer)
    failed.value = ''
    if (props.kind === 'shop' && /^https?:\/\//.test(url))
      timer = setTimeout(unavailable, 8000)
  },
  { immediate: true }
)
const stopTimer = () => clearTimeout(timer)
onBeforeUnmount(stopTimer)
</script>
<template>
  <img
    v-if="src && failed !== src"
    :src="src"
    :alt="alt"
    :loading="kind === 'shop' ? 'eager' : 'lazy'"
    referrerpolicy="no-referrer"
    @load="stopTimer"
    @error="unavailable"
  />
  <span v-else class="fallback" role="img" :aria-label="alt || '暂无图片'"
    ><User v-if="kind === 'avatar'" /><Shop
      v-else-if="kind === 'shop'" /><Picture v-else
  /></span>
</template>
<style scoped>
img {
  background-color: var(--ch-primary-soft);
}
.fallback {
  display: grid;
  place-items: center;
  background: var(--ch-primary-soft);
  color: var(--ch-primary);
}
</style>
