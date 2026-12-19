<script setup>
import { computed, ref } from 'vue'
import { ArrowLeft, ArrowRight } from '@element-plus/icons-vue'
import { imageList, blogImage } from '@/utils/blogImage'
import HubImage from './HubImage.vue'
const props = defineProps({ images: String, title: String, kind: String })
const unavailable = ref([])
const photos = computed(() =>
  imageList(props.images).filter(
    (path) => blogImage(path) && !unavailable.value.includes(path)
  )
)
const current = ref(0)
const preview = ref(false)
const skipImage = (path) => {
  unavailable.value.push(path)
  current.value = Math.max(0, Math.min(current.value, photos.value.length - 1))
}
let start
const touchStart = (event) => {
  start = event.touches[0]
}
const swipe = (e) => {
  if (!start) return
  const end = e.changedTouches[0]
  const dx = end.clientX - start.clientX
  if (Math.abs(dx) > Math.max(45, Math.abs(end.clientY - start.clientY)))
    move(Math.sign(-dx))
  start = null
}
const move = (step) => {
  current.value = Math.max(
    0,
    Math.min(photos.value.length - 1, current.value + step)
  )
}
</script>
<template>
  <figure
    class="gallery"
    @touchstart.passive="touchStart"
    @touchend.passive="swipe"
    @keydown.left="move(-1)"
    @keydown.right="move(1)"
  >
    <button
      v-if="photos.length"
      class="open"
      aria-label="查看原图"
      @click="preview = true"
    >
      <HubImage
        :key="photos[current]"
        class="picture"
        :path="photos[current]"
        :alt="title"
        :kind="kind"
        @unavailable="skipImage"
      />
    </button>
    <HubImage v-else class="picture" :kind="kind" />
    <template v-if="photos.length > 1">
      <button
        class="prev"
        aria-label="上一张"
        :disabled="!current"
        @click="move(-1)"
      >
        <ArrowLeft />
      </button>
      <button
        class="next"
        aria-label="下一张"
        :disabled="current === photos.length - 1"
        @click="move(1)"
      >
        <ArrowRight />
      </button>
      <small aria-live="polite">{{ current + 1 }} / {{ photos.length }}</small>
    </template>
    <el-image-viewer
      v-if="preview"
      :url-list="photos.map(blogImage)"
      :initial-index="current"
      teleported
      @switch="current = $event"
      @close="preview = false"
    />
  </figure>
</template>
<style scoped>
.gallery {
  position: relative;
  border-radius: 16px;
  overflow: hidden;
  background: var(--ch-divider);
}
.open,
.picture {
  display: block;
  width: 100%;
}
.picture {
  aspect-ratio: 16/9;
}
.open {
  cursor: zoom-in;
}
.open:focus-visible {
  outline-offset: -4px;
}
.prev,
.next,
small {
  position: absolute;
  color: white;
  background: #142727b8;
  border-radius: 24px;
}
.prev,
.next {
  top: 50%;
  transform: translateY(-50%);
  left: 10px;
}
.next {
  right: 10px;
  left: auto;
}
button:disabled {
  opacity: 0.5;
}
small {
  bottom: 12px;
  right: 12px;
  padding: 3px 10px;
}
</style>
