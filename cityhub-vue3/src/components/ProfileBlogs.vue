<script setup>
import { ref, onMounted } from 'vue'
import { getBlogsOfUser } from '@/api/blog'
import { getFollowFeed } from '@/api/follow'
import { useList } from '@/composables/useList'
import BlogCard from './BlogCard.vue'
import ListState from './ListState.vue'
const props = defineProps({ id: [String, Number], feed: Boolean })

const useFeed = () => {
  let lastId = Date.now(),
    offset = 0
  const items = ref([]),
    loading = ref(false),
    finished = ref(false),
    error = ref('')
  const more = async () => {
    if (loading.value || finished.value) return
    loading.value = true
    error.value = ''
    try {
      const page = await getFollowFeed(lastId, offset)
      const seen = new Set(items.value.map((b) => String(b.id)))
      items.value.push(...page.list.filter((b) => !seen.has(String(b.id))))
      // 同一毫秒内可能跨多页，必须同时沿用服务端返回的两个游标。
      lastId = page.minTime
      offset = page.offset
      finished.value = Number(lastId) === 0
    } catch (e) {
      error.value = e.message
    } finally {
      loading.value = false
    }
  }
  onMounted(more)
  return { items, loading, finished, error, more }
}
const { items, loading, error, finished, more } = props.feed
  ? useFeed()
  : useList((current) => getBlogsOfUser(current, props.id))
</script>
<template>
  <div>
    <div class="grid">
      <BlogCard
        v-for="b in items"
        :key="b.id"
        :blog="b"
        :show-comments="!feed"
        @changed="Object.assign(b, $event)"
      />
    </div>
    <ListState
      v-bind="{ loading, error, finished }"
      :empty="!items.length"
      :hint="feed ? '关注的人发布笔记后会出现在这里' : '还没有发布笔记'"
      auto
      @more="more"
    />
  </div>
</template>
