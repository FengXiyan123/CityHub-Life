<script setup>
import { StarFilled, Location } from '@element-plus/icons-vue'
import { formatDistance, scoreText } from '@/utils/format'
import { imageList } from '@/utils/blogImage'
import HubImage from './HubImage.vue'
defineProps({ shop: { type: Object, required: true } })
</script>
<template>
  <RouterLink class="row shop" :to="`/shopDetail/${shop.id}`">
    <HubImage
      class="photo"
      :path="imageList(shop.images)[0]"
      kind="shop"
      :alt="shop.name"
    />
    <div class="summary">
      <h2>{{ shop.name }}</h2>
      <div class="row muted price">
        <b><StarFilled />{{ scoreText(shop.score) }}</b
        ><span v-if="shop.comments != null">{{ shop.comments }} 条评价</span
        ><span v-if="shop.avgPrice != null">¥{{ shop.avgPrice }}/人</span>
      </div>
      <p class="muted">{{ shop.area }} {{ formatDistance(shop.distance) }}</p>
      <p class="muted clip" v-if="shop.address">
        <Location /> {{ shop.address }}
      </p>
    </div>
  </RouterLink>
</template>
<style scoped>
.shop {
  gap: 16px;
  padding: 14px 0;
}
.shop + .shop {
  border-top: 1px solid var(--ch-divider);
}
.photo {
  width: clamp(88px, 24vw, 134px);
  aspect-ratio: 1;
  border-radius: 12px;
  flex: none;
}
.summary {
  display: grid;
  gap: 5px;
  grid-template-columns: minmax(0, 1fr);
}
.price {
  flex-wrap: wrap;
  gap: 4px 10px;
}
b {
  color: var(--ch-deal);
}
@media (max-width: 480px) {
  .shop {
    gap: 12px;
  }
  .muted {
    font-size: 13px;
  }
  h2 {
    font-size: 16px;
  }
}
</style>
