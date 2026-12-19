<script setup>
import { ref, computed, onBeforeUnmount, onMounted } from 'vue'
import { onBeforeRouteLeave, useRouter } from 'vue-router'
import { Camera, Close, Location, ArrowRight } from '@element-plus/icons-vue'
import { ElMessageBox } from 'element-plus'
import { uploadBlogImage, deleteBlogImage, createBlog } from '@/api/blog'
import { useBlogStore } from '@/stores/modules/blog'
import PageTitle from '@/components/PageTitle.vue'
import ShopPicker from '@/components/ShopPicker.vue'
import HubImage from '@/components/HubImage.vue'

const router = useRouter()
const blogs = useBlogStore()
const title = ref(''),
  content = ref(''),
  shop = ref(null),
  keyword = ref(''),
  picker = ref(false)
const images = ref([]),
  input = ref(),
  busy = ref(''),
  error = ref(''),
  failed = ref(null)
const published = ref(false)
const dirty = computed(
  () =>
    !published.value &&
    !!(title.value || content.value || images.value.length || busy.value)
)
// 部分历史图片扩展名为 .jpg，内容实际是 WebP。预检文件头，最终仍由后端解码校验。
const supportedImage = async (file) => {
  const header = new Uint8Array(await file.slice(0, 8).arrayBuffer())
  const jpeg = [0xff, 0xd8, 0xff]
  const png = [0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]
  return [jpeg, png].some((signature) =>
    signature.every((byte, index) => header[index] === byte)
  )
}
const upload = async (file) => {
  if (!file || busy.value || images.value.length >= 9) return
  error.value = ''
  failed.value = null
  if (file.size > 5 * 1024 * 1024 || !file.size) {
    error.value = file.size ? '图片不能超过 5 MB' : '图片不能为空'
    return
  }
  busy.value = '正在上传…'
  try {
    if (!(await supportedImage(file))) {
      error.value = '图片的实际格式不是 JPEG 或 PNG，请转换格式后再上传'
      return
    }
    const body = new FormData()
    body.append('file', file)
    images.value.push(await uploadBlogImage(body))
  } catch (e) {
    failed.value = file
    error.value = e.message
  } finally {
    busy.value = ''
  }
}
const remove = async (index) => {
  if (busy.value) return
  busy.value = '正在移除…'
  error.value = ''
  try {
    await deleteBlogImage(images.value[index])
    images.value.splice(index, 1)
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = ''
  }
}
const selectFile = ({ target }) => {
  upload(target.files[0])
  target.value = ''
}
const selectShop = (selected) => {
  shop.value = selected
  picker.value = false
}
const publish = async () => {
  if (busy.value || published.value) return
  if (
    !images.value.length ||
    !shop.value ||
    !title.value.trim() ||
    !content.value.trim()
  ) {
    error.value = '请添加图片、标题和正文，并选择关联商户'
    return
  }
  busy.value = '正在发布…'
  error.value = ''
  try {
    const id = await createBlog({
      title: title.value.trim(),
      content: content.value.trim(),
      images: images.value.join(','),
      shopId: shop.value.id
    })
    // 已发布图片归笔记所有，离开页面时不再按草稿清理。
    published.value = true
    blogs.latestPublishedId = id
    ElMessage.success('发布成功')
    await router.replace(`/blogDetail/${id}`)
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = ''
  }
}
const warnClose = (e) => {
  if (dirty.value) {
    e.preventDefault()
    e.returnValue = true
  }
}
onMounted(() => window.addEventListener('beforeunload', warnClose))
onBeforeUnmount(() => window.removeEventListener('beforeunload', warnClose))
onBeforeRouteLeave(async (to) => {
  if (to.meta.authPage || !dirty.value) return true
  if (busy.value) return false
  const ok = await ElMessageBox.confirm(
    '离开后将丢弃当前内容并删除本次上传的图片。',
    '放弃笔记？',
    {
      confirmButtonText: '放弃笔记',
      cancelButtonText: '继续编辑'
    }
  ).then(
    () => true,
    () => false
  )
  if (!ok) return false
  // 删除成功后才从列表移除，失败时保留剩余图片，便于继续编辑或重试。
  for (let i = images.value.length - 1; i >= 0; i--) {
    await remove(i)
    if (error.value) return false
  }
  return true
})
</script>
<template>
  <section class="narrow">
    <PageTitle />
    <form class="panel stack" @submit.prevent="publish">
      <div class="between">
        <h2>探店照片</h2>
        <small>{{ images.length }} / 9</small>
      </div>
      <div class="photos">
        <div class="thumb" v-for="(path, i) in images" :key="path">
          <HubImage :path="path" :alt="`照片 ${i + 1}`" />
          <button
            type="button"
            :aria-label="`移除照片 ${i + 1}`"
            :disabled="!!busy"
            @click="remove(i)"
          >
            <Close />
          </button>
        </div>
        <input
          hidden
          type="file"
          ref="input"
          accept="image/jpeg,image/png"
          @change="selectFile"
        />
        <button
          type="button"
          class="add"
          :disabled="!!busy"
          v-if="images.length < 9"
          @click="input.click()"
        >
          <Camera />添加照片
        </button>
      </div>
      <small>首张作为封面 · JPG 或 PNG，每张最多 5 MB</small>
      <p v-if="error" role="alert" class="danger">
        {{ error }}
        <button
          v-if="failed"
          class="link"
          type="button"
          @click="upload(failed)"
        >
          重试上传
        </button>
      </p>
      <label
        >标题<input
          v-model="title"
          required
          maxlength="255"
          placeholder="给这次探店起个标题"
      /></label>
      <label
        >正文<textarea
          v-model="content"
          required
          maxlength="2048"
          rows="6"
          placeholder="分享招牌菜、环境或值得一试的体验"
        ></textarea>
      </label>
      <button type="button" class="between picker" @click="picker = true">
        <span class="row"><Location />{{ shop?.name || '选择关联商户' }}</span
        ><ArrowRight />
      </button>
      <button class="btn" :disabled="!!busy || published">
        {{ busy || '发布笔记' }}
      </button>
    </form>
    <el-dialog v-model="picker" title="选择商户" destroy-on-close>
      <ShopPicker
        :key="keyword"
        :initial="keyword"
        @search="keyword = $event"
        @pick="selectShop"
      />
    </el-dialog>
  </section>
</template>
<style scoped>
.photos {
  display: grid;
  gap: 10px;
  grid-template-columns: repeat(auto-fill, minmax(88px, 1fr));
}
.thumb,
.add {
  position: relative;
  aspect-ratio: 1;
  border-radius: 12px;
  overflow: hidden;
}
.thumb > :first-child {
  width: 100%;
  height: 100%;
}
.thumb button {
  position: absolute;
  right: 0;
  top: 0;
  color: white;
  background: #142727bb;
  border-bottom-left-radius: 16px;
}
.add {
  display: grid;
  align-content: center;
  justify-items: center;
  gap: 6px;
  color: var(--ch-primary);
  background: var(--ch-primary-soft);
  border: 1px dashed var(--ch-primary);
  font-size: 14px;
}
label {
  display: grid;
  gap: 6px;
}
.picker {
  color: var(--ch-primary);
  text-align: left;
}
</style>
