<script setup>
import { ref } from 'vue'
import { isFollowed, follow } from '@/api/follow'
import { useResource } from '@/composables/useList'
const props = defineProps({ id: { type: [String, Number], required: true } })
const emit = defineEmits(['changed'])
const saving = ref(false)
const {
  data: followed,
  loading,
  error,
  load
} = useResource(() => isFollowed(props.id))
const toggle = async () => {
  if (saving.value) return
  saving.value = true
  try {
    await follow(props.id, !followed.value)
    followed.value = !followed.value
    emit('changed')
    ElMessage.success(followed.value ? '已关注' : '已取消关注')
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    saving.value = false
  }
}
</script>
<template>
  <button class="link" v-if="error" @click="load">重试关注状态</button>
  <button
    class="btn"
    v-else
    :class="{ soft: followed }"
    :disabled="saving || loading"
    @click="toggle"
  >
    {{ loading || saving ? '请稍候' : followed ? '取消关注' : '关注' }}
  </button>
</template>
