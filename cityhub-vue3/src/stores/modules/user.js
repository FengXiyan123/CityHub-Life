import { defineStore } from 'pinia'

// 保留原持久化键，升级后已登录的用户无需重新登录。
export const useUserStore = defineStore('Hmdp-User', {
  state: () => ({ token: '', userInfo: {} }),
  persist: true
})
