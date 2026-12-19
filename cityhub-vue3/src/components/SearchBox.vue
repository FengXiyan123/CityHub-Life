<script setup>
import { Search } from '@element-plus/icons-vue'
import { ref } from 'vue'
import { useRouter } from 'vue-router'
const props = defineProps({ initial: { type: String, default: '' } })
const value = ref(props.initial)
const router = useRouter()
const submit = () =>
  router.push({ path: '/shopList', query: { keyword: value.value.trim() } })
</script>
<template>
  <form role="search" class="row" @submit.prevent="submit">
    <Search /><input
      v-model="value"
      type="search"
      placeholder="搜索商户名称"
      aria-label="搜索商户名称"
      maxlength="100"
    />
    <button class="link">搜索</button>
  </form>
</template>
<style scoped>
form {
  border-radius: 12px;
  border: 1px solid #748884;
  background: var(--ch-canvas);
  padding: 0 10px 0 14px;
  color: var(--ch-muted);
}
form:focus-within {
  outline: 2px solid var(--ch-primary);
}
form input[type='search'] {
  background: transparent;
  border: none;
  padding: 0;
  min-height: 44px;
  color: var(--ch-text);
  outline: none;
}
button {
  flex: none;
}
</style>
