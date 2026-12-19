<script setup>
import { getUserInfo } from '@/api/user'
import { useResource } from '@/composables/useList'
import FollowButton from './FollowButton.vue'
import HubImage from './HubImage.vue'
const props = defineProps({
  user: { type: Object, required: true },
  own: Boolean
})
const {
  data: info,
  error,
  load
} = useResource(() => getUserInfo(props.user.id))
</script>
<template>
  <section class="panel stack">
    <div class="between">
      <div class="row identity">
        <HubImage
          class="portrait"
          kind="avatar"
          :path="user.icon"
          :alt="user.nickName"
        />
        <div>
          <h2>{{ user.nickName }}</h2>
          <p class="muted" v-if="info?.city">{{ info.city }}</p>
        </div>
      </div>
      <RouterLink v-if="own" class="btn soft" to="/InfoEdit"
        >编辑资料</RouterLink
      >
      <FollowButton v-else :id="user.id" @changed="load" />
    </div>
    <p v-if="error" class="danger">
      {{ error }} <button class="link" @click="load">重试</button>
    </p>
    <template v-else>
      <p v-if="info?.introduce">{{ info.introduce }}</p>
      <RouterLink class="link row" v-else-if="own" to="/InfoEdit"
        >添加个人简介，让大家更好地认识你</RouterLink
      >
      <div class="row counts muted">
        <span
          ><b>{{ info?.followee || 0 }}</b> 关注</span
        >
        <span
          ><b>{{ info?.fans || 0 }}</b> 粉丝</span
        >
        <span v-if="info?.level > 0">会员 Lv.{{ info.level }}</span>
      </div>
    </template>
    <slot :info="info" />
  </section>
</template>
<style scoped>
.identity {
  min-width: 0;
  gap: 12px;
}
.portrait {
  width: clamp(52px, 10vw, 76px);
  aspect-ratio: 1;
  border-radius: 50%;
  flex: none;
}
.counts {
  flex-wrap: wrap;
  gap: 16px;
}
.link {
  min-height: 44px;
}
.counts b {
  color: var(--ch-text);
  font-size: 18px;
}
</style>
