<script setup>
import { reactive } from 'vue'
import { api, me, roles, orgName, clearLogin } from '../../api'
import { ElMessage } from 'element-plus'
const form = reactive({oldPassword:'',newPassword:''})
async function change() {
  await api('/users/me/password','PUT',form)
  clearLogin()
  ElMessage.success('密码已更新，请重新登录')
}
</script>
<template>
  <h2>个人中心</h2>
  <div class="panel">
    <el-descriptions title="账号信息" :column="1" border>
      <el-descriptions-item label="账号">{{me.username}}</el-descriptions-item>
      <el-descriptions-item label="姓名">{{me.name}}</el-descriptions-item>
      <el-descriptions-item label="所属组织">{{orgName(me.orgId)}}</el-descriptions-item>
      <el-descriptions-item label="角色">{{roles[me.role]}}</el-descriptions-item>
    </el-descriptions>
    <form @submit.prevent="change"><h3>修改密码</h3>
      <label>原密码<el-input type="password" required show-password v-model="form.oldPassword" autocomplete="current-password"/></label>
      <label>新密码<el-input type="password" required show-password v-model="form.newPassword" autocomplete="new-password" placeholder="至少 8 个字符"/></label>
      <el-button native-type="submit" type="primary">保存并重新登录</el-button>
    </form>
  </div>
</template>
