import request from '@/utils/request'

export const follow = (id, state) => request.put(`/follow/${id}/${state}`)
export const isFollowed = (id) => request.get(`/follow/or/not/${id}`)
export const getCommonFollows = (id) => request.get(`/follow/common/${id}`)
export const getFollowFeed = (lastId, offset) =>
  request.get('/blog/of/follow', { params: { lastId, offset } })

// 保留参考项目的列表接口定义；当前后端仅提供计数和共同关注。
export const getFollows = (id) => request.get(`/follow/${id}`)
export const getFans = (id) => request.get(`/follow/fans/${id}`)
export const unfollow = (id) => follow(id, false)
