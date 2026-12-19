<script setup>
import { ref, onBeforeUnmount } from 'vue'
import { ArrowRight, Medal, Coin } from '@element-plus/icons-vue'
import { getUser, getUserInfo } from '@/api/user'
import { useResource } from '@/composables/useList'
import HubImage from '@/components/HubImage.vue'
import ListState from '@/components/ListState.vue'
import PageTitle from '@/components/PageTitle.vue'
const {
  data: user,
  error,
  loading,
  load
} = useResource(async () => {
  const me = await getUser()
  return { ...me, ...(await getUserInfo(me.id)) }
})
const editing = ref(false)
const details = ref('')
const draft = ref({})
const portrait = ref('')
const imageError = ref('')
const today = new Date().toLocaleDateString('sv-SE')

// 资料接口只支持查询。编辑仅作用于本次预览，不写入登录用户或持久化存储。
const reset = () => {
  if (portrait.value) URL.revokeObjectURL(portrait.value)
  portrait.value = ''
  imageError.value = ''
  draft.value = { ...user.value, gender: user.value.gender ?? '' }
}
const choosePhoto = ({ target }) => {
  const file = target.files[0]
  target.value = ''
  if (!file) return
  if (
    !['image/jpeg', 'image/png'].includes(file.type) ||
    file.size > 5 * 1024 * 1024
  ) {
    imageError.value = '请使用不超过 5 MB 的 JPG 或 PNG 图片'
    return
  }
  imageError.value = ''
  if (portrait.value) URL.revokeObjectURL(portrait.value)
  portrait.value = URL.createObjectURL(file)
}
onBeforeUnmount(() => {
  if (portrait.value) URL.revokeObjectURL(portrait.value)
})
</script>
<template>
  <section class="narrow">
    <PageTitle>
      <template #action>
        <button v-if="user" class="link" @click="editing = true">
          编辑资料
        </button>
      </template>
    </PageTitle>
    <ListState
      v-if="!user"
      v-bind="{ error, loading }"
      finished
      empty
      @more="load"
    />
    <div v-else class="stack">
      <dl class="panel">
        <div class="between">
          <dt>头像</dt>
          <dd><HubImage :path="user.icon" class="avatar" kind="avatar" /></dd>
        </div>
        <div
          class="between"
          v-for="(value, key) in {
            昵称: user.nickName,
            个人介绍: user.introduce,
            性别: user.gender == null ? null : user.gender ? '女' : '男',
            城市: user.city,
            生日: user.birthday
          }"
          :key="key"
        >
          <dt>{{ key }}</dt>
          <dd>{{ value == null || value === '' ? '未填写' : value }}</dd>
        </div>
      </dl>
      <section class="panel">
        <button class="between entry" @click="details = '我的积分'">
          <span class="row"><Coin />我的积分 {{ user.credits ?? 0 }}</span>
          <span class="row link">查看积分<ArrowRight /></span>
        </button>
        <button class="between entry" @click="details = '会员权益'">
          <span class="row"
            ><Medal />会员等级
            {{ user.level > 0 ? `Lv.${user.level}` : '未开通' }}</span
          >
          <span class="row link">VIP 特权<ArrowRight /></span>
        </button>
      </section>
      <el-dialog
        v-model="editing"
        title="编辑资料"
        @open="reset"
        @closed="reset"
        append-to-body
      >
        <div class="stack">
          <p class="muted">仅预览本次修改，关闭后恢复原资料。</p>
          <div class="row">
            <img
              v-if="portrait"
              class="avatar"
              :src="portrait"
              alt="新头像预览"
            />
            <HubImage v-else :path="user.icon" class="avatar" kind="avatar" />
            <label class="row link upload"
              >更换头像<input
                type="file"
                accept="image/jpeg,image/png"
                @change="choosePhoto"
            /></label>
          </div>
          <p v-if="imageError" class="danger" role="alert">{{ imageError }}</p>
          <label>昵称<input v-model="draft.nickName" maxlength="32" /></label>
          <label
            >个人介绍<textarea
              v-model="draft.introduce"
              rows="2"
              maxlength="128"
              placeholder="介绍一下自己"
            ></textarea>
          </label>
          <label
            >性别<select v-model="draft.gender">
              <option value="">未填写</option>
              <option :value="false">男</option>
              <option :value="true">女</option>
            </select></label
          >
          <label>城市<input v-model="draft.city" maxlength="32" /></label>
          <label
            >生日<input v-model="draft.birthday" type="date" :max="today"
          /></label>
          <div class="between">
            <button class="btn soft" @click="editing = false">取消</button>
            <button class="btn" disabled>保存暂未开放</button>
          </div>
        </div>
      </el-dialog>
      <el-dialog
        :model-value="!!details"
        :title="details"
        append-to-body
        @close="details = ''"
      >
        <div class="stack" v-if="details === '我的积分'">
          <h2>当前积分 {{ user.credits ?? 0 }}</h2>
          <p class="muted">积分明细与兑换功能暂未开放。</p>
        </div>
        <div class="stack" v-else>
          <h2>成为 VIP，尊享会员特权</h2>
          <p>当前等级：{{ user.level > 0 ? `Lv.${user.level}` : '未开通' }}</p>
          <p class="muted">部分活动可限定参与的会员等级，请以活动要求为准。</p>
          <button class="btn" disabled>会员开通暂未开放</button>
        </div>
      </el-dialog>
    </div>
  </section>
</template>
<style scoped>
.avatar {
  height: 60px;
  width: 60px;
  border-radius: 50%;
}
dt {
  flex: none;
  color: var(--ch-muted);
}
dd {
  text-align: right;
}
dl div {
  padding: 14px 0;
}
dl div + div {
  border-top: 1px solid var(--ch-divider);
}
.entry {
  width: 100%;
  padding-block: 10px;
  text-align: left;
  flex-wrap: wrap;
}
.entry + .entry {
  border-top: 1px solid var(--ch-divider);
}
.entry svg {
  color: var(--ch-primary);
}
.upload {
  position: relative;
  min-height: 44px;
  cursor: pointer;
  overflow: hidden;
}
.upload input {
  position: absolute;
  inset: 0;
  opacity: 0;
  cursor: pointer;
}
.upload:focus-within {
  outline: 2px solid var(--ch-primary);
}
</style>
