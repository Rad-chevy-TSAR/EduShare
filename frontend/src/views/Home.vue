<script setup>
import { me, roles, orgName } from '../api'
import { ArrowRight } from '@element-plus/icons-vue'
</script>
<template>
  <div class="hero"><small>工作台</small><h1>你好，{{me.name}}</h1>
  <span>{{orgName(me.orgId)}}　/　{{roles[me.role]}}</span></div>
  <h2>常用功能</h2>
  <div class="tiles">
    <template v-if="me.role==='ADMIN'">
      <router-link to="/users">用户管理 <el-icon><ArrowRight/></el-icon><p>管理账号、角色和启用状态</p></router-link>
      <router-link to="/orgs">组织管理 <el-icon><ArrowRight/></el-icon><p>维护学院和所属单位</p></router-link>
    </template>
    <router-link to="/profile">个人中心 <el-icon><ArrowRight/></el-icon><p>查看账号信息、修改密码</p></router-link>
    <router-link to="/resources">教学资源 <el-icon><ArrowRight/></el-icon><p>资源服务接入状态</p></router-link>
    <router-link to="/bookings">预约管理 <el-icon><ArrowRight/></el-icon><p>预约服务接入状态</p></router-link>
  </div>
</template>
