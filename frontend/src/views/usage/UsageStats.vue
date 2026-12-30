<script setup>
defineProps({ stats: Object })
const fields = { total:'累计使用', active:'使用中', currentOverdue:'当前逾期', historicalOverdue:'历史逾期' }
</script>
<template>
  <div class="tiles">
    <div v-for="(label,key) in fields" :key="key" class="panel">
      {{ label }}<strong :class="{late:key.includes('Overdue') && stats[key]}">{{ stats[key] }}</strong>
    </div>
  </div>
  <div class="panel">
    <h3>资源使用排行</h3>
    <el-table :data="stats.ranking" row-key="resourceId" empty-text="暂无使用记录">
      <el-table-column type="index" label="排名" width="65"/>
      <el-table-column label="资源" min-width="180">
        <template #default="{row}">{{ row.resourceName }} · #{{ row.resourceId }}<br>{{ row.type === 'VENUE' ? '场地' : '设备' }}</template>
      </el-table-column>
      <el-table-column label="累计使用" min-width="150">
        <template #default="{row}">{{ row.total }} 次<el-progress :percentage="100*row.total/stats.ranking[0].total" :show-text="false" color="#087a74"/></template>
      </el-table-column>
      <el-table-column prop="active" label="使用中"/>
      <el-table-column prop="currentOverdue" label="当前逾期" min-width="95"/>
      <el-table-column prop="historicalOverdue" label="历史逾期" min-width="95"/>
    </el-table>
    <p>当前逾期计入使用中；历史逾期只统计实际结束晚于计划结束的预约。</p>
  </div>
</template>
<style scoped>
.tiles{grid-template-columns:repeat(auto-fit,minmax(145px,1fr));margin-bottom:22px}
strong{display:block;font-size:30px;color:#087a74;margin-top:12px}.late{color:#b74925}
h3{margin-top:0}p{color:#617686;font-size:14px;margin-bottom:0}
</style>
