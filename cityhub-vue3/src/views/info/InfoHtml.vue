<script setup>
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useUserStore } from '@/stores'
import { getUser, logout, sign, signCount } from '@/api/user'
import { useResource } from '@/composables/useList'
import ProfileHeader from '@/components/ProfileHeader.vue'
import ProfileBlogs from '@/components/ProfileBlogs.vue'
import NoticeList from '@/components/NoticeList.vue'
import ReviewPreview from '@/components/ReviewPreview.vue'
import PageTitle from '@/components/PageTitle.vue'
import ListState from '@/components/ListState.vue'
const router = useRouter(),
  store = useUserStore()
const tab = useRoute().query.tab || 'mine'
const tabs = [
  ['mine', '我的笔记'],
  ['reviews', '评价'],
  ['fans', '粉丝'],
  ['feed', '关注动态'],
  ['messages', '消息']
]
const { data: me, loading, error, load } = useResource(() => getUser())
const {
  data: count,
  error: signError,
  load: check,
  loading: checking
} = useResource(signCount)
const signing = ref(false),
  leaving = ref(false)
const checkIn = async () => {
  if (signing.value) return
  signing.value = true
  try {
    await sign()
    await check()
    ElMessage.success('签到成功')
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    signing.value = false
  }
}
const leave = async () => {
  if (leaving.value) return
  leaving.value = true
  try {
    await logout()
    store.$reset()
    await router.replace('/login')
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    leaving.value = false
  }
}
</script>
<template>
  <section>
    <PageTitle
      ><template #action
        ><button class="link" :disabled="leaving" @click="leave">
          退出登录
        </button></template
      ></PageTitle
    >
    <ListState
      v-if="!me"
      v-bind="{ loading, error }"
      empty
      finished
      @more="load"
    />
    <div v-else class="stack">
      <ProfileHeader :user="me" own v-slot="{ info }">
        <p v-if="tab === 'fans' && info" class="muted">
          已有 {{ info.fans || 0 }} 人关注了你
        </p>
        <div class="between check">
          <template v-if="signError"
            ><small>{{ signError }}</small
            ><button class="link" @click="check">重试签到状态</button></template
          >
          <template v-else>
            <span>{{
              checking ? '读取签到状态…' : `本月连续签到 ${count || 0} 天`
            }}</span>
            <button
              class="btn"
              :disabled="checking || signing || count > 0"
              @click="checkIn"
            >
              {{ count > 0 ? '今日已签到' : '签到' }}
            </button>
          </template>
        </div>
      </ProfileHeader>
      <nav class="chips" aria-label="个人中心">
        <RouterLink
          v-for="[key, label] in tabs"
          :key="key"
          :to="key === 'mine' ? '/InfoHtml' : `/InfoHtml?tab=${key}`"
          :aria-current-value="tab === key ? 'page' : 'false'"
          >{{ label }}</RouterLink
        >
      </nav>
      <NoticeList v-if="tab === 'messages'" />
      <ReviewPreview v-else-if="tab === 'reviews'" personal />
      <section v-else-if="tab === 'fans'" class="panel stack">
        <h2>我的粉丝</h2>
        <p class="muted">粉丝名单暂未开放，可在个人资料区查看粉丝数。</p>
      </section>
      <ProfileBlogs v-else :feed="tab === 'feed'" />
    </div>
  </section>
</template>
<style scoped>
.check {
  border-top: 1px solid var(--ch-divider);
  padding-top: 12px;
  font-size: 14px;
}
@media (max-width: 480px) {
  .chips {
    gap: 0;
    justify-content: space-between;
  }
  .chips a {
    padding: 0 6px;
    min-width: 44px;
  }
}
</style>
