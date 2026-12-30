import assert from 'node:assert/strict'

const base = 'http://127.0.0.1:5173/api'
async function call(path, status, token, body) {
  const headers = {'Content-Type':'application/json'}
  if (token) headers.Authorization = 'Bearer ' + token
  const response = await fetch(base + path, {
    method: body ? 'POST' : 'GET', headers, body: JSON.stringify(body)
  })
  assert.equal(response.status, status, path + ' HTTP ' + response.status)
  const result = await response.json()
  assert.equal(result.code, status)
  assert.ok(!JSON.stringify(result).includes('passwordHash'))
  return result.data
}
await call('/users/me',401)
await call('/resources/status',401)
for (const username of ['admin','resource','teacher','approver']) {
  const {token,user} = await call('/auth/login',200,null,{username,password:process.env.DEMO_PASSWORD || 'EduShare2026!'})
  try {
    assert.equal((await call('/users/me',200,token)).username,username)
    await call('/users',username === 'admin' ? 200 : 403,token)
    await call('/orgs',200,token)
    for (const name of ['resource','booking','usage']) {
      assert.equal(await call('/'+name+'s/status',200,token),name+'-service')
    }
    console.log(username,user.role,'OK')
  } finally {
    await call('/auth/logout',200,token,{})
  }
  await call('/users/me',401,token)
}
