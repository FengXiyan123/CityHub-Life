<script setup>
import { ref } from 'vue'
import { Share } from '@element-plus/icons-vue'
const visible = ref(false)
const url = ref('')
const share = async () => {
  url.value = window.location.href
  try {
    await navigator.clipboard.writeText(url.value)
    ElMessage.success('链接已复制')
  } catch {
    visible.value = true
  }
}
</script>

<template>
  <button class="row link" @click="share"><Share />分享</button>
  <el-dialog v-model="visible" title="分享链接" append-to-body>
    <label
      >请手动复制链接<input
        readonly
        :value="url"
        @focus="$event.target.select()"
    /></label>
  </el-dialog>
</template>
