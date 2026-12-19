import { createRouter, createWebHistory } from 'vue-router'
import { useUserStore } from '@/stores'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  scrollBehavior: (to, from, saved) => saved || { top: 0 },
  routes: [
    {
      path: '/',
      redirect: '/index'
    },
    {
      path: '/login',
      meta: { title: '验证码登录', authPage: true },
      name: 'LoginPage',
      component: () => import('@/views/login/LoginPage.vue')
    },
    {
      path: '/register',
      meta: { title: '注册与登录', authPage: true },
      name: 'RegisterPage',
      component: () => import('@/views/register/RegisterPage.vue')
    },
    {
      path: '/index',
      meta: { title: '发现杭州' },
      name: 'indexPage',
      component: () => import('@/views/index.vue')
    },
    {
      path: '/shopList',
      meta: { title: '找商铺' },
      component: () => import('@/views/shop/ShopList.vue')
    },
    {
      path: '/blogDetail/:id?', // 动态参数 `:id`
      meta: { title: '探店笔记', private: true },
      component: () => import('@/views/blog/BlogDetail.vue')
    },
    {
      path: '/blogEdit',
      meta: { title: '发布笔记', private: true },
      component: () => import('@/views/blog/BlogEdit.vue')
    },
    {
      path: '/InfoHtml',
      meta: { title: '我的', private: true },
      component: () => import('@/views/info/InfoHtml.vue')
    },
    {
      path: '/InfoEdit',
      meta: { title: '个人资料', private: true },
      component: () => import('@/views/info/InfoEdit.vue')
    },
    {
      path: '/InfoOther/:id?',
      meta: { title: '个人主页', private: true },
      component: () => import('@/views/info/InfoOther.vue')
    },
    {
      path: '/shopDetail/:id?',
      meta: { title: '商铺详情' },
      component: () => import('@/views/shop/ShopDetail.vue')
    }
  ]
})

export const loginTarget = (to = router.currentRoute.value) => ({
  path: '/login',
  query: { redirect: to.fullPath }
})

router.beforeEach((to) => {
  if (!to.matched.length) return '/index'
  if (to.meta.private && !useUserStore().token) return loginTarget(to)
})
router.afterEach((to, from, failure) => {
  if (!failure) document.title = `${to.meta.title} · CityHub-Life`
})
export default router
