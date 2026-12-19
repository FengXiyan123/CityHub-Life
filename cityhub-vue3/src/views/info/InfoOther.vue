<script setup>
import { ref } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { getUser } from '@/api/user'
import { getCommonFollows } from '@/api/follow'
import { useResource } from '@/composables/useList'
import ProfileHeader from '@/components/ProfileHeader.vue'
import ProfileBlogs from '@/components/ProfileBlogs.vue'
import HubImage from '@/components/HubImage.vue'
import PageTitle from '@/components/PageTitle.vue'
import ListState from '@/components/ListState.vue'
const route = useRoute(),
  router = useRouter()
const id = route.params.id || route.query.id
const common = ref(false)
const {
  data: user,
  error,
  loading,
  load
} = useResource(async () => {
  const me = await getUser()
  if (!id || String(me.id) === String(id)) {
    await router.replace('/InfoHtml')
    return
  }
  return getUser(id)
})
const {
  data: people,
  error: peopleError,
  loading: pending,
  load: reload
} = useResource(() => (id ? getCommonFollows(id) : []))
</script>
<template>
  <section>
    <PageTitle />
    <ListState
      v-if="!user"
      v-bind="{ error, loading }"
      empty
      finished
      hint="未找到用户"
      @more="load"
    />
    <div v-else class="stack">
      <ProfileHeader :user="user" />
      <div class="chips">
        <button :aria-pressed="!common" @click="common = false">笔记</button>
        <button :aria-pressed="common" @click="common = true">共同关注</button>
      </div>
      <ProfileBlogs v-show="!common" :id="id" />
      <div class="panel stack" v-if="common">
        <RouterLink
          class="row"
          v-for="u in people"
          :key="u.id"
          :to="`/InfoOther/${u.id}`"
        >
          <HubImage kind="avatar" :path="u.icon" class="avatar" />{{
            u.nickName
          }}
        </RouterLink>
        <ListState
          v-if="!people?.length"
          :error="peopleError"
          :loading="pending"
          empty
          finished
          hint="暂时没有共同关注的人"
          @more="reload"
        />
      </div>
    </div>
  </section>
</template>
<style scoped>
.avatar {
  width: 44px;
  height: 44px;
  border-radius: 50%;
}
</style>
