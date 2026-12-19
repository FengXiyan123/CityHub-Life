import { ref, onMounted } from 'vue'

// 普通分页按接口各自的页长判断结束，失败时重试当前页。
export const useList = (fetchPage, size = 10) => {
  const items = ref([]),
    loading = ref(false),
    error = ref(''),
    finished = ref(false)
  let current = 1
  const more = async () => {
    if (loading.value || finished.value) return
    loading.value = true
    error.value = ''
    try {
      const page = (await fetchPage(current)) || []
      const seen = new Set(items.value.map((i) => String(i.id)))
      const fresh = page.filter((i) => !seen.has(String(i.id)))
      items.value.push(...fresh)
      finished.value = page.length < size || !fresh.length
      current++
    } catch (e) {
      error.value = e.message
    } finally {
      loading.value = false
    }
  }
  onMounted(more)
  return { items, loading, finished, error, more }
}

export const useResource = (fetchData) => {
  const data = ref(null),
    loading = ref(false),
    error = ref('')
  const load = async () => {
    if (loading.value) return
    loading.value = true
    error.value = ''
    try {
      data.value = await fetchData()
    } catch (e) {
      error.value = e.message
    } finally {
      loading.value = false
    }
  }
  onMounted(load)
  return { data, loading, error, load }
}
