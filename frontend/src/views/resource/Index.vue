<script setup>
import ResourceEditor from './ResourceEditor.vue'
import { ref, onMounted, reactive } from 'vue'
import { Camera, School, ArrowRight, Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api, orgName, orgs, me } from '../../api'

const items = ref([])
const loading = ref(false)
const failed = ref(false)
const detail = ref(null)
const opening = ref(null)
const visible = ref(false)

const categories = ref([])
const filters = reactive({ name: '', type: '', categoryId: null, orgId: null })
const editor = ref(null)
let requestId = 0
let categoriesLoaded = false

const preparing = ref(false)

async function openEditor(item) {
  if (preparing.value) return
  preparing.value = true
  try {
    categories.value = await api('/resources/categories')
    editor.value?.open(item)
  } catch {
    // 分类加载失败时保留原列表，api 已显示错误。
  } finally {
    preparing.value = false
  }
}

function reset() {
  Object.assign(filters, { name: '', type: '', categoryId: null, orgId: null })
  return load()
}

async function saved(item) {
  if (filters.categoryId && filters.categoryId !== item.categoryId) filters.categoryId = null
  if (filters.orgId && filters.orgId !== item.orgId) filters.orgId = null
  if (filters.type && filters.type !== item.type) filters.type = ''
  if (!item.name.toLowerCase().includes(filters.name.trim().toLowerCase())) filters.name = ''
  await load()
}

const saving = ref(null)

async function changeStatus(item) {
  if (saving.value !== null) return
  const enabled = !item.enabled
  const action = enabled ? '上架' : '下架'
  const hint = enabled ? '上架后允许提交新预约。' : '下架后暂停新预约，已有预约保留。'
  try {
    await ElMessageBox.confirm(hint, action + '「' + item.name + '」', {
      confirmButtonText: '确认' + action, cancelButtonText: '取消', type: 'warning'
    })
  } catch {
    return
  }
  saving.value = item.id
  try {
    await api('/resources/' + item.id + '/enabled', 'PUT', { enabled })
    ElMessage.success(item.name + '已' + action)
  } catch {
    // api 已提示失败原因，重新读取服务端状态。
  } finally {
    await load()
    saving.value = null
  }
}

async function load() {
  const current = ++requestId
  const params = new URLSearchParams()
  if (filters.name.trim()) params.set('name', filters.name.trim())
  if (filters.type) params.set('type', filters.type)
  if (filters.categoryId) params.set('categoryId', filters.categoryId)
  if (filters.orgId) params.set('orgId', filters.orgId)

  loading.value = true
  failed.value = false
  try {
    if (!categoriesLoaded) {
      categories.value = await api('/resources/categories')
      categoriesLoaded = true
    }
    const rows = await api('/resources' + (params.size ? '?' + params : ''))
    // 连续切换条件时，仅最后一次查询可以更新列表。
    if (current === requestId) items.value = rows
  } catch {
    if (current === requestId) failed.value = true
  } finally {
    if (current === requestId) loading.value = false
  }
}

async function showDetail(id) {
  if (opening.value !== null) return
  opening.value = id
  try {
    detail.value = await api('/resources/' + id)
    visible.value = true
  } catch {
    // api 已显示错误原因，重新获取列表，避免继续展示已失效的条目。
    await load()
  } finally {
    opening.value = null
  }
}
onMounted(load)
</script>

