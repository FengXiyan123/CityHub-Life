import axios from 'axios'
import JSONbig from 'json-bigint'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores'
import router, { loginTarget } from '@/router'

export const baseURL = '/api'
const parser = JSONbig({ storeAsString: true })
const request = axios.create({
  baseURL,
  timeout: 10000,
  // 雪花 ID 在 JSON.parse 之前即需按字符串解析。
  transformResponse: [
    (raw) => {
      try {
        return raw ? parser.parse(raw) : null
      } catch {
        return null
      }
    }
  ]
})

request.interceptors.request.use((config) => {
  const { token } = useUserStore()
  if (token) config.headers.Authorization = token
  return config
})

// 后端在 HTTP 200 中也可能返回业务失败，页面只在成功后变更状态。
request.interceptors.response.use(
  ({ data }) => {
    if (!data?.success)
      throw new Error(data?.errorMsg || '请求未完成，请稍后重试')
    return data.data
  },
  (error) => {
    const { response, config } = error
    const store = useUserStore()
    if (response?.status === 401) {
      // 并行请求只处理当前会话的首次失效。
      if (store.token && store.token === config.headers.Authorization) {
        store.$reset()
        ElMessage.warning('登录已过期，请重新登录')
        router.replace(loginTarget())
      }
      throw new Error('请先登录')
    }
    const msg =
      response?.status === 429 ? '操作频繁，请稍后再试' : '连接失败，请稍后重试'
    throw new Error(response?.data?.errorMsg || msg, { cause: error })
  }
)
export default request
