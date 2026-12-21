/**
 * @program:CityHub-Life重构版
 * @description: 专项压测共用的隔离环境检查、分表查询与本机客户端
 * @author:FengXiyan
 */
const assert = require('node:assert/strict')
const { execFile, execFileSync } = require('node:child_process')
const { promisify } = require('node:util')
const { realpathSync } = require('node:fs')
const path = require('node:path')

const run = promisify(execFile)
const adminId = '1987042234935279617'
const dir = path.resolve(process.env.CITYHUB_LAB || process.cwd())
const mysql = ['--no-defaults', '-uroot', '-S', path.join(dir, 'my.sock'), '-NBe']
const options = { encoding: 'utf8', maxBuffer: 8e6, timeout: 15000 }

function sql(statement) {
  return execFileSync('mysql', [...mysql, statement], options).trim()
}

async function query(statement) {
  const { stdout } = await run('mysql', [...mysql, statement], options)
  return stdout.trim()
}

function redis(...args) {
  return execFileSync('redis-cli', ['-h', '127.0.0.1', '-p', '46380', '--raw', ...args], options).trim()
}

function checkLab() {
  assert.equal(process.env.CITYHUB_QA, 'isolated', '请按使用说明启动隔离环境')
  const [port, datadir] = sql('SELECT @@port, @@datadir').split('\t')
  assert.equal(port, '43316', 'MySQL 端口不是压测专用端口')
  assert.equal(realpathSync(path.dirname(datadir)), realpathSync(dir), '需要使用隔离目录的临时数据库')
  assert.equal(redis('PING'), 'PONG', 'Redis 不可用')
  assert.equal(
    realpathSync(redis('CONFIG', 'GET', 'dir').split('\n')[1]),
    realpathSync(dir),
    'Redis 必须使用同一个临时目录'
  )
}

function union(table, fields, where = '1') {
  return [0, 1, 2, 3]
    .map((k) => `SELECT ${fields} FROM cityhub_${k >> 1}.tb_${table}_${k % 2} WHERE ${where}`)
    .join(' UNION ALL ')
}

module.exports = { adminId, checkLab, sql, query, redis, union }