<template>
  <div class="catalog-heading">
    <h2>教学资源</h2>
    <template v-if="me?.role==='RESOURCE'">
      <el-button type="primary" :disabled="loading || failed || preparing || saving!==null" @click="openEditor()">新增资源</el-button>
      <ResourceEditor ref="editor" :categories="categories" @saved="saved" @category="categories.push($event)"/>
    </template>
  </div>
  <form class="catalog-tools" @submit.prevent="load">
    <el-input v-model="filters.name" :prefix-icon="Search" clearable placeholder="搜索资源名称"
      aria-label="资源名称" maxlength="100" @clear="load"/>
    <el-select v-model="filters.type" clearable placeholder="全部类型" aria-label="按类型筛选" @change="load">
      <el-option label="设备" value="EQUIPMENT"/>
      <el-option label="场地" value="VENUE"/>
    </el-select>
    <el-select v-model="filters.categoryId" clearable placeholder="全部分类" aria-label="按分类筛选" @change="load">
      <el-option v-for="cat in categories" :key="cat.id" :label="cat.name" :value="cat.id"/>
    </el-select>
    <el-select v-model="filters.orgId" clearable filterable placeholder="全部单位" aria-label="按单位筛选" @change="load">
      <el-option v-for="org in orgs" :key="org.id" :label="org.name" :value="org.id"/>
    </el-select>
    <div class="actions">
      <el-button native-type="submit" type="primary">查询</el-button>
      <el-button @click="reset">重置</el-button>
    </div>
  </form>
  <div class="count" role="status">{{loading ? '正在查询…' : failed ? '查询失败' : '共 ' + items.length + ' 条资源'}}</div>
  <div v-loading="loading" class="catalog">
    <el-result v-if="failed" icon="warning" title="资源列表加载失败">
      <template #extra><el-button @click="load">重新加载</el-button></template>
    </el-result>
    <el-empty v-else-if="!loading && !items.length" description="暂无符合条件的资源"/>
    <div v-else class="tiles">
      <article v-for="item in items" :key="item.id" class="panel">
        <div class="tools">
          <el-icon :size="24" color="#087a74"><Camera v-if="item.type==='EQUIPMENT'"/><School v-else/></el-icon>
          <el-tag :type="item.enabled ? 'success' : 'info'">{{item.enabled ? '已上架' : '暂停预约'}}</el-tag>
        </div>
        <small>{{item.categoryName}}</small>
        <h3>{{item.name}}</h3>
        <p>{{orgName(item.orgId)}}</p>
        <div class="summary">
          <span v-if="item.type==='EQUIPMENT'">设备总量 {{item.totalStock}} 台</span>
          <span v-else>场地容量 {{item.capacity}} 人</span>
          <el-button link type="primary" :loading="opening===item.id" :disabled="saving!==null" @click="showDetail(item.id)">
            查看详情<el-icon><ArrowRight/></el-icon>
          </el-button>
        </div>
        <el-button v-if="me?.role==='RESOURCE' && me.orgId===item.orgId"
          class="manage" plain :type="item.enabled ? 'warning' : 'primary'"
          :loading="saving===item.id" :disabled="preparing || saving!==null || opening!==null"
          @click="changeStatus(item)">{{item.enabled ? '下架' : '上架'}}</el-button>
        <el-button v-if="me?.role==='RESOURCE' && me.orgId===item.orgId" class="edit"
          :disabled="preparing || saving!==null || opening!==null" @click="openEditor(item)">编辑</el-button>
      </article>
    </div>
  </div>
  <el-dialog v-model="visible" title="资源详情" width="min(92vw, 480px)">
    <template v-if="detail">
      <h3>{{detail.name}}</h3>
      <el-descriptions :column="1" border>
        <el-descriptions-item label="资源编号">{{detail.id}}</el-descriptions-item>
        <el-descriptions-item label="资源分类">{{detail.categoryName}}</el-descriptions-item>
        <el-descriptions-item label="所属单位">{{orgName(detail.orgId)}}</el-descriptions-item>
        <el-descriptions-item v-if="detail.type==='EQUIPMENT'" label="设备总量">{{detail.totalStock}} 台</el-descriptions-item>
        <template v-else>
          <el-descriptions-item label="场地容量">{{detail.capacity}} 人</el-descriptions-item>
          <el-descriptions-item label="开放时间">{{detail.openTime.slice(0,5)}} – {{detail.closeTime.slice(0,5)}}</el-descriptions-item>
        </template>
      </el-descriptions>
      <p>{{!detail.enabled ? '暂停预约，已有预约保留。' : detail.type==='EQUIPMENT' ? '设备总量包含已借出的设备，实际可借数量以预约时段为准。' : '场地按时段整间预约，使用人数不得超过容量。'}}</p>
    </template>
  </el-dialog>
</template>

<style scoped>
.catalog-heading{display:flex;justify-content:space-between;align-items:center;margin-bottom:22px}
.catalog-heading h2{margin:0}
.catalog-tools{display:grid;grid-template-columns:1.5fr 1fr 1fr 1.4fr auto;gap:12px}
.catalog-tools>*{min-width:0}
.count{margin:16px 0;color:#576f7d;font-size:14px}
@media(max-width:1100px){
  .catalog-tools{grid-template-columns:1fr 1fr}
  .catalog-tools .el-input,.catalog-tools>:nth-child(4),.actions{grid-column:1/-1}
  .actions{display:flex;justify-content:flex-end}
}
@media(max-width:520px){


  .actions>.el-button{flex:1}
}
.edit.el-button{margin:8px 0 0}
.manage{margin-top:16px}.catalog{min-height:180px}
article{display:flex;flex-direction:column;overflow-wrap:anywhere}
small,p{color:#647888}
h3{margin:8px 0 12px;color:#183449}
p{font-size:14px;line-height:1.7}
article p{margin:0 0 24px}
.summary{display:flex;align-items:center;justify-content:space-between;gap:10px;flex-wrap:wrap;margin-top:auto;border-top:1px solid #e1eaee;padding-top:16px;font-size:14px}
</style>
