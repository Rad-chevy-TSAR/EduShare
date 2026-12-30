<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { api, refresh } from '../../api'
const router = useRouter()
const username = ref('')
const password = ref('')
const busy = ref(false)
async function login() {
  if (busy.value) return
  busy.value = true
  try {
    const data = await api('/auth/login','POST',{username:username.value.trim(),password:password.value})
    sessionStorage.token = data.token
    await router.replace('/')
    await refresh()
  } finally { busy.value = false }
}
</script>

<template>
  <div class="login">
    <div class="campus">
      <div class="brand"><i>E</i> EduShare</div>
      <h1>高校教学资源<br>共享与预约管理平台</h1>
      <svg viewBox="0 0 640 290" aria-hidden="true">
        <defs><pattern id="windows" width="33" height="42" patternUnits="userSpaceOnUse">
          <path d="M3 36V10h17v26Z" fill="#73c6ba"/></pattern></defs>
        <circle cx="460" cy="96" r="75" fill="#ffe1a0"/>
        <path fill="#419b99" d="M0 170L135 108 300 180 470 140 640 86V290H0"/>
        <path fill="#e3f4e9" d="M50 290V165H580V290"/>
        <path fill="url(#windows)" d="M68 290V172H564V290"/>
        <path fill="#fff6dc" d="M206 290V133L320 67 434 133V290"/>
        <path fill="#176266" d="M190 140L320 60 450 140H422L320 80 218 140ZM230 154H410V164H230ZM250 290V180H272V290M310 290V180H332V290M370 290V180H392V290"/>
        <path stroke="#fff6dc" stroke-width="3" d="M320 63V8"/><path fill="#ffb483" d="M321 8l47 10-47 10"/>
      </svg>
    </div>
    <form @submit.prevent="login"><h2>账号登录</h2>
      <label>账号<el-input v-model="username" size="large" autocomplete="username" required placeholder="请输入账号"/></label>
      <label>密码<el-input v-model="password" type="password" show-password size="large" autocomplete="current-password" required placeholder="请输入密码"/></label>
      <el-button native-type="submit" size="large" type="primary" :loading="busy">登录</el-button>
    </form>
  </div>
</template>
