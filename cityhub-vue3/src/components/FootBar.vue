<script setup>
import { ref } from 'vue'
import {
  House,
  Location,
  Bell,
  Plus,
  User,
  MapLocation,
  ArrowDown
} from '@element-plus/icons-vue'
import SearchBox from './SearchBox.vue'
import MapPreview from './MapPreview.vue'
const showMap = ref(false)
const showCity = ref(false)
</script>
<template>
  <header>
    <div class="wrap bar">
      <RouterLink class="brand row" to="/index"
        ><img
          src="/cityhub.svg"
          alt=""
          width="36"
          height="36"
        />CityHub</RouterLink
      >
      <button
        class="city row"
        aria-label="切换城市，当前杭州"
        @click="showCity = true"
      >
        <Location />杭州<ArrowDown />
      </button>
      <SearchBox v-if="$route.path === '/index'" class="home-search" />
      <nav aria-label="主导航">
        <RouterLink to="/index"><House />首页</RouterLink>
        <button aria-haspopup="dialog" @click="showMap = true">
          <MapLocation />地图
        </button>
        <RouterLink class="publish" to="/blogEdit"><Plus />发布</RouterLink>
        <RouterLink
          to="/InfoHtml?tab=messages"
          :aria-current-value="
            $route.query.tab === 'messages' ? 'page' : 'false'
          "
          :class="{ active: $route.query.tab === 'messages' }"
          ><Bell />消息</RouterLink
        >
        <RouterLink
          to="/InfoHtml"
          :aria-current-value="
            $route.query.tab === 'messages' ? 'false' : 'page'
          "
          :class="{
            active:
              $route.path === '/InfoHtml' && $route.query.tab !== 'messages'
          }"
          ><User />我的</RouterLink
        >
      </nav>
    </div>
  </header>
  <MapPreview v-model="showMap" />
  <el-dialog v-model="showCity" title="选择城市" append-to-body>
    <div class="stack">
      <p class="muted">目前仅开放杭州，其他城市暂未开放。</p>
      <button class="btn soft" @click="showCity = false">
        杭州 · 当前城市
      </button>
    </div>
  </el-dialog>
</template>
<style scoped>
header {
  background: white;
  border-bottom: 1px solid var(--ch-divider);
}
.bar,
.brand,
nav,
nav :is(a, button) {
  display: flex;
  align-items: center;
}
.bar {
  min-height: 72px;
  gap: 20px;
}
.brand {
  font-size: 25px;
  letter-spacing: -1px;
  font-weight: 800;
  color: var(--ch-primary);
  min-height: 44px;
}
.city {
  font-size: 14px;
  gap: 4px;
  white-space: nowrap;
}
.city svg {
  color: var(--ch-primary);
}
.home-search {
  flex: 1;
  max-width: 460px;
  margin-inline: auto;
}
nav {
  margin-left: auto;
  gap: 12px;
}
nav :is(a, button) {
  justify-content: center;
  gap: 6px;
  font-size: 15px;
  min-width: 44px;
  min-height: 44px;
  padding: 0 10px;
  color: var(--ch-muted);
  border-radius: 10px;
}
nav :is(a, button):hover,
nav .active,
nav a.router-link-active:not([href^='/InfoHtml']) {
  color: var(--ch-primary);
  font-weight: 600;
  background: var(--ch-primary-soft);
}
nav .publish {
  order: 1;
  background: var(--ch-primary);
  color: white;
  padding: 0 18px;
}
@media (max-width: 960px) {
  .bar,
  nav {
    gap: 6px;
  }
  nav :is(a, button) {
    padding: 0 6px;
  }
}
@media (max-width: 767px) {
  .bar {
    flex-wrap: wrap;
    min-height: 56px;
    padding: 6px 0;
    gap: 6px 14px;
  }
  .brand {
    font-size: 22px;
  }
  .brand img {
    width: 30px;
    height: 30px;
  }
  .city {
    margin-left: auto;
  }
  .home-search {
    flex: 1 0 100%;
    max-width: none;
    margin-bottom: 8px;
  }
  nav {
    position: fixed;
    bottom: 0;
    left: 0;
    right: 0;
    z-index: 30;
    background: white;
    border-top: 1px solid var(--ch-divider);
    padding: 6px 12px calc(6px + env(safe-area-inset-bottom));
  }
  nav :is(a, button),
  nav .publish {
    flex: 1;
    flex-direction: column;
    gap: 1px;
    font-size: 14px;
    padding: 4px 0;
    order: 0;
  }
  nav svg {
    width: 22px;
    height: 22px;
  }
}
@media (min-width: 768px) and (max-width: 900px) {
  .bar {
    flex-wrap: wrap;
    padding-block: 10px;
  }
  .home-search {
    order: 1;
    flex-basis: 100%;
    max-width: none;
  }
}
</style>
