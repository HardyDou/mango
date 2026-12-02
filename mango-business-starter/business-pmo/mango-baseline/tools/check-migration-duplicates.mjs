#!/usr/bin/env node
/**
 * 检查迁移脚本里的三类 DDL 噪音：重复建表、重复索引、多余 DROP。
 *
 * 背景：全新库冷启动时 MySQL 会为这些历史迁移刷无害警告，而 Flyway checksum 约束
 * 让历史迁移不能被修改，只能在新迁移里前向处理。
 *
 * 规则：
 * - 扫描 `*\/src/main/resources/db/migration/<模块>/*.sql`，按模块分组；
 * - 同一模块内，同一张表只能在**一个**迁移文件里被 CREATE；
 * - 同一个 `CREATE TABLE` 语句内不能出现列集合相同的两个索引（列顺序无关）；
 * - `DROP TABLE` 的目标表必须在本仓任意迁移里被 CREATE 过；
 * - 已存在的历史噪音登记在 `mango-pmo/baselines/migration-create-table-duplicates.txt`，
 *   格式 `<模块>:<表名>`、`<模块>:<表名>#index:<索引A>+<索引B>`、
 *   `<模块>:<表名>#drop`，每行可跟 ` -- 说明`；
 * - 新增违规一律失败。
 */
import { readdirSync, readFileSync, existsSync } from 'node:fs';
import { join, dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const SCRIPT_DIR = dirname(fileURLToPath(import.meta.url));
const DEFAULT_REPO_ROOT = resolve(SCRIPT_DIR, '..', '..');

function readArgument(name) {
  const index = process.argv.indexOf(name);
  return index >= 0 && index + 1 < process.argv.length ? process.argv[index + 1] : null;
}

const REPO_ROOT = readArgument('--root') ? resolve(readArgument('--root')) : DEFAULT_REPO_ROOT;
const BASELINE_FILE = readArgument('--baseline')
  ? resolve(readArgument('--baseline'))
  : join(REPO_ROOT, 'mango-pmo', 'baselines', 'migration-create-table-duplicates.txt');
const MIGRATION_DIR_SEGMENT = join('src', 'main', 'resources', 'db', 'migration');
const SKIP_DIRECTORIES = new Set(['node_modules', '.git', 'target', 'dist', 'build', '.runtime']);
const CREATE_TABLE_PATTERN = /create\s+table\s+(?:if\s+not\s+exists\s+)?`?([a-z0-9_$]+)`?/gi;
const DROP_TABLE_PATTERN = /drop\s+table\s+(?:if\s+exists\s+)?`?([a-z0-9_$]+)`?/gi;
const INDEX_DEFINITION_PATTERN =
  /^\s*(?:unique\s+|fulltext\s+|spatial\s+)?(?:key|index)\s+`?([a-z0-9_$]+)`?\s*\(([^)]*)\)/gim;
const SQL_LINE_COMMENT_PATTERN = /--[^\n]*/g;

// 注释替换成等长空白，保证 match.index 仍能换算回原始行号。
function stripLineComments(sql) {
  return sql.replace(SQL_LINE_COMMENT_PATTERN, (comment) => ' '.repeat(comment.length));
}

function lineAt(content, index) {
  return content.slice(0, index).split('\n').length;
}

