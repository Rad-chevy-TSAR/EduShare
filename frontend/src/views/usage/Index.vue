<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { api, me, orgName } from '../../api'
import UsageStats from './UsageStats.vue'

const admin = me.value.role === 'ADMIN'
const busy = ref(false)
const failed = ref(false)
const stats = ref(null)
const orders = ref([])
const filter = ref('OPEN')
const keyword = ref('')
const now = ref(Date.now())
const timer = setInterval(() => { now.value = Date.now() }, 1000)
onUnmounted(() => clearInterval(timer))
const labels = { APPROVED:'待办理', IN_USE:'使用中', COMPLETED:'已完成' }
const time = value => value ? value.replace('T',' ').slice(0,19) : '—'
const instant = value => Date.parse(value + '+08:00')
function overdue(row) {
  if (!row.actualStartTime) return false
  return row.actualEndTime ? row.actualEndTime > row.endTime : now.value > instant(row.endTime)
}
const rows = computed(() => orders.value.filter(row => {
  if (!labels[row.status]) return false
  if (keyword.value && !row.resourceName.includes(keyword.value) && !String(row.id).includes(keyword.value)) return false
  if (filter.value === 'OPEN') return row.status !== 'COMPLETED'
  if (filter.value === 'LATE') return overdue(row)
  return filter.value === row.status
}))
function action(row) {
  const start = row.status === 'APPROVED'
  if (row.type === 'VENUE') return start ? '签到' : '签退'
  return start ? '领取' : '归还'
}
async function load() {
  busy.value = true
  try {
    if (admin) stats.value = await api('/usages/stats')
    else orders.value = await api('/bookings/unit')
    failed.value = false
  } catch { failed.value = true }
  finally { busy.value = false }
}
onMounted(load)
async function register(row, sync = false) {
  const title = sync ? '同步记录' : action(row)
  const amount = row.quantity ? row.quantity + ' 台' : row.people + ' 人'
  try {
    await ElMessageBox.confirm(`#${row.id} · ${row.resourceName}（${amount}）${sync ? '，按原时间补录。' : '，整单办理。'}`,
      title, {confirmButtonText:'确认' + title, cancelButtonText:'返回'})
  } catch { return }
  busy.value = true
  const start = sync ? row.status === 'IN_USE' : row.status === 'APPROVED'
  try {
    const result = await api(`/usages/${row.id}/${start ? 'start' : 'end'}`, 'POST')
    ElMessage.success(`预约 #${row.id} · ${labels[result.status]} · ${time(result.actualEndTime || result.actualStartTime)}`)
  } catch { /* api 显示错误，刷新以便按 C 的最新状态补录 */ }
  finally { await load() }
}
</script>

<template>
  <div class="tools">
    <div><h2>{{ admin ? '全校使用统计' : '使用登记' }}</h2>
      <span>{{ admin ? '按已开始的预约计次，同一预约只计一次' : orgName(me.orgId) + ' · 北京时间 · 设备整单借还，场地整间签到' }}</span>
    </div>
    <el-button :icon="Refresh" :loading="busy" @click="load">刷新</el-button>
  </div>
  <el-alert v-if="failed" title="加载失败，请刷新重试" type="error" :closable="false"/>
  <template v-else-if="admin"><UsageStats v-if="stats" :stats="stats"/></template>
  <div v-else class="panel" v-loading="busy">
    <div class="tools filters">
      <el-radio-group v-model="filter" aria-label="使用状态">
        <el-radio-button value="OPEN">待办</el-radio-button>
        <el-radio-button v-for="(label,key) in labels" :key="key" :value="key">{{ label }}</el-radio-button>
        <el-radio-button value="LATE">逾期</el-radio-button>
      </el-radio-group>
      <el-input v-model.trim="keyword" placeholder="搜索资源名称或预约编号" clearable/>
    </div>
    <el-table :data="rows" row-key="id" empty-text="暂无符合条件的预约">
      <el-table-column label="资源 / 预约编号" min-width="160">
        <template #default="{row}"><b>{{ row.resourceName }}</b><br>#{{ row.id }} · {{ row.quantity ? row.quantity+' 台' : row.people+' 人' }} · 申请人 #{{ row.userId }}</template>
      </el-table-column>
      <el-table-column label="计划时段" min-width="175">
        <template #default="{row}">{{ time(row.startTime) }}<br>{{ time(row.endTime) }}<div v-if="row.status==='APPROVED'">办理截止 {{ time(row.deadline) }}</div></template>
      </el-table-column>
      <el-table-column label="实际开始 / 结束" min-width="170">
        <template #default="{row}">{{ time(row.actualStartTime) }}<br>{{ time(row.actualEndTime) }}</template>
      </el-table-column>
      <el-table-column label="状态" width="106">
        <template #default="{row}">{{ labels[row.status] }}<br><el-tag v-if="overdue(row)" type="danger">{{ row.actualEndTime ? '历史逾期' : '当前逾期' }}</el-tag></template>
      </el-table-column>
      <el-table-column label="操作" width="122" fixed="right">
        <template #default="{row}">
          <el-button v-if="row.status!=='COMPLETED'" type="primary" :disabled="busy" @click="register(row)">{{ action(row) }}</el-button>
          <div v-if="row.actualStartTime"><el-button link type="primary" :disabled="busy" @click="register(row,true)">同步记录</el-button></div>
        </template>
      </el-table-column>
    </el-table>
    <p>若办理后提示写入失败，请在「使用中」或「已完成」找到原预约，点击「同步记录」。</p>
  </div>
</template>
<style scoped>
h2{margin-bottom:8px}.filters{flex-wrap:wrap}span,p{font-size:14px;color:#617686}p{margin:20px 0 0}
</style>
