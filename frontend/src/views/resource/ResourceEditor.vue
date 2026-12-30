<script setup>
import { ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api, me, orgName } from '../../api'

const props = defineProps({ categories: Array })
const emit = defineEmits(['saved', 'category'])
const visible = ref(false)
const busy = ref(false)
const form = ref({})
const originalStock = ref(null)

function open(item) {
  originalStock.value = item?.totalStock
  form.value = item ? { ...item, openTime: item.openTime?.slice(0,5), closeTime: item.closeTime?.slice(0,5) } : {
    name: '', type: 'EQUIPMENT', categoryId: null, totalStock: 1,
    capacity: 30, openTime: '08:00', closeTime: '18:00'
  }
  visible.value = true
}
defineExpose({ open })

async function addCategory() {
  try {
    const { value } = await ElMessageBox.prompt('新分类将供全校使用，创建后立即生效。', '新增分类', {
      inputPlaceholder: '分类名称', confirmButtonText: '创建分类', cancelButtonText: '取消',
      inputValidator: value => !!value?.trim() && value.trim().length <= 64 || '请输入 1 到 64 个字符'
    })
    busy.value = true
    const category = await api('/resources/categories', 'POST', { name: value.trim() })
    emit('category', category)
    form.value.categoryId = category.id
  } catch {
    // 取消输入或接口已提示错误，保留当前资源表单。
  } finally {
    busy.value = false
  }
}

async function submit() {
  if (busy.value) return
  const f = form.value
  const body = { name: f.name.trim(), type: f.type, categoryId: f.categoryId }
  if (!body.name || !body.categoryId) return ElMessage.warning('请填写名称并选择分类')
  if (f.type === 'EQUIPMENT') {
    if (!f.totalStock) return ElMessage.warning('请填写设备总量')
    if (originalStock.value && f.totalStock < originalStock.value) {
      return ElMessage.warning('暂时无法核对已预约和未归还数量，不能调低设备总量')
    }
    body.totalStock = f.totalStock
  } else {
    if (!f.capacity || !f.openTime || !f.closeTime || f.openTime >= f.closeTime) {
      return ElMessage.warning('请填写容量，结束时间须晚于开始时间')
    }
    body.capacity = f.capacity
    body.openTime = f.openTime
    body.closeTime = f.closeTime
  }
  busy.value = true
  try {
    const saved = f.id ? await api('/resources/' + f.id, 'PUT', body) : await api('/resources', 'POST', body)
    ElMessage.success(f.id ? '资源已更新' : '已新增资源，确认信息后可上架')
    visible.value = false
    emit('saved', saved)
  } catch {
    // 接口已提示具体原因，留在表单中修正。
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <el-dialog v-model="visible" :title="form.id ? '编辑资源' : '新增资源'" width="min(94vw, 500px)"
    :close-on-click-modal="false" :close-on-press-escape="!busy" :show-close="!busy">
    <div class="unit">{{orgName(me.orgId)}} · {{form.id ? '保留原上架状态' : '保存后默认暂停预约'}}</div>
    <el-form label-position="top" :disabled="busy" @submit.prevent="submit">
      <el-form-item label="资源类型">
        <el-radio-group v-model="form.type" :disabled="!!form.id">
          <el-radio-button value="EQUIPMENT">设备</el-radio-button>
          <el-radio-button value="VENUE">场地</el-radio-button>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="资源名称" required>
        <el-input v-model="form.name" maxlength="100" placeholder="请输入资源名称" />
      </el-form-item>
      <el-form-item label="资源分类" required>
        <el-select v-model="form.categoryId" placeholder="请选择分类" style="flex:1">
          <el-option v-for="cat in props.categories" :key="cat.id" :label="cat.name" :value="cat.id"/>
        </el-select>
        <el-button text type="primary" @click="addCategory">新增分类</el-button>
      </el-form-item>
      <el-form-item v-if="form.type==='EQUIPMENT'" label="设备总量（台）" required>
        <el-input-number v-model="form.totalStock" :min="1" :max="2147483647" step-strictly/>
      </el-form-item>
      <template v-else>
        <el-form-item label="场地容量（人）" required>
          <el-input-number v-model="form.capacity" :min="1" :max="2147483647" step-strictly/>
        </el-form-item>
        <el-form-item label="当天开放时间" required>
          <input type="time" aria-label="开始时间" v-model="form.openTime" /> 至
          <input type="time" aria-label="结束时间" v-model="form.closeTime" />
        </el-form-item>
      </template>
    </el-form>
    <template #footer>
      <el-button :disabled="busy" @click="visible=false">取消</el-button>
      <el-button type="primary" :loading="busy" @click="submit">保存</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.unit{margin-bottom:18px;color:#647888}
input[type=time]{padding:6px;border:1px solid #ccd6df;border-radius:6px;color:inherit;max-width:42%}
input:first-child{margin-right:8px}
input:last-child{margin-left:8px}
</style>