// 索引列集合：去掉反引号、前缀长度和排序方向，按列名排序，用于判断“列相同”。
function normalizeIndexColumns(columns) {
  return columns
    .split(',')
    .map((column) => column.trim().replace(/`/g, '').split(/\s+/)[0].replace(/\(\d+\)$/, '').toLowerCase())
    .filter((column) => column !== '')
    .sort()
    .join(',');
}

function collectMigrationDirectories(directory, found = []) {
  let entries;
  try {
    entries = readdirSync(directory, { withFileTypes: true });
  } catch {
    return found;
  }
  for (const entry of entries) {
    if (!entry.isDirectory()) {
      continue;
    }
    if (SKIP_DIRECTORIES.has(entry.name)) {
      continue;
    }
    const child = join(directory, entry.name);
    if (child.endsWith(MIGRATION_DIR_SEGMENT)) {
      found.push(child);
    }
    collectMigrationDirectories(child, found);
  }
  return found;
}

function readBaseline() {
  const allowed = new Map();
  if (!existsSync(BASELINE_FILE)) {
    return allowed;
  }
  for (const rawLine of readFileSync(BASELINE_FILE, 'utf8').split(/\r?\n/)) {
    const line = rawLine.trim();
    if (line === '' || line.startsWith('#')) {
      continue;
    }
    const [entry, reason] = line.split('--');
    const key = entry.trim();
    if (key === '') {
      continue;
    }
    allowed.set(key.toLowerCase(), (reason || '').trim());
  }
  return allowed;
}

function collectDuplicates() {
  const duplicates = new Map();
  const indexDuplicates = new Map();
  const danglingDrops = new Map();
  const createdEverywhere = new Set();
  const allDrops = [];
  let groupCount = 0;
  for (const migrationRoot of collectMigrationDirectories(REPO_ROOT)) {
    for (const group of readdirSync(migrationRoot, { withFileTypes: true })) {
      if (!group.isDirectory()) {
        continue;
      }
      groupCount += 1;
      const groupDirectory = join(migrationRoot, group.name);
      const createdIn = new Map();
      for (const file of readdirSync(groupDirectory).sort()) {
        if (!file.toLowerCase().endsWith('.sql')) {
          continue;
        }
        const content = stripLineComments(readFileSync(join(groupDirectory, file), 'utf8'));
        for (const match of content.matchAll(CREATE_TABLE_PATTERN)) {
          const table = match[1].toLowerCase();
          createdIn.set(table, [...(createdIn.get(table) || []), file]);
          createdEverywhere.add(table);

          // shortcut: 只在 CREATE TABLE 语句体内找索引，不解析 ALTER TABLE ADD KEY；
          // 需要覆盖前向加索引时再扩展。
          const statementEnd = content.indexOf(';', match.index);
          const statement = content.slice(match.index, statementEnd < 0 ? content.length : statementEnd);
          const indexesByColumns = new Map();
          for (const indexMatch of statement.matchAll(INDEX_DEFINITION_PATTERN)) {
            const name = indexMatch[1].toLowerCase();
            const columns = normalizeIndexColumns(indexMatch[2]);
            if (columns === '') {
              continue;
            }
            const line = lineAt(content, match.index + indexMatch.index);
            const previous = indexesByColumns.get(columns);
            if (previous) {
              const names = [previous.name, name].sort();
              const key = `${group.name}:${table}#index:${names.join('+')}`;
              indexDuplicates.set(key, {
                group: group.name,
                table,
                names,
                first: previous,
                second: { name, file, line },
              });
            } else {
              indexesByColumns.set(columns, { name, file, line });
            }
          }
        }
        for (const dropMatch of content.matchAll(DROP_TABLE_PATTERN)) {
          allDrops.push({
            group: group.name,
            table: dropMatch[1].toLowerCase(),
            file,
            line: lineAt(content, dropMatch.index),
          });
        }
      }
      for (const [table, files] of createdIn) {
        if (files.length > 1) {
          duplicates.set(`${group.name}:${table}`, { group: group.name, table, files });
        }
      }
    }
  }
  for (const drop of allDrops) {
    if (createdEverywhere.has(drop.table)) {
      continue;
    }
    danglingDrops.set(`${drop.group}:${drop.table}#drop`, drop);
  }
  return { duplicates, indexDuplicates, danglingDrops, groupCount };
}

const allowed = readBaseline();
const { duplicates, indexDuplicates, danglingDrops, groupCount } = collectDuplicates();
const failures = [];
const knownKeys = new Set([...duplicates.keys(), ...indexDuplicates.keys(), ...danglingDrops.keys()]);

for (const [key, duplicate] of duplicates) {
  if (allowed.has(key)) {
    continue;
  }
  failures.push(
    `${duplicate.group}/${duplicate.table} 在多个迁移文件中被创建: ${duplicate.files.join(', ')}`,
  );
}

for (const [key, duplicate] of indexDuplicates) {
  if (allowed.has(key)) {
    continue;
  }
  failures.push(
    `${duplicate.group}/${duplicate.table} 在同一个 CREATE TABLE 内定义重复索引: ` +
      `${duplicate.first.name}（${duplicate.first.file}:${duplicate.first.line}）与 ` +
      `${duplicate.second.name}（${duplicate.second.file}:${duplicate.second.line}）列集合相同`,
  );
}

for (const [key, drop] of danglingDrops) {
  if (allowed.has(key)) {
    continue;
  }
  failures.push(
    `${drop.group}/${drop.table} 被 DROP TABLE 但没有任何迁移创建过它: ${drop.file}:${drop.line}`,
  );
}

const allowedButNotDuplicate = [...allowed.keys()].filter((key) => !knownKeys.has(key));

if (failures.length > 0) {
  console.error('Migration DDL noise check failed:');
  for (const failure of failures) {
    console.error(`  - ${failure}`);
  }
  console.error(
    '  历史迁移受 Flyway checksum 约束不能直接修改：请在新迁移里前向处理，' +
      '或在 mango-pmo/baselines/migration-create-table-duplicates.txt 登记并写明原因。',
  );
  process.exit(1);
}

for (const key of allowedButNotDuplicate) {
  console.warn(`Migration duplicate baseline entry no longer applies: ${key}（可以删除该登记）`);
}

console.log(
  `Migration duplicate CREATE TABLE check passed: groups=${groupCount}, duplicates=${duplicates.size}, ` +
    `allowlisted=${allowed.size}, indexDuplicates=${indexDuplicates.size}, danglingDrops=${danglingDrops.size}`,
);
