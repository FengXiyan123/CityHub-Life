<script setup>
import { computed, ref } from 'vue'
import { getBlogById, likeBlog } from '@/api/blog'
import { useUserStore } from '@/stores'
import { useBlogStore } from '@/stores/modules/blog'
import router, { loginTarget } from '@/router'
const props = defineProps({ blog: { type: Object, required: true } })
const emit = defineEmits(['changed'])
const saving = ref(false)
const store = useUserStore()
const blogs = useBlogStore()
const display = computed(() => blogs.likes[props.blog.id] || props.blog)
const toggle = async () => {
  if (!store.token) return router.push(loginTarget())
  if (saving.value) return
  saving.value = true
  try {
    await likeBlog(props.blog.id)
    const { liked, isLike } = await getBlogById(props.blog.id)
    blogs.likes[props.blog.id] = { liked, isLike }
    emit('changed', { liked, isLike })
  } catch (e) {
    if (store.token) ElMessage.error(e.message)
  } finally {
    saving.value = false
  }
}
</script>
<template>
  <button
    class="row like"
    :aria-label="display.isLike ? '取消点赞' : '点赞'"
    :aria-pressed="!!display.isLike"
    :disabled="saving"
    @click="toggle"
  >
    <span aria-hidden="true" />{{ display.liked || 0 }}
  </button>
</template>
<style scoped>
.like {
  font-size: 14px;
  gap: 3px;
  flex: none;
  justify-content: center;
}
.like:hover,
.like[aria-pressed='true'] {
  color: var(--ch-deal);
}
.like span {
  width: 17px;
  height: 17px;
  background: currentColor;
  mask: url('@/assets/imgs/thumbup.png') center / contain no-repeat;
}
</style>
