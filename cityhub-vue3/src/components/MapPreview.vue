<script setup>
import { LocationFilled } from '@element-plus/icons-vue'
defineProps({ shop: Object })
const visible = defineModel({ type: Boolean })
</script>

<template>
  <el-dialog v-model="visible" title="地图" append-to-body>
    <div class="stack">
      <div class="map">
        <LocationFilled />
        <strong>{{ shop?.name || '杭州' }}</strong>
        <span class="sample-tag">位置示意</span>
      </div>
      <p v-if="shop?.address">{{ shop.address }}</p>
      <p class="muted">地图定位与路线导航暂未开放，示意图不代表实际位置。</p>
      <RouterLink
        v-if="!shop"
        class="btn"
        to="/shopList"
        @click="visible = false"
        >浏览杭州商铺</RouterLink
      >
      <button v-else class="btn soft" @click="visible = false">返回商铺</button>
    </div>
  </el-dialog>
</template>

<style scoped>
.map {
  position: relative;
  display: grid;
  place-items: center;
  align-content: center;
  min-height: 180px;
  border-radius: 12px;
  padding: 36px 16px;
  background:
    linear-gradient(35deg, transparent 52%, #b8e1de 52% 60%, transparent 60%),
    repeating-linear-gradient(115deg, transparent 0 56px, white 56px 63px),
    repeating-linear-gradient(25deg, transparent 0 48px, white 48px 54px),
    #e5efe9;
}
.map svg {
  font-size: 32px;
  color: var(--ch-primary);
}
.map strong {
  padding: 4px 10px;
  background: white;
  border-radius: 8px;
}
.sample-tag {
  position: absolute;
  right: 10px;
  top: 10px;
}
</style>
