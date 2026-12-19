<script setup>
import { ArrowLeft } from '@element-plus/icons-vue'
import { useRouter } from 'vue-router'
const router = useRouter()
const back = () =>
  history.state?.back ? router.back() : router.replace('/index')
</script>
<template>
  <div class="row page-title">
    <button class="icon-btn" aria-label="返回" @click="back">
      <ArrowLeft />
    </button>
    <h1>
      <slot>{{ $route.meta.title }}</slot>
    </h1>
    <slot name="action" />
  </div>
</template>
<style scoped>
.page-title {
  margin: 14px 0 14px -10px;
}
h1 {
  flex: 1;
  min-width: 0;
}
</style>
