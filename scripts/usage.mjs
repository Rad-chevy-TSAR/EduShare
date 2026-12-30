// 仅用于空白演示环境：通过网关准备预约，不直接写其他服务的数据库。
import assert from 'node:assert/strict'
const [phase, ...args] = process.argv.slice(2)
assert.ok(['prepare','start','end'].includes(phase), '指定 prepare YYYY-MM-DD 或 start/end 设备预约号 场地预约号')
const sessions = {}
async function call(user, path, body, expected = 200) {
  const headers = {'Content-Type':'application/json'}
  if (user) headers.Authorization = 'Bearer ' + sessions[user]
  const response = await fetch('http://127.0.0.1:5173/api' + path, {
    headers, method:body ? 'POST' : 'GET', body:JSON.stringify(body)
  })
  const result = await response.json()
  assert.equal(response.status, expected, `${path}: ${response.status} ${result.message}`)
  assert.equal(result.code, expected)
  return result.data
}
try {
  for (const username of ['teacher','approver','admin']) {
    const login = await call(null,'/auth/login',{username,password:process.env.DEMO_PASSWORD || 'EduShare2026!'})
    sessions[username] = login.token
  }
  await call('approver','/usages/stats',undefined,403)
  if (phase === 'prepare') {
    assert.match(args[0],/^\d{4}-\d{2}-\d{2}$/)
    const slot = {startTime:args[0]+'T10:00:00',endTime:args[0]+'T11:00:00',purpose:'D 课程联调'}
    for (const resource of [{resourceId:1,quantity:8},{resourceId:2,people:40}]) {
      const order = await call('teacher','/bookings',{...slot,...resource})
      console.log(order.type,order.id)
      await call('approver',`/bookings/${order.id}/review`,{approved:true})
      await call('teacher','/bookings',{...slot,...resource},409)
      await call('approver',`/usages/${order.id}/start`,{},409)
    }
  } else {
    assert.ok(args.length === 2 && args.every(id => /^[1-9]\d*$/.test(id)))
    const before = await call('admin','/usages/stats')
    for (const id of args) {
      const path = `/usages/${id}/${phase}`
      await call('teacher',path,{},403)
      const first = await call('approver',path,{})
      const retry = await call('approver',path,{})
      assert.equal(first.status,phase === 'start' ? 'IN_USE' : 'COMPLETED')
      assert.equal(first.actualStartTime,retry.actualStartTime)
      assert.equal(first.actualEndTime,retry.actualEndTime)
      console.log(first.type,first.status,first.actualStartTime,first.actualEndTime)
    }
    const after = await call('admin','/usages/stats')
    assert.equal(after.total,before.total + (phase === 'start' ? 2 : 0))
    assert.equal(after.active,before.active + (phase === 'start' ? 2 : -2))
    console.log(after)
  }
} finally {
  for (const user of Object.keys(sessions)) await call(user,'/auth/logout',{})
}
