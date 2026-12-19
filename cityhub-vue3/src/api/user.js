import request from '@/utils/request'

export const userGetCode = (phone) =>
  request.post('/user/code', null, { params: { phone } })
export const userLogin = (data) => request.post('/user/login', data)
export const logout = () => request.post('/user/logout')
export const getUser = (id) => request.get(id ? `/user/${id}` : '/user/me')
export const getUserInfo = (id) => request.get(`/user/info/${id}`)
export const sign = () => request.post('/user/sign')
export const signCount = () => request.get('/user/sign/count')
