<template>
  <section class="page">
    <div class="account-hero">
      <p class="kicker"><span class="kicker-dot"></span>CUSTOMER PORTAL</p>
      <h1 class="page-title">客户<span class="grad-text">登录与注册</span></h1>
      <p class="page-desc">演示终端应用的账户类型准入：只有该应用配置过的账户类型才能登录。</p>
    </div>

    <div class="section-shell">
      <div class="account-card">
        <div class="account-tabs">
          <button type="button" class="account-tab" :class="{ active: mode === 'login' }" @click="switchMode('login')">
            登录
          </button>
          <button
            type="button"
            class="account-tab"
            :class="{ active: mode === 'register' }"
            @click="switchMode('register')"
          >
            注册
          </button>
        </div>

        <form class="account-form" @submit.prevent="submit">
          <label class="account-field">
            <span class="account-label">用户名</span>
            <input
              v-model.trim="form.username"
              class="account-input"
              autocomplete="username"
              placeholder="请输入用户名"
            />
          </label>
          <label class="account-field">
            <span class="account-label">密码</span>
            <input
              v-model="form.password"
              class="account-input"
              type="password"
              autocomplete="current-password"
              placeholder="至少 6 位"
            />
          </label>
          <template v-if="mode === 'register'">
            <label class="account-field">
              <span class="account-label">昵称</span>
              <input v-model.trim="form.nickname" class="account-input" placeholder="选填" />
            </label>
            <label class="account-field">
              <span class="account-label">验证码</span>
              <input v-model.trim="form.captcha" class="account-input" placeholder="演示环境固定为 123456" />
            </label>
          </template>

          <p v-if="errorMessage" class="account-error">{{ errorMessage }}</p>

          <button type="submit" class="account-submit" :disabled="submitting">
            {{ submitting ? '处理中…' : mode === 'login' ? '登录' : '注册并登录' }}
          </button>
        </form>

        <p class="account-hint">
          应用编码 <code>{{ appCode }}</code> · 允许的账户类型 <code>CUSTOMER_USER</code>
        </p>

        <div v-if="session" class="account-session">
          <p class="account-session-title">已登录</p>
          <dl>
            <div>
              <dt>昵称</dt>
              <dd>{{ session.nickname || session.userId }}</dd>
            </div>
            <div>
              <dt>账户类型</dt>
              <dd>{{ session.actorType }}</dd>
            </div>
            <div>
              <dt>应用</dt>
              <dd>{{ session.appCode }}</dd>
            </div>
            <div>
              <dt>机构 / 成员</dt>
              <dd>{{ session.tenantId || '无' }} / {{ session.memberId || '无' }}</dd>
            </div>
          </dl>
          <p class="account-token">token：{{ tokenPreview }}</p>
          <button type="button" class="account-signout" @click="signOut">退出</button>
        </div>
      </div>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue';
import {
  ApiError,
  CUSTOMER_APP_CODE,
  DEMO_CAPTCHA,
  clearSession,
  loadSession,
  loginCustomer,
  registerCustomer,
  saveSession,
  type CustomerSession,
} from './customerAuth';

type Mode = 'login' | 'register';

const mode = ref<Mode>('login');
const submitting = ref(false);
const errorMessage = ref('');
const session = ref<CustomerSession | null>(loadSession());
const form = reactive({ username: '', password: '', nickname: '', captcha: DEMO_CAPTCHA });
const appCode = CUSTOMER_APP_CODE;

const tokenPreview = computed(() => {
  const token = session.value?.accessToken || '';
  return token.length > 32 ? `${token.slice(0, 24)}…${token.slice(-8)}` : token;
});

function switchMode(next: Mode) {
  mode.value = next;
  errorMessage.value = '';
}

async function submit() {
  errorMessage.value = '';
  if (!form.username || !form.password) {
    errorMessage.value = '请填写用户名与密码';
    return;
  }
  submitting.value = true;
  try {
    const result =
      mode.value === 'login'
        ? await loginCustomer({ username: form.username, password: form.password })
        : await registerCustomer({
            username: form.username,
            password: form.password,
            nickname: form.nickname,
            captcha: form.captcha,
          });
    session.value = result;
    saveSession(result);
    form.password = '';
  } catch (error) {
    errorMessage.value = error instanceof ApiError ? `${error.message}（${error.code}）` : '网络异常，请确认后端已启动';
  } finally {
    submitting.value = false;
  }
}

function signOut() {
  clearSession();
  session.value = null;
}
</script>

<style scoped>
.account-hero {
  max-width: 960px;
  margin: 0 auto;
  padding: 72px 24px 24px;
  text-align: center;
}

.account-card {
  max-width: 460px;
  margin: 0 auto 96px;
  padding: 28px;
  border-radius: 18px;
  border: 1px solid rgba(255, 255, 255, 0.08);
  background: rgba(255, 255, 255, 0.03);
}

.account-tabs {
  display: flex;
  gap: 8px;
  margin-bottom: 20px;
}

.account-tab {
  flex: 1;
  padding: 10px 0;
  border-radius: 10px;
  border: 1px solid rgba(255, 255, 255, 0.1);
  background: transparent;
  color: inherit;
  cursor: pointer;
}

.account-tab.active {
  border-color: rgba(0, 212, 255, 0.6);
  background: rgba(0, 212, 255, 0.12);
}

.account-form {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.account-field {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.account-label {
  font-size: 13px;
  opacity: 0.75;
}

.account-input {
  padding: 10px 12px;
  border-radius: 10px;
  border: 1px solid rgba(255, 255, 255, 0.12);
  background: rgba(0, 0, 0, 0.25);
  color: inherit;
  outline: none;
}

.account-input:focus {
  border-color: rgba(0, 212, 255, 0.6);
}

.account-submit {
  margin-top: 6px;
  padding: 11px 0;
  border: none;
  border-radius: 10px;
  cursor: pointer;
  font-weight: 600;
  color: #04121c;
  background: linear-gradient(135deg, #00d4ff, #7b61ff);
}

.account-submit:disabled {
  opacity: 0.6;
  cursor: default;
}

.account-error {
  margin: 0;
  font-size: 13px;
  color: #ff8a8a;
}

.account-hint {
  margin: 18px 0 0;
  font-size: 12px;
  opacity: 0.6;
  text-align: center;
}

.account-hint code {
  color: #9adcff;
}

.account-session {
  margin-top: 20px;
  padding-top: 16px;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
  font-size: 13px;
}

.account-session-title {
  margin: 0 0 10px;
  font-weight: 600;
}

.account-session dl {
  margin: 0;
  display: grid;
  gap: 6px;
}

.account-session dl div {
  display: flex;
  justify-content: space-between;
  gap: 12px;
}

.account-session dt {
  opacity: 0.6;
}

.account-session dd {
  margin: 0;
  text-align: right;
  word-break: break-all;
}

.account-token {
  margin: 12px 0 0;
  font-size: 12px;
  opacity: 0.55;
  word-break: break-all;
}

.account-signout {
  margin-top: 14px;
  padding: 8px 14px;
  border-radius: 10px;
  border: 1px solid rgba(255, 255, 255, 0.16);
  background: transparent;
  color: inherit;
  cursor: pointer;
}
</style>
