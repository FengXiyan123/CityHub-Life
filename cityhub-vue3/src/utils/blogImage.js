import { baseURL } from '@/utils/request'

// 初始数据引用打包资源；新增笔记只保存服务端返回的路径，不把代理前缀写入数据库。
const assets = import.meta.glob(
  '/src/assets/imgs/{blogs,icons,types}/**/*.{jpg,jpeg,png}',
  {
    eager: true,
    query: '?url',
    import: 'default'
  }
)

export const imageList = (paths) =>
  (paths || '')
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean)

export const blogImage = (path) => {
  if (path?.startsWith('/imgs/notes/')) return baseURL + path
  if (/^https?:\/\//.test(path)) return path
  const key = path?.startsWith('/types/') ? '/imgs' + path : path
  return assets['/src/assets' + key]
}
