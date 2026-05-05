#!/usr/bin/env node
/**
 * 校验 Java 实体类（@TableName 注解）与数据库 SQL 中的列定义一致。
 * 防止"实体加了字段但 migration 没加"或反之的事故。
 *
 * 覆盖范围：
 *   实体：pengcheng-core/* 与 pengcheng-api/* 下 src/main/java/.../entity/*.java
 *   SQL ：(1) 仓库根 sql/*.sql 顶层（含 V0 通过 SOURCE 引入的 pengcheng-system.sql；
 *             不含 sql/rollback/）
 *         (2) pengcheng-starter/src/main/resources/db/migration/V*.sql（Flyway 增量）
 *         二者列定义合并即"线上库的真实结构"。
 *
 * 实体识别规则：
 *   - 必须含 @TableName("xxx") 注解
 *   - private 字段：camelCase -> snake_case 期望列名
 *   - 跳过 @TableField(exist = false) 字段（非数据库字段）
 *   - 显式 @TableField("col_name") 指定列名时以注解为准
 *   - BaseEntity 等公共字段通过白名单跳过（id/create_time/update_time/...）
 *
 * SQL 解析规则：
 *   - CREATE TABLE [IF NOT EXISTS] `tbl` ( ... )  -> 收集列定义
 *   - ALTER TABLE `tbl` ADD COLUMN `col` ...      -> 增量列
 *   - 同表多次 CREATE/ALTER 时合并；DROP COLUMN 不在上线 V*.sql 出现，忽略
 *   - 容忍反引号包裹与无反引号两种形式
 *
 * 报告：
 *   - 实体有列但 SQL 缺失 -> ERROR（exit 1）
 *   - SQL 有列但实体没有 -> WARNING（不影响退出码）
 */

const fs = require('fs')
const path = require('path')

const uniappRoot = path.resolve(__dirname, '..')
const projectRoot = path.resolve(uniappRoot, '..')

// SQL 来源目录：顶层 sql/（不含 rollback 子目录） + Flyway migration 目录
const sqlDirs = [
  path.join(projectRoot, 'sql'),
  path.join(projectRoot, 'pengcheng-starter', 'src', 'main', 'resources', 'db', 'migration')
]

const entityRoots = [
  path.join(projectRoot, 'pengcheng-core'),
  path.join(projectRoot, 'pengcheng-api')
]

/**
 * BaseEntity 公共字段白名单（snake_case 列名）。
 * 这些字段可能继承自 BaseEntity / 其它公共基类，
 * 也可能被 SQL 的通用列（create_time/update_time/...）覆盖，
 * 不要求每个 entity 显式列出，也不要求每张表都包含——
 * 只用作"实体扫描时排除"的语义白名单。
 *
 * 内容来自 pengcheng-common BaseEntity + 业务常见审计字段。
 */
const BASE_ENTITY_COLUMNS = new Set([
  'id',
  'create_time',
  'update_time',
  'create_by',
  'update_by',
  'deleted',
  'version',
  'tenant_id',
  'remark'
])

const camelToSnake = (name) => name.replace(/([A-Z])/g, '_$1').toLowerCase().replace(/^_/, '')

const walk = (dir, exts, out = []) => {
  if (!fs.existsSync(dir)) return out
  for (const item of fs.readdirSync(dir, { withFileTypes: true })) {
    if (item.name === 'node_modules' || item.name === 'target' || item.name === '.git') continue
    const fullPath = path.join(dir, item.name)
    if (item.isDirectory()) walk(fullPath, exts, out)
    else if (exts.includes(path.extname(item.name))) out.push(fullPath)
  }
  return out
}

/**
 * 解析单个 Java entity 文件。
 * 返回 { table, file, fields: [{name, snake, line}] } 或 null。
 */
