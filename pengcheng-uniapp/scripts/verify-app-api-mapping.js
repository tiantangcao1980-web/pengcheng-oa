#!/usr/bin/env node
/**
 * 校验前端调用的 /api/* 路径在后端控制器中真实存在，且 HTTP 方法一致。
 * 覆盖范围：
 *   前端：utils/api.js + pages/**.vue 中所有以 /api 开头的字面量/模板字符串
 *   后端：pengcheng-api/{pengcheng-app-api,pengcheng-admin-api,pengcheng-web-api} 全部 controller
 */

const fs = require('fs')
const path = require('path')

const uniappRoot = path.resolve(__dirname, '..')
const projectRoot = path.resolve(uniappRoot, '..')
const apiFile = path.join(uniappRoot, 'utils', 'api.js')
const pagesDir = path.join(uniappRoot, 'pages')
const apiPrefix = '/api'

const controllerRoots = [
  path.join(projectRoot, 'pengcheng-api', 'pengcheng-app-api'),
  path.join(projectRoot, 'pengcheng-api', 'pengcheng-admin-api'),
  path.join(projectRoot, 'pengcheng-api', 'pengcheng-web-api')
]

const httpMethodAnnotations = {
  GetMapping: 'GET',
  PostMapping: 'POST',
  PutMapping: 'PUT',
  DeleteMapping: 'DELETE',
  PatchMapping: 'PATCH'
}

const normalizePath = (value) => {
  return String(value || '')
    .replace(/\?.*$/, '')
    .replace(/\$\{[^}]+\}/g, '{p}')
    .replace(/\{[^}]+\}/g, '{p}')
    .replace(/\/+/g, '/')
    .replace(/\/$/, '')
}

const walk = (dir, exts, out = []) => {
  if (!fs.existsSync(dir)) return out
  for (const item of fs.readdirSync(dir, { withFileTypes: true })) {
    const fullPath = path.join(dir, item.name)
    if (item.isDirectory()) walk(fullPath, exts, out)
    else if (exts.includes(path.extname(item.name))) out.push(fullPath)
  }
  return out
}

/**
 * 解析前端调用：返回 [{ method, route, source }]
 *   method 推断规则：调用 get()/post()/put()/del()/upload() 中显式指定，
 *   找不到则记 method='ANY'，由后端任意匹配（兼容直接 fetch 等罕见场景）。
 */
const parseFrontend = () => {
  const calls = []
  const apiSources = [apiFile, ...walk(pagesDir, ['.vue', '.js'])]

  // 在 api.js 中识别 helper -> HTTP 方法 映射
  const helperToMethod = { get: 'GET', post: 'POST', put: 'PUT', del: 'DELETE', upload: 'POST' }

  for (const file of apiSources) {
    const content = fs.readFileSync(file, 'utf8')
    // 匹配  helper(  '...'  ,  helper(  `...`  ,
    const callRegex = /\b(get|post|put|del|upload)\s*\(\s*([`'"])(\/api\/[^`'"]*?)\2/g
    let m
    while ((m = callRegex.exec(content)) !== null) {
      const method = helperToMethod[m[1]]
      calls.push({ method, route: normalizePath(m[3]), source: path.relative(uniappRoot, file) })
    }
    // 兜底：所有 /api/ 路径文字（method=ANY）
    const literalRegex = /([`'"])(\/api\/[^`'"\s]+)\1/g
    while ((m = literalRegex.exec(content)) !== null) {
      const route = normalizePath(m[2])
      // 已经被 helper 捕获过的同路径不重复
      if (!calls.some(c => c.route === route)) {
        calls.push({ method: 'ANY', route, source: path.relative(uniappRoot, file) })
      }
    }
  }
  return calls
}

/**
 * 解析后端：返回 Map<route, Set<method>>
 */
const parseBackend = () => {
  const map = new Map()
  const javaFiles = []
  for (const root of controllerRoots) {
    const ctrlDir = path.join(root, 'src', 'main', 'java')
    walk(ctrlDir, ['.java'], javaFiles)
  }

  for (const file of javaFiles) {
    const content = fs.readFileSync(file, 'utf8')
    // 仅扫描 Controller / RestController 标注的类
    if (!/@RestController|@Controller\b/.test(content)) continue

    const classMatch = content.match(/@RequestMapping\(\s*"([^"]+)"\s*\)/)
    const classPath = classMatch ? classMatch[1] : ''

    // 一次扫描方法上的注解，取首个非空 path
    // 形式：@GetMapping  /  @PostMapping("/x")  /  @RequestMapping(value="/x", method=POST)
    const annotationRegex = /@(GetMapping|PostMapping|PutMapping|DeleteMapping|PatchMapping|RequestMapping)(\s*\([^)]*\))?/g
    let am
    while ((am = annotationRegex.exec(content)) !== null) {
      const annotation = am[1]
      const argString = am[2] || ''
      let methodPath = ''
      const pathMatch = argString.match(/"([^"]*)"/)
      if (pathMatch) methodPath = pathMatch[1]

      let httpMethod = httpMethodAnnotations[annotation]
      if (annotation === 'RequestMapping') {
        // 类级 RequestMapping 已在 classPath 处理；方法级很少用，跳过
        continue
      }

      const fullPath = normalizePath(
        `${apiPrefix}${classPath}${methodPath ? (methodPath.startsWith('/') ? methodPath : `/${methodPath}`) : ''}`
      )
      if (!map.has(fullPath)) map.set(fullPath, new Set())
      map.get(fullPath).add(httpMethod)
    }
  }
  return map
}

const frontendCalls = parseFrontend()
const backendRoutes = parseBackend()

const errors = []
const seen = new Set()

for (const call of frontendCalls) {
  const sig = `${call.method} ${call.route}`
  if (seen.has(sig)) continue
  seen.add(sig)

  const methods = backendRoutes.get(call.route)
  if (!methods) {
    errors.push(`后端未找到路径: ${call.method} ${call.route}  (调用自 ${call.source})`)
    continue
  }
  if (call.method !== 'ANY' && !methods.has(call.method)) {
    errors.push(`HTTP 方法不匹配: 前端 ${call.method} ${call.route}，后端仅支持 ${[...methods].join('/')}  (调用自 ${call.source})`)
  }
}

const frontendRoutes = new Set(frontendCalls.map(c => c.route))
const unusedBackend = []
for (const route of backendRoutes.keys()) {
  if (!frontendRoutes.has(route)) unusedBackend.push(route)
}

console.log('[verify-app-api-mapping] 扫描完成')
console.log(`前端调用唯一路径: ${frontendRoutes.size}，后端路由: ${backendRoutes.size}`)

if (errors.length) {
  console.error('\n错误明细:')
  errors.forEach(item => console.error(`- ${item}`))
}

if (unusedBackend.length && process.env.VERIFY_VERBOSE) {
  console.warn('\n后端存在但前端未使用 (仅 VERIFY_VERBOSE 时显示):')
  unusedBackend.forEach(route => console.warn(`- ${route}`))
}

if (errors.length) process.exit(1)
