<script setup>
import { ref, onBeforeUnmount } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { userLogin, userGetCode } from '@/api/user'
import { useUserStore } from '@/stores'
import PageTitle from '@/components/PageTitle.vue'
const route = useRoute(),
  router = useRouter(),
  store = useUserStore()
const phone = ref(''),
  code = ref(''),
  accepted = ref(false)
const passwordMode = ref(false)
const notice = ref('')
const switchMode = (password) => {
  passwordMode.value = password
  error.value = ''
}
const sending = ref(false),
  submitting = ref(false),
  seconds = ref(0),
  error = ref('')
let timer,
  disposed = false
onBeforeUnmount(() => {
  disposed = true
  clearInterval(timer)
})
const send = async () => {
  if (sending.value || seconds.value) return
  if (!/^1[3-9]\d{9}$/.test(phone.value)) {
    error.value = '请输入正确的 11 位手机号'
    return
  }
  error.value = ''
  sending.value = true
  try {
    await userGetCode(phone.value)
    if (disposed) return
    seconds.value = 60
    timer = setInterval(() => {
      if (--seconds.value === 0) clearInterval(timer)
    }, 1000)
    ElMessage.success('验证码已发送至本地模拟收件箱')
  } catch (e) {
    error.value = e.message
  } finally {
    sending.value = false
  }
}
const login = async () => {
  // 密码入口只展示界面，不向验证码接口发送密码。
  if (passwordMode.value || submitting.value) return
  error.value = ''
  submitting.value = true
  try {
    const token = await userLogin({ phone: phone.value, code: code.value })
    if (disposed) return
    if (!token) throw new Error('登录失败，请重试')
    const target = route.query.redirect
    const safe =
      typeof target === 'string' &&
      /^\/(?![\\/])/.test(target) &&
      router.resolve(target).matched.length &&
      !router.resolve(target).meta.authPage
    store.token = token
    await router.replace(safe ? target : '/index')
  } catch (e) {
    error.value = e.message
  } finally {
    submitting.value = false
  }
}
</script>
<template>
  <div class="auth">
    <PageTitle>登录与注册</PageTitle>
    <form class="panel stack" @submit.prevent="login">
      <div class="row brand">
        <img src="/cityhub.svg" width="42" height="42" alt="" />CityHub
      </div>
      <div>
        <h1>{{ passwordMode ? '密码登录' : '手机号登录' }}</h1>
        <p class="muted" v-if="!passwordMode">
          未注册的手机号验证后会自动创建账号
        </p>
        <p class="muted" v-else>密码登录暂未开放，请使用验证码登录。</p>
      </div>
      <div class="chips" aria-label="登录方式">
        <button
          type="button"
          :aria-pressed="!passwordMode"
          :disabled="submitting"
          @click="switchMode(false)"
        >
          验证码登录
        </button>
        <button
          type="button"
          :aria-pressed="passwordMode"
          :disabled="submitting"
          @click="switchMode(true)"
        >
          密码登录
        </button>
      </div>
      <label
        >手机号<input
          v-model.trim="phone"
          type="tel"
          inputmode="numeric"
          placeholder="请输入手机号"
          required
          maxlength="11"
          pattern="1[3-9][0-9]{9}"
          autocomplete="tel"
      /></label>
      <template v-if="passwordMode">
        <label
          >密码<input
            type="password"
            disabled
            autocomplete="off"
            placeholder="暂未开放密码登录"
        /></label>
        <button class="link forgot" type="button" @click="notice = '忘记密码'">
          忘记密码
        </button>
      </template>
      <template v-else>
        <label for="code">验证码</label>
        <div class="row code">
          <input
            v-model.trim="code"
            id="code"
            inputmode="numeric"
            required
            pattern="[0-9]{6}"
            maxlength="6"
            autocomplete="one-time-code"
            placeholder="6 位验证码"
          />
          <button
            type="button"
            class="btn soft"
            :disabled="sending || seconds > 0 || submitting"
            @click="send"
          >
            {{
              seconds
                ? `${seconds} 秒后重发`
                : sending
                  ? '发送中…'
                  : '获取验证码'
            }}
          </button>
        </div>
        <p class="muted">请在本地模拟短信收件箱查看验证码，2 分钟内有效。</p>
      </template>
      <label class="row muted"
        ><input
          type="checkbox"
          v-model="accepted"
          required
        />我同意使用手机号在本地演示环境创建或登录账号</label
      >
      <div class="row agreements">
        <button type="button" class="link" @click="notice = '用户服务协议'">
          《用户服务协议》
        </button>
        <button type="button" class="link" @click="notice = '隐私政策'">
          《隐私政策》
        </button>
      </div>
      <p v-if="error" class="danger" role="alert">{{ error }}</p>
      <button class="btn" :disabled="passwordMode || submitting || sending">
        {{
          passwordMode ? '密码登录暂未开放' : submitting ? '登录中…' : '登录'
        }}
      </button>
    </form>
    <el-dialog :model-value="!!notice" :title="notice" @close="notice = ''">
      <p v-if="notice === '忘记密码'">
        密码找回暂未开放，可使用手机号和验证码登录。
      </p>
      <p v-else>
        CityHub-Life 为本地演示项目，暂未提供正式的《{{ notice }}》。
      </p>
      <template #footer>
        <button class="btn" type="button" @click="notice = ''">知道了</button>
      </template>
    </el-dialog>
  </div>
</template>
<style scoped>
.auth {
  max-width: 460px;
  margin: clamp(16px, 10vh, 100px) auto;
}
.brand {
  font-size: 28px;
  font-weight: 800;
  color: var(--ch-primary);
  letter-spacing: -1px;
  margin-bottom: 12px;
}
h1 {
  margin-bottom: 6px;
}
label input[type='tel'],
label input[type='password'] {
  margin-top: 6px;
}
.forgot {
  justify-self: end;
}
.agreements {
  flex-wrap: wrap;
  margin-top: -12px;
}
label.row {
  min-height: 44px;
  cursor: pointer;
}
input[type='checkbox'] {
  width: 18px;
  height: 18px;
  flex: none;
  accent-color: var(--ch-primary);
}
.code {
  margin-top: -10px;
}
</style>
