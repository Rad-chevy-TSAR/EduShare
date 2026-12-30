<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api, roles, orgs, orgName, me, clearLogin } from '../../api'

const isUser = useRoute().path === '/users'
const path = isUser ? '/users' : '/orgs'
const title = isUser ? '用户' : '组织'
const users = ref([])
const query = ref('')
const form = ref({})
const visible = ref(false)
const busy = ref(false)
const rows = computed(() => (isUser ? users.value : orgs.value).filter(row =>
  [row.name,row.username,roles[row.role],orgName(row.orgId || row.parentId)].join(' ').toLowerCase().includes(query.value.trim().toLowerCase())
))

async function load() {
  orgs.value = await api('/orgs')
  if (isUser) users.value = await api('/users')
}
onMounted(load)
function edit(row) {
  form.value = row ? {...row} : {name:'', username:'', role:'USER', enabled:true, parentId:null}
  visible.value = true
}
async function save() {
  if (busy.value) return
  busy.value = true
  try {
    const item = form.value
    const body = isUser ? {username:item.username, name:item.name, orgId:item.orgId,
      role:item.role, enabled:item.enabled, password:item.password} : {name:item.name, parentId:item.parentId}
    const data = await api(path + (item.id ? '/' + item.id : ''),item.id ? 'PUT':'POST',body)
    visible.value = false
    if (isUser && item.id === me.value.id) {
      if (item.orgId !== me.value.orgId) {
        clearLogin()
        return ElMessage.success('所属组织已更改，请重新登录')
      }
      me.value = data
    }
    ElMessage.success('保存成功')
    await load()
  } finally { busy.value = false }
}
async function remove(row) {
  if (!await ElMessageBox.confirm('确认删除组织「' + row.name + '」？','删除组织',{type:'warning'}).catch(()=>false)) return
  await api('/orgs/'+row.id,'DELETE')
  await load()
}
</script>

<template>
  <h2>{{title}}管理</h2>
  <div class="panel">
    <div class="tools">
      <el-input v-model="query" clearable :placeholder="isUser ? '搜索姓名、账号、角色或组织' : '搜索组织名称'"/>
      <el-button type="primary" @click="edit()">新增{{title}}</el-button>
    </div>
    <el-table :data="rows" row-key="id" empty-text="没有符合条件的记录">
      <el-table-column prop="name" :label="isUser?'姓名':'组织名称'" min-width="150"/>
      <template v-if="isUser">
        <el-table-column prop="username" label="账号" min-width="120"/>
        <el-table-column label="角色" min-width="120"><template #default="{row}">{{roles[row.role]}}</template></el-table-column>
        <el-table-column label="所属组织" min-width="170"><template #default="{row}">{{orgName(row.orgId)}}</template></el-table-column>
        <el-table-column label="状态"><template #default="{row}"><el-tag :type="row.enabled?'success':'info'">{{row.enabled?'启用':'禁用'}}</el-tag></template></el-table-column>
      </template>
      <template v-else>
        <el-table-column label="类型"><template #default="{row}">{{row.parentId?'单位':'学院'}}</template></el-table-column>
        <el-table-column label="上级学院" min-width="140"><template #default="{row}">{{orgName(row.parentId)}}</template></el-table-column>
      </template>
      <el-table-column label="操作" fixed="right" width="120">
        <template #default="{row}">
          <el-button type="primary" link @click="edit(row)">编辑</el-button>
          <el-button v-if="!isUser" link type="danger" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
  </div>

  <el-dialog v-model="visible" :title="(form.id?'编辑':'新增')+title" width="min(92vw,450px)" destroy-on-close>
    <el-form label-position="top" @submit.prevent="save">
      <el-form-item :label="isUser?'姓名':'组织名称'"><el-input v-model="form.name" maxlength="50" required/></el-form-item>
      <template v-if="isUser">
        <el-form-item label="账号"><el-input v-model="form.username" :disabled="!!form.id" required/></el-form-item>
        <el-form-item v-if="!form.id" label="初始密码"><el-input v-model="form.password" type="password" show-password required placeholder="至少 8 个字符"/></el-form-item>
        <el-form-item label="所属组织"><el-select v-model="form.orgId"><el-option v-for="o in orgs" :key="o.id" :value="o.id" :label="o.name"/></el-select></el-form-item>
        <el-form-item label="角色"><el-select v-model="form.role"><el-option v-for="(name,key) in roles" :key="key" :value="key" :label="name"/></el-select></el-form-item>
        <el-form-item label="启用账号"><el-switch v-model="form.enabled"/></el-form-item>
      </template>
      <el-form-item v-else-if="!form.id" label="上级学院">
        <el-select v-model="form.parentId" clearable placeholder="留空则创建学院">
          <el-option v-for="o in orgs.filter(o=>!o.parentId)" :key="o.id" :value="o.id" :label="o.name"/>
        </el-select>
      </el-form-item>
      <el-button @click="visible=false">取消</el-button>
      <el-button type="primary" native-type="submit" :loading="busy">保存</el-button>
    </el-form>
  </el-dialog>
</template>