const parseEntityFile = (file) => {
  const content = fs.readFileSync(file, 'utf8')
  // 去掉行注释与块注释，避免影响字段提取
  const stripped = content
    .replace(/\/\*[\s\S]*?\*\//g, '')
    .replace(/\/\/[^\n]*/g, '')

  const tableMatch = stripped.match(/@TableName\s*\(\s*"([^"]+)"/)
  if (!tableMatch) return null
  const table = tableMatch[1]

  const fields = []
  // 匹配字段，支持前置注解块。注解块捕获用于识别 @TableField(exist = false) / @TableField("col")
  // 形如：
  //   @TableField(exist = false)
  //   private String foo;
  //
  //   @TableField("create_time")
  //   private LocalDateTime createTime;
  //
  //   private LocalDateTime updateTime;
  //
  // 关键：捕获 modifiers (static/final/transient)，后续显式排除——
  //   - static/final：常量（如 serialVersionUID），非数据库字段
  //   - transient   ：MyBatis-Plus 默认不持久化 transient 字段，等效 @TableField(exist=false)
  const fieldRegex = /((?:@\w+(?:\s*\([^)]*\))?\s*)*)\bprivate\s+((?:static|final|transient|volatile)\s+(?:static|final|transient|volatile)?\s*(?:static|final|transient|volatile)?\s*)?([\w<>,\s.\[\]]+?)\s+(\w+)\s*(?:=|;)/g
  let m
  while ((m = fieldRegex.exec(stripped)) !== null) {
    const annotations = m[1] || ''
    const modifiers = m[2] || ''
    const fieldName = m[4]
    // 跳过常量与瞬态字段
    if (/\b(static|final|transient)\b/.test(modifiers)) continue
    if (/@TableField\s*\(\s*exist\s*=\s*false\s*\)/.test(annotations)) continue
    // 显式 @TableField("col")
    const explicit = annotations.match(/@TableField\s*\(\s*"([^"]+)"/)
    const snake = explicit ? explicit[1] : camelToSnake(fieldName)
    fields.push({ name: fieldName, snake })
  }

  return { table, file, fields }
}

const collectEntities = () => {
  const entities = []
  for (const root of entityRoots) {
    const javaFiles = []
    walk(root, ['.java'], javaFiles)
    for (const file of javaFiles) {
      // 仅扫描 .../entity/... 目录下的文件
      if (!file.includes(`${path.sep}entity${path.sep}`)) continue
      try {
        const parsed = parseEntityFile(file)
        if (parsed) entities.push(parsed)
      } catch (err) {
        console.warn(`[WARN] 解析失败: ${path.relative(projectRoot, file)} - ${err.message}`)
      }
    }
  }
  return entities
}

/**
 * 移除 SQL 注释（-- 行注释与 /* * / 块注释），便于解析。
 */
