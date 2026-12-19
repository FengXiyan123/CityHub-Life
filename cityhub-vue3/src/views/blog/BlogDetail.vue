<script setup>
import { ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { getBlogById, getBlogLikes } from '@/api/blog'
import { getShopById } from '@/api/shop'
import { getUser } from '@/api/user'
import { useResource } from '@/composables/useList'
import { formatTime } from '@/utils/format'
import HubImage from '@/components/HubImage.vue'
import PhotoGallery from '@/components/PhotoGallery.vue'
import PageTitle from '@/components/PageTitle.vue'
import ListState from '@/components/ListState.vue'
import ShopItem from '@/components/ShopItem.vue'
import FollowButton from '@/components/FollowButton.vue'
import LikeButton from '@/components/LikeButton.vue'
import ReviewPreview from '@/components/ReviewPreview.vue'
import ShareButton from '@/components/ShareButton.vue'
const route = useRoute()
const reviews = ref(null)
const id = route.params.id || route.query.id
const {
  data: blog,
  loading,
  error,
  load
} = useResource(async () => {
  if (!id) throw new Error('缺少笔记编号')
  const note = await getBlogById(id)
  // 历史笔记的换行标记转为纯文本，不直接渲染用户输入的 HTML。
  return { ...note, content: note.content?.replace(/<br\s*\/?>/gi, '\n') }
})
const {
  data: me,
  error: userError,
  load: loadMe
} = useResource(() => getUser())
const {
  data: likes,
  load: reloadLikes,
  error: likesError
} = useResource(() => (id ? getBlogLikes(id) : []))
const update = (state) => {
  Object.assign(blog.value, state)
  reloadLikes()
}
// 关联店铺单独加载，店铺已下架时正文仍然可读。
const shop = ref(null),
  shopError = ref('')
const loadShop = async () => {
  shopError.value = ''
  try {
    shop.value = await getShopById(blog.value.shopId)
  } catch (e) {
    shopError.value = e.message
  }
}
watch(blog, () => {
  if (blog.value?.shopId) loadShop()
})
</script>
<template>
  <section>
    <PageTitle
      ><template #action><ShareButton v-if="blog" /></template
    ></PageTitle>
    <ListState
      v-if="!blog"
      v-bind="{ loading, error }"
      empty
      finished
      hint="笔记不存在"
      @more="load"
    />
    <div v-else class="split">
      <article class="stack">
        <div class="between">
          <RouterLink
            :to="
              String(me?.id) === String(blog.userId)
                ? '/InfoHtml'
                : `/InfoOther/${blog.userId}`
            "
            class="row"
          >
            <HubImage class="avatar" kind="avatar" :path="blog.icon" />
            <div>
              <b>{{ blog.name || '探店作者' }}</b>
              <p class="muted" v-if="blog.createTime">
                {{ formatTime(blog.createTime) }}
              </p>
            </div>
          </RouterLink>
          <FollowButton
            v-if="me && String(me.id) !== String(blog.userId)"
            :id="blog.userId"
          />
          <button v-else-if="userError" class="link" @click="loadMe">
            重试用户信息
          </button>
        </div>
        <PhotoGallery :images="blog.images" :title="blog.title" />
        <div class="between">
          <h1>{{ blog.title }}</h1>
          <LikeButton :blog="blog" @changed="update" />
        </div>
        <p class="content">{{ blog.content }}</p>
        <a
          class="row link"
          href="#reviews"
          @click.prevent="reviews?.scrollIntoView()"
        >
          评论 {{ blog.comments ?? '' }} · 查看示例评价
        </a>
      </article>
      <aside class="stack">
        <div class="panel" v-if="blog.shopId">
          <h2>笔记中的店</h2>
          <ShopItem v-if="shop" :shop="shop" />
          <ListState
            v-else
            :error="shopError"
            :loading="!shopError"
            finished
            @more="loadShop"
          />
        </div>
        <div class="panel">
          <h2>最早点赞的人</h2>
          <div class="row likes" v-if="likes?.length">
            <RouterLink
              v-for="u in likes"
              :key="u.id"
              :title="u.nickName"
              :to="`/InfoOther/${u.id}`"
            >
              <HubImage
                class="avatar"
                kind="avatar"
                :path="u.icon"
                :alt="u.nickName"
              />
            </RouterLink>
          </div>
          <ListState
            v-else
            :error="likesError"
            :loading="!likes"
            empty
            finished
            hint="还没有人点赞"
            @more="reloadLikes"
          />
        </div>
      </aside>
      <div id="reviews" ref="reviews"><ReviewPreview /></div>
    </div>
  </section>
</template>
<style scoped>
.content {
  white-space: pre-wrap;
  line-height: 1.85;
}
.likes {
  margin-top: 16px;
  flex-wrap: wrap;
}
.avatar {
  width: 44px;
  height: 44px;
  border-radius: 50%;
  flex: none;
}
</style>
