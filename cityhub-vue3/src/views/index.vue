<script setup>
import { getHotBlogs } from '@/api/blog'
import { getShopTypeList } from '@/api/shop'
import { useList, useResource } from '@/composables/useList'
import HubImage from '@/components/HubImage.vue'
import BlogCard from '@/components/BlogCard.vue'
import ListState from '@/components/ListState.vue'
import { ArrowRight } from '@element-plus/icons-vue'
defineOptions({ name: 'HomePage' })
const types = useResource(getShopTypeList)
const { items, loading, error, finished, more } = useList(getHotBlogs)
</script>
<template>
  <div class="home">
    <nav v-if="types.data.value?.length" aria-label="商铺分类" class="types">
      <RouterLink
        v-for="t in types.data.value"
        :key="t.id"
        :to="{ path: '/shopList', query: { type: t.id, name: t.name } }"
      >
        <HubImage :path="t.icon" />{{ t.name }}
      </RouterLink>
    </nav>
    <ListState
      v-else
      :loading="types.loading.value"
      :error="types.error.value"
      finished
      empty
      hint="暂无商铺分类"
      @more="types.load"
    />
    <div class="between heading">
      <h1>热门探店</h1>
      <RouterLink class="row link" to="/shopList"
        >全部商铺<ArrowRight
      /></RouterLink>
    </div>
    <div class="grid">
      <BlogCard
        v-for="blog in items"
        :key="blog.id"
        :blog="blog"
        @changed="Object.assign(blog, $event)"
      />
    </div>
    <ListState
      v-bind="{ loading, error, finished }"
      :empty="!items.length"
      hint="暂无笔记，来分享你的第一次探店吧"
      auto
      @more="more"
    />
  </div>
</template>
<style scoped>
.types {
  display: grid;
  grid-template-columns: repeat(10, minmax(0, 1fr));
  gap: 8px;
  margin: 24px 0;
  background: white;
  border: 1px solid var(--ch-divider);
  border-radius: 16px;
  padding: 12px;
}
.types a {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  font-size: 14px;
  border-radius: 12px;
  padding-bottom: 8px;
}
.types a:hover {
  background: var(--ch-primary-soft);
}
.types :is(img, span) {
  width: 64px;
  height: 64px;
  object-fit: contain;
}
.heading {
  margin: 20px 0 12px;
}
.heading h1 {
  display: flex;
  align-items: center;
  gap: 10px;
}
.heading h1::before {
  content: '';
  width: 5px;
  height: 21px;
  border-radius: 4px;
  background: var(--ch-primary);
}
.heading a {
  min-height: 44px;
  gap: 4px;
}
@media (max-width: 960px) {
  .types {
    grid-template-columns: repeat(5, minmax(0, 1fr));
    margin: 14px 0;
    gap: 6px 0;
    padding: 6px 0;
  }
  .types :is(img, span) {
    width: 50px;
    height: 50px;
  }
  .heading {
    margin: 10px 0;
  }
}
@media (max-width: 420px) {
  .types a {
    font-size: 13px;
  }
}
</style>
