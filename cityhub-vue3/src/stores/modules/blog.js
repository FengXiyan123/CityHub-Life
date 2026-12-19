import { defineStore } from 'pinia'

// 笔记列表与详情共享页面变动，不跨账号或刷新持久化。
export const useBlogStore = defineStore('blog', {
  state: () => ({ likes: {}, latestPublishedId: null })
})
