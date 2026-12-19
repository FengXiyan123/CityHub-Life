import request from '@/utils/request'

export const uploadBlogImage = (data) => request.post('/upload/blog', data)
export const deleteBlogImage = (name) =>
  request.delete('/upload/blog/delete', { params: { name } })
export const createBlog = (data) => request.post('/blog', data)
export const getHotBlogs = (current) =>
  request.get('/blog/hot', { params: { current } })
export const getBlogsOfUser = (current, id) =>
  request.get(id ? '/blog/of/user' : '/blog/of/me', { params: { current, id } })
export const getBlogById = (id) => request.get(`/blog/${id}`)
export const getBlogLikes = (id) => request.get(`/blog/likes/${id}`)
export const likeBlog = (id) => request.put(`/blog/like/${id}`)

// 保留旧发布页的调用入口。附近查询尚未接入，找店仍使用 /shop/of/type。
export const publishBlog = createBlog
export const queryNearbyShops = (params) =>
  request.get('/shop/of/nearby', { params })
export { queryShopsByName } from './shop'
