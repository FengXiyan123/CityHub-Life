<script setup>
import { imageList } from '@/utils/blogImage'
import HubImage from './HubImage.vue'
import LikeButton from './LikeButton.vue'
defineProps({ blog: { type: Object, required: true }, showComments: Boolean })
defineEmits(['changed'])
</script>
<template>
  <article>
    <RouterLink :to="`/blogDetail/${blog.id}`">
      <HubImage
        class="cover"
        :path="imageList(blog.images)[0]"
        :alt="blog.title"
      />
      <h3>{{ blog.title }}</h3>
      <small v-if="showComments && blog.comments != null"
        >{{ blog.comments }} 条评论</small
      >
    </RouterLink>
    <div class="between muted">
      <RouterLink class="row author" :to="`/InfoOther/${blog.userId}`">
        <HubImage kind="avatar" :path="blog.icon" class="avatar" /><span
          class="clip"
          >{{ blog.name || '探店作者' }}</span
        >
      </RouterLink>
      <LikeButton :blog="blog" @changed="$emit('changed', $event)" />
    </div>
  </article>
</template>
<style scoped>
article {
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  min-width: 0;
}
.cover {
  width: 100%;
  aspect-ratio: 4/5;
  border-radius: 12px;
}
h3 {
  margin-top: 10px;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  line-height: 1.45;
}
.avatar {
  width: 24px;
  height: 24px;
  border-radius: 50%;
  flex: none;
}
.author {
  min-width: 0;
  min-height: 44px;
  gap: 6px;
}
@media (max-width: 480px) {
  h3 {
    font-size: 15px;
  }
  .between {
    gap: 2px;
  }
  .author {
    font-size: 13px;
  }
}
</style>
