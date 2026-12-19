// 格式化时间
import { dayjs } from 'element-plus'

export const formatTime = (time) => dayjs(time).format('YYYY年MM月DD日')
export const formatDistance = (value) => {
  if (value == null || value === '' || !Number.isFinite(Number(value)))
    return ''
  return value < 1000
    ? `${Math.round(value)} 米`
    : `${(value / 1000).toFixed(1)} 公里`
}
export const scoreText = (value) =>
  value > 0 ? `${(value / 10).toFixed(1)} 分` : '暂无评分'
export const money = (cents) =>
  cents == null ? '—' : (Number(cents) / 100).toFixed(2)
