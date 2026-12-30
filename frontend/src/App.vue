<script setup>
import { ref, onMounted, computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { HomeFilled, Collection, Calendar, Tickets, User, OfficeBuilding, SwitchButton, Avatar } from '@element-plus/icons-vue'
import { api, me, refresh, clearLogin, roles } from './api'
import Login from './views/user/Login.vue'

const ready = ref(false)
const route = useRoute()
const router = useRouter()
const links = computed(() => [
  ['/', '工作台', HomeFilled], ['/resources','教学资源',Collection], ['/bookings','预约管理',Calendar],
  ...(me.value?.role === 'ADMIN' || me.value?.role === 'APPROVER' ? [['/usages','使用管理',Tickets]] : []),
  ...(me.value?.role === 'ADMIN' ? [['/users','用户管理',User],['/orgs','组织管理',OfficeBuilding]] : []),
  ['/profile','个人中心',Avatar]
])
onMounted(async () => {
  try { if (sessionStorage.token) await refresh() }
  finally { ready.value = true }
})
async function logout() {
  try { await api('/auth/logout','POST') }
  finally { clearLogin(); router.replace('/') }
}
</script>

<template>
  <template v-if="ready">
    <Login v-if="!me" />
    <div v-else class="shell">
      <aside>
        <div class="brand"><i>E</i> EduShare</div>
        <nav>
          <router-link v-for="[path,title,icon] in links" :key="path" :to="path">
            <el-icon><component :is="icon"/></el-icon>{{title}}
          </router-link>
        </nav>
        <button class="out" @click="logout"><el-icon><SwitchButton/></el-icon>退出登录</button>
      </aside>
      <main>
        <header><span>高校教学资源共享与预约管理平台</span>
          <router-link to="/profile">{{ me.name }}　<el-tag>{{roles[me.role]}}</el-tag></router-link>
        </header>
        <section>
          <router-view v-if="links.some(item => item[0] === route.path)" :key="route.path"/>
          <el-result v-else title="无访问权限"><template #extra><router-link to="/">返回工作台</router-link></template></el-result>
        </section>
      </main>
    </div>
  </template>
</template>
