<script setup>
import { ref, onMounted } from 'vue'
import { api } from '../../api'
const online = ref(false)
onMounted(async () => { online.value = !!(await api('/resources/status')) })
</script>
<template>
  <h2>教学资源</h2>
  <div class="panel"><el-empty description="业务功能待开发">
    <el-tag :type="online ? 'success':'info'">{{online ? '服务已连接':'服务未连接'}}</el-tag>
  </el-empty></div>
</template>
