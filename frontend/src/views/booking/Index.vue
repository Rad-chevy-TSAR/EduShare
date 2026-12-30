<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Calendar, Refresh } from '@element-plus/icons-vue'
import { api, me, orgName } from '../../api'
import ApplyDialog from './ApplyDialog.vue'

const reviewer = me.value.role === 'APPROVER'
const student = me.value.role === 'USER'
const statuses = {
  PENDING: ['待审批', 'warning'], APPROVED: ['已通过', 'success'], IN_USE: ['使用中', 'primary'],
  COMPLETED: ['已完成', 'info'], CANCELLED: ['已取消', 'info'], REJECTED: ['已拒绝', 'danger'], EXPIRED: ['已失效', 'info']
}
const records = ref([])
const loading = ref(false)
const failed = ref(false)
const applying = ref(false)
const filter = ref(reviewer ? 'PENDING' : '')
const rows = computed(() => records.value.filter(row => !filter.value || row.status === filter.value))
const time = value => value?.slice(0,16).replace('T',' ')

async function load() {
  loading.value = true
  try {
    records.value = await api(reviewer ? '/bookings/unit' : '/bookings/mine')
    failed.value = false
  } catch {
    failed.value = true
  } finally {
    loading.value = false
  }
}
onMounted(() => { if (student || reviewer) load() })

async function decide(row, action) {
  const summary = row.resourceName + '，' + time(row.startTime) + ' 至 ' + time(row.endTime)
  let reason = ''
  try {
    if (action === '拒绝') {
      const result = await ElMessageBox.prompt(summary, '拒绝申请', {
        inputType: 'textarea', inputPlaceholder: '填写拒绝原因，申请人可见', confirmButtonText: '确认拒绝',
        inputValidator: text => !!text?.trim() && text.trim().length <= 300 || '请填写 1 至 300 字的原因'
      })
      reason = result.value.trim()
    } else {
      await ElMessageBox.confirm(summary, action + '预约', {confirmButtonText: '确认' + action, cancelButtonText: '返回'})
    }
  } catch { return }
  loading.value = true
  try {
    const path = '/bookings/' + row.id
    if (reviewer) await api(path + '/review', 'POST', {approved: action === '通过', reason})
    else await api(path + '/cancel', 'POST')
    ElMessage.success('已' + action + '预约')
  } catch { /* api 已显示错误 */ }
  finally { await load() }
}

function submitted() {
  applying.value = false
  filter.value = ''
  load()
}
</script>

<template>
  <div v-if="student || reviewer">
    <div class="heading">
      <div>
        <h2>{{ reviewer ? '预约审批' : '我的预约' }}</h2>
        <span>{{ reviewer ? orgName(me.orgId) + ' · 仅显示本单位资源的申请' : '开始前可取消待审批或已通过的预约' }}</span>
      </div>
      <el-button v-if="student" type="primary" :icon="Calendar" @click="applying=true">新建预约</el-button>
    </div>
    <div class="panel">
      <div class="tools">
        <el-select v-model="filter" style="width:145px" aria-label="按状态筛选">
          <el-option label="全部状态" value=""/>
          <el-option v-for="(info,key) in statuses" :key="key" :label="info[0]" :value="key"/>
        </el-select>
        <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
      </div>
      <el-alert v-if="failed" title="记录加载失败，请刷新重试" type="error" :closable="false"/>
      <el-table v-else v-loading="loading" :data="rows" row-key="id" empty-text="暂无符合条件的预约">
        <el-table-column type="expand" width="42">
          <template #default="{row}">
            <div class="detail">
              <p>用途：{{row.purpose}}</p>
              <p>申请时间：{{time(row.createdAt)}}　所属单位：{{orgName(row.orgId)}}</p>
              <p v-if="row.reviewedAt">审批人 #{{row.reviewerId}}　{{time(row.reviewedAt)}}　{{row.approved ? '通过' : '拒绝'}}</p>
              <p v-if="row.reason">审批意见：{{row.reason}}</p>
              <p v-if="row.actualStartTime">实际使用：{{time(row.actualStartTime)}} 至 {{time(row.actualEndTime) || '尚未结束'}}</p>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="预约资源" min-width="166">
          <template #default="{row}">
            <strong>{{row.resourceName}}</strong>
            <small>预约 #{{row.id}}　{{row.quantity ? row.quantity+' 台' : row.people+' 人'}}</small>
          </template>
        </el-table-column>
        <el-table-column label="预约时段（北京时间）" min-width="180">
          <template #default="{row}">{{time(row.startTime)}}<small>至 {{time(row.endTime)}}</small></template>
        </el-table-column>
        <el-table-column v-if="reviewer" label="申请人 / 用途" min-width="145">
          <template #default="{row}">用户 #{{row.userId}}<small>{{row.purpose}}</small></template>
        </el-table-column>
        <el-table-column label="状态" min-width="140">
          <template #default="{row}">
            <el-tag :type="statuses[row.status][1]">{{statuses[row.status][0]}}</el-tag>
            <small v-if="row.status==='REJECTED'">原因：{{row.reason}}</small>
            <small v-if="row.status==='APPROVED'">请在 {{time(row.deadline)}} 前办理</small>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="114" fixed="right">
          <template #default="{row}">
            <template v-if="reviewer && row.status==='PENDING'">
              <el-button link type="primary" @click="decide(row,'通过')">通过</el-button>
              <el-button link type="danger" @click="decide(row,'拒绝')">拒绝</el-button>
            </template>
            <el-button v-else-if="student && ['PENDING','APPROVED'].includes(row.status) && Date.now()<Date.parse(row.startTime+'+08:00')"
                       link type="danger" @click="decide(row,'取消')">取消预约</el-button>
            <span v-else>—</span>
          </template>
        </el-table-column>
      </el-table>
    </div>
    <ApplyDialog v-if="applying" @close="applying=false" @submitted="submitted"/>
  </div>
  <el-result v-else icon="info" title="预约管理" sub-title="普通师生可在此申请预约，审批员可处理本单位的申请。">
    <template #extra><router-link to="/resources">查看教学资源</router-link></template>
  </el-result>
</template>

<style scoped>
.heading { display:flex; justify-content:space-between; align-items:center; gap:12px; margin-bottom:24px }
h2 { margin-bottom:8px }
.heading span, small { color:#617787; font-size:13px }
small { display:block; margin-top:4px; overflow-wrap:anywhere }
.detail { padding:0 24px; white-space:pre-wrap; overflow-wrap:anywhere }
</style>
