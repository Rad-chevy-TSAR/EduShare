import { ref } from 'vue'
import { ElMessage } from 'element-plus'

export const me = ref(null)
export const orgs = ref([])
export const roles = { USER:'普通师生', RESOURCE:'资源管理员', APPROVER:'预约审批员', ADMIN:'平台管理员' }
export function orgName(id) {
  return orgs.value.find(item => item.id === id)?.name || '—'
}
export function clearLogin() {
  sessionStorage.removeItem('token')
  me.value = null
  orgs.value = []
}

export async function api(path, method = 'GET', body) {
  try {
    const headers = { 'Content-Type':'application/json' }
    if (sessionStorage.token) headers.Authorization = 'Bearer ' + sessionStorage.token
    const response = await fetch('/api' + path, {method, headers, body:JSON.stringify(body)})
    if (response.status === 401) clearLogin()
    const result = await response.json()
    if (!response.ok) throw new Error(result.message || '请求失败')
    return result.data
  } catch (error) {
    ElMessage.error(error instanceof SyntaxError || error instanceof TypeError ? '暂时无法连接服务，请稍后再试' : error.message)
    throw error
  }
}

export async function refresh() {
  const user = await api('/users/me')
  orgs.value = await api('/orgs')
  me.value = user
}
