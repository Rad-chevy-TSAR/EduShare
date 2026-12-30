<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { api, orgName } from '../../api'

const emit = defineEmits(['close','submitted'])
const resources = ref([])
const selected = ref(null)
const loading = ref(true)
const failed = ref(false)
const saving = ref(false)
const purpose = ref('')
const amount = ref(1)
const left = ref(null)
const checking = ref(false)
const equipment = computed(() => selected.value?.type === 'EQUIPMENT')
const today = new Date(Date.now() + 8*3600000).toISOString().slice(0,10)
const tomorrow = new Date(Date.now() + 32*3600000).toISOString().slice(0,10)
const startDate = ref(tomorrow)
const endDate = ref(tomorrow)
const startHour = ref('09')
const endHour = ref('10')
const hours = []
for (let i=0; i<24; i++) hours.push(String(i).padStart(2,'0'))
const startTime = computed(() => startDate.value + 'T' + startHour.value + ':00:00')
const endTime = computed(() => endDate.value + 'T' + endHour.value + ':00:00')

async function load() {
  loading.value = true
  try {
    const list = await api('/resources')
    resources.value = list.filter(item => item.enabled)
    failed.value = false
  } catch { failed.value = true }
  finally { loading.value = false }
}
onMounted(load)
watch(selected, () => {
  amount.value = 1
  if (!equipment.value) endDate.value = startDate.value
})
watch(startDate, value => {
  if (!equipment.value || endDate.value < value) endDate.value = value
})
watch([selected, startTime, endTime], () => { left.value = null })

function validTime() {
  if (!selected.value || !startDate.value || !endDate.value) {
    ElMessage.warning('请先选择资源和日期')
  } else if (Date.parse(startTime.value + '+08:00') <= Date.now() || startTime.value >= endTime.value) {
    ElMessage.warning('开始时间须晚于现在，结束时间须晚于开始时间')
  } else return true
  return false
}

async function check() {
  if (!validTime()) return
  const query = new URLSearchParams({resourceId:selected.value.id, startTime:startTime.value, endTime:endTime.value})
  checking.value = true
  left.value = null
  try { left.value = await api('/bookings/available?' + query) }
  catch { /* api 已显示错误 */ }
  finally { checking.value = false }
}

async function submit() {
  if (!validTime()) return
  if (!Number.isInteger(amount.value) || amount.value < 1 || !purpose.value.trim()) {
    return ElMessage.warning('请填写正整数数量或人数，并说明用途')
  }
  const form = {resourceId:selected.value.id, startTime:startTime.value, endTime:endTime.value, purpose:purpose.value.trim()}
  if (equipment.value) form.quantity = amount.value
  else form.people = amount.value
  saving.value = true
  try {
    const order = await api('/bookings','POST',form)
    ElMessage.success('预约 #' + order.id + ' 已提交，等待审批')
    emit('submitted')
  } catch { left.value = null }
  finally { saving.value = false }
}
</script>

<template>
  <el-dialog :model-value="true" title="新建预约" width="min(92vw, 520px)" top="6vh" :close-on-click-modal="false"
             :show-close="!saving" :close-on-press-escape="!saving" @close="emit('close')">
    <el-form label-position="top" :disabled="checking || saving" @submit.prevent="submit">
      <el-form-item label="教学资源">
        <el-select v-model="selected" value-key="id" filterable :loading="loading" placeholder="搜索设备或场地" no-data-text="暂无已上架资源">
          <el-option v-for="item in resources" :key="item.id" :label="item.name + ' · ' + orgName(item.orgId)" :value="item"/>
        </el-select>
        <el-button v-if="failed" link type="primary" @click="load">重新加载资源</el-button>
        <span v-else-if="selected" class="hint">
          {{ equipment ? '设备总量 ' + selected.totalStock + ' 台，可跨天借用' : '容量 ' + selected.capacity + ' 人，当天开放 ' + selected.openTime.slice(0,5) + '–' + selected.closeTime.slice(0,5) }}
        </span>
      </el-form-item>
      <el-form-item label="开始时间（北京时间）">
        <div class="when">
          <input type="date" aria-label="开始日期" v-model="startDate" :min="today" :disabled="checking || saving">
          <el-select v-model="startHour" aria-label="开始整点">
            <el-option v-for="h in hours" :key="h" :label="h+':00'" :value="h"/>
          </el-select>
        </div>
      </el-form-item>
      <el-form-item label="结束时间（北京时间）">
        <div class="when">
          <input type="date" aria-label="结束日期" v-model="endDate" :min="startDate" :disabled="checking || saving || !equipment">
          <el-select v-model="endHour" aria-label="结束整点">
            <el-option v-for="h in hours" :key="h" :label="h+':00'" :value="h"/>
          </el-select>
        </div>
      </el-form-item>
      <el-form-item v-if="selected" :label="equipment ? '借用数量（台）' : '使用人数（人）'">
        <el-input-number v-model="amount" :min="1" :max="equipment ? selected.totalStock : selected.capacity" step-strictly/>
        <el-button class="check" :loading="checking" @click="check">查询余量</el-button>
        <span v-if="left !== null" class="hint">{{ equipment ? '可借 ' + left + ' 台' : left ? '可预约' : '已被预约' }}</span>
      </el-form-item>
      <el-form-item label="预约用途">
        <el-input v-model="purpose" type="textarea" :rows="2" maxlength="300" show-word-limit placeholder="例如：教学视频拍摄"/>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button :disabled="saving" @click="emit('close')">返回</el-button>
      <el-button type="primary" :loading="saving" :disabled="!selected || checking" @click="submit">提交申请</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.when { display:grid; width:100%; grid-template-columns:3fr 2fr; gap:12px }
.when input { min-width:0; border:1px solid #dcdfe6; border-radius:7px; padding:0 10px; font:inherit; color:inherit }
.hint { color:#087a74; font-size:13px; margin-right:8px }
.check { margin:4px 10px }
</style>