const stripSqlComments = (sql) => {
  return sql
    .replace(/\/\*[\s\S]*?\*\//g, '')
    .replace(/^\s*--[^\n]*\n/gm, '')
    .replace(/\s+--[^\n]*$/gm, '')
}

/**
 * 解析所有 sql/*.sql 顶层文件（不含 rollback/），合并产生表 -> Set<列名>。
 */
const parseSqlFiles = () => {
  const tables = new Map()
  const ensure = (name) => {
    if (!tables.has(name)) tables.set(name, new Set())
    return tables.get(name)
  }

  const sqlFiles = []
  for (const dir of sqlDirs) {
    if (!fs.existsSync(dir)) continue
    for (const item of fs.readdirSync(dir, { withFileTypes: true })) {
      // 顶层 .sql 文件；不递归进入 rollback 等子目录
      if (item.isFile() && item.name.endsWith('.sql')) {
        sqlFiles.push(path.join(dir, item.name))
      }
    }
  }

  for (const file of sqlFiles) {
    const raw = fs.readFileSync(file, 'utf8')
    const content = stripSqlComments(raw)

    // 1. CREATE TABLE 块
    // 抓取 CREATE TABLE [IF NOT EXISTS] `tbl` ( ... ) 直到匹配的右括号 + 紧跟的 ENGINE/COMMENT/) 等。
    // 简化做法：找到 `CREATE TABLE ... (` 起始行，到行首是 `)` 的行结束。
    const createRegex = /CREATE\s+TABLE\s+(?:IF\s+NOT\s+EXISTS\s+)?[`"]?([A-Za-z0-9_]+)[`"]?\s*\(/gi
    let cm
    while ((cm = createRegex.exec(content)) !== null) {
      const tableName = cm[1]
      const startIdx = cm.index + cm[0].length
      // 用括号深度找到匹配的右括号
      let depth = 1
      let i = startIdx
      while (i < content.length && depth > 0) {
        const ch = content[i]
        if (ch === '(') depth++
        else if (ch === ')') depth--
        if (depth === 0) break
        i++
      }
      const body = content.slice(startIdx, i)
      const colSet = ensure(tableName)
      // 在 body 中按行解析列定义；每行形如：
      //   `col_name` type ... ,
      //   col_name type ...
      // 同时需要跳过 PRIMARY KEY / KEY / INDEX / UNIQUE / CONSTRAINT / FULLTEXT / FOREIGN
      const lines = body.split(/\r?\n/)
      for (const rawLine of lines) {
        const line = rawLine.trim().replace(/,$/, '')
        if (!line) continue
        // 跳过约束 / 索引 / 外键续行（REFERENCES 行属于上一条 FOREIGN KEY 续行）
        if (/^(PRIMARY\s+KEY|KEY\b|UNIQUE\b|INDEX\b|FULLTEXT\b|SPATIAL\b|CONSTRAINT\b|FOREIGN\b|CHECK\b|REFERENCES\b)/i.test(line)) continue
        const colMatch = line.match(/^[`"]?([A-Za-z_][A-Za-z0-9_]*)[`"]?\s+/)
        if (colMatch) {
          const col = colMatch[1].toLowerCase()
          // 排除 SQL 关键字误匹配（极少出现在列首位置；纯防御）
          if (col === 'if' || col === 'on') continue
          colSet.add(col)
        }
      }
    }

    // 2. ALTER TABLE ... ADD COLUMN
    // 形式：ALTER TABLE `tbl` ADD COLUMN `col` type ...;
    //       ALTER TABLE `tbl` ADD `col` type ...;
    //       ALTER TABLE `tbl` ADD COLUMN IF NOT EXISTS `col` type ...;
    //       ALTER TABLE `tbl` ADD COLUMN (`col1` type, `col2` type);
    const alterRegex = /ALTER\s+TABLE\s+[`"]?([A-Za-z0-9_]+)[`"]?\s+([\s\S]*?);/gi
    let am
    while ((am = alterRegex.exec(content)) !== null) {
      const tableName = am[1]
      const body = am[2]
      const colSet = ensure(tableName)
      // 找出每个 ADD [COLUMN] [IF NOT EXISTS] `col` ...
      const addRegex = /ADD\s+(?:COLUMN\s+)?(?:IF\s+NOT\s+EXISTS\s+)?(?:\()?\s*[`"]?([A-Za-z_][A-Za-z0-9_]*)[`"]?\s+/gi
      let adm
      while ((adm = addRegex.exec(body)) !== null) {
        // 排除 ADD INDEX / ADD KEY / ADD CONSTRAINT / ADD UNIQUE / ADD PRIMARY 等
        const colName = adm[1]
        if (/^(INDEX|KEY|UNIQUE|PRIMARY|CONSTRAINT|FOREIGN|FULLTEXT|SPATIAL|CHECK|IF)$/i.test(colName)) continue
        colSet.add(colName.toLowerCase())
      }
    }
  }

  return tables
}

// ---- 执行 ----
const entities = collectEntities()
const sqlTables = parseSqlFiles()

const errors = []
const warnings = []

// 按表聚合实体字段（同一张表可能有多个实体类指向，取并集）
const entityColumnsByTable = new Map()
const entitySourceByCol = new Map() // 用于报错时定位
for (const ent of entities) {
  if (!entityColumnsByTable.has(ent.table)) entityColumnsByTable.set(ent.table, new Set())
  const set = entityColumnsByTable.get(ent.table)
  for (const f of ent.fields) {
    if (BASE_ENTITY_COLUMNS.has(f.snake)) continue
    set.add(f.snake.toLowerCase())
    entitySourceByCol.set(`${ent.table}.${f.snake.toLowerCase()}`, {
      file: ent.file, field: f.name
    })
  }
}

// 对比
for (const [table, entityCols] of entityColumnsByTable) {
  const sqlCols = sqlTables.get(table)
  if (!sqlCols) {
    warnings.push(`表 ${table} 在 SQL 中未找到 CREATE TABLE 定义（实体: ${path.relative(projectRoot, entities.find(e => e.table === table).file)}）`)
    continue
  }
  for (const col of entityCols) {
    if (!sqlCols.has(col)) {
      const src = entitySourceByCol.get(`${table}.${col}`)
      const rel = src ? path.relative(projectRoot, src.file) : '(?)'
      const fname = src ? src.field : col
      errors.push(`实体字段 ${fname} (列 ${col}) 在 ${table} 表 SQL 中找不到  (实体: ${rel})`)
    }
  }
}

// 反向：SQL 有列但实体没有 -> 警告
for (const [table, sqlCols] of sqlTables) {
  const entityCols = entityColumnsByTable.get(table)
  if (!entityCols) continue // 该表没有对应实体（如 qrtz_*, gen_table 等纯框架表），跳过
  for (const col of sqlCols) {
    if (BASE_ENTITY_COLUMNS.has(col)) continue
    if (!entityCols.has(col)) {
      warnings.push(`SQL 列 ${table}.${col} 在实体中找不到对应字段`)
    }
  }
}

console.log('[verify-schema-consistency] 扫描完成')
console.log(`实体类（@TableName）数: ${entities.length}`)
console.log(`实体覆盖表数: ${entityColumnsByTable.size}`)
console.log(`SQL 表数（含 base/V* 全部）: ${sqlTables.size}`)

if (warnings.length) {
  console.warn('\n警告（不影响退出码）:')
  warnings.forEach(item => console.warn(`- ${item}`))
}

if (errors.length) {
  console.error('\n错误明细:')
  errors.forEach(item => console.error(`- ${item}`))
  process.exit(1)
}

console.log('\n所有实体字段均能在 SQL 中找到对应列。')
