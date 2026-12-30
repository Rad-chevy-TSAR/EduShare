import {setTimeout as wait} from 'node:timers/promises'

for (let attempt = 1; attempt <= 60; attempt++) {
  try {
    const response = await fetch('http://127.0.0.1:5173/api/users/me', {signal:AbortSignal.timeout(3000)})
    if (response.status === 401 && (await response.json()).code === 401) process.exit(0)
  } catch {
    // Web、网关和用户服务正在注册。
  }
  await wait(2000)
}
console.error('Startup timed out. Check docker compose logs --tail 50')
process.exit(1)
