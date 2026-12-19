<script setup>
import FootBar from '@/components/FootBar.vue'
import { useUserStore } from '@/stores'
import { ref, watch } from 'vue'
import { useBlogStore } from '@/stores/modules/blog'
const store = useUserStore()
const blogs = useBlogStore()
const session = ref(0)
watch(
  () => store.token,
  () => {
    blogs.$reset()
    session.value++
  }
)

// 仅在成功发布后重建热门列表。普通详情返回仍使用原列表和滚动位置。
const pageKey = (route) =>
  route.name === 'indexPage'
    ? `${route.fullPath}:${blogs.latestPublishedId}`
    : route.fullPath
</script>

<template>
  <FootBar v-if="!$route.meta.authPage" />
  <main class="wrap" :class="{ 'with-nav': !$route.meta.authPage }">
    <router-view v-slot="{ Component, route }">
      <!-- 仅缓存列表。切换会话后销毁缓存，防止混用点赞和个人数据。 -->
      <!-- 退出或过期时，路由跳转前不能再次挂载原来的受保护页面。 -->
      <KeepAlive :key="session" include="HomePage,ShopList" :max="6">
        <component
          v-if="!route.meta.private || store.token"
          :is="Component"
          :key="pageKey(route)"
        />
      </KeepAlive>
    </router-view>
  </main>
</template>
