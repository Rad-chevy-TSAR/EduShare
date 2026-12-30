import { createApp } from 'vue'
import { createRouter, createWebHashHistory } from 'vue-router'
import ElementPlus from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import 'element-plus/dist/index.css'
import './style.css'
import App from './App.vue'
import Home from './views/Home.vue'
import Directory from './views/user/Directory.vue'
import Profile from './views/user/Profile.vue'
import Resource from './views/resource/Index.vue'
import Booking from './views/booking/Index.vue'
import Usage from './views/usage/Index.vue'

const routes = [
  {path:'/', component:Home},
  {path:'/users', component:Directory},
  {path:'/orgs', component:Directory},
  {path:'/profile', component:Profile},
  {path:'/resources', component:Resource},
  {path:'/bookings', component:Booking},
  {path:'/usages', component:Usage},
  {path:'/:pathMatch(.*)*', redirect:'/'}
]
const router = createRouter({history:createWebHashHistory(), routes})
createApp(App).use(router).use(ElementPlus,{locale:zhCn}).mount('#app')
