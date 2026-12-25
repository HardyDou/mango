#!/usr/bin/env node
/**
 * 检查平台模块的“非默认路径”是否已在网关/部署 module-paths 中显式声明。
 *
 * 背景：平台聚合应用模块多，Nacos 实例 metadata（1024 字节上限、900 字节预算）会裁剪
 * mango-module-paths；一旦丢弃，网关只能看到模块名而不知道路径，表现为整段前缀 404。
 * 因此所有 path 不等于模块短码默认路径的平台模块，都必须在
 * mango.microservice.module-paths 中显式兜底，且路径必须与 module.properties 一致。
 *
 * 用法：
 *   node mango-pmo/tools/check-module-metadata-paths.mjs
 *   node mango-pmo/tools/check-module-metadata-paths.mjs --module-paths /path/to/module-paths.yml
 */
import { existsSync, readdirSync, readFileSync } from 'node:fs';
import { dirname, join, relative, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const SCRIPT_DIR = dirname(fileURLToPath(import.meta.url));
const DEFAULT_REPO_ROOT = resolve(SCRIPT_DIR, '..', '..');
export const GATEWAY_CONFIG = join(
  'mango',
  'mango-app',
  'microservice',
  'mango-gateway-app',
  'src',
  'main',
  'resources',
  'application.yml',
);
const PLATFORM_ROOTS = ['mango/mango-platform', 'mango/mango-extension'];
const SKIP_DIRECTORIES = new Set(['node_modules', '.git', 'target', 'dist', 'build', '.runtime', 'test']);

function readArgument(name) {
  const index = process.argv.indexOf(name);
  return index >= 0 && index + 1 < process.argv.length ? process.argv[index + 1] : null;
}

export function defaultModulePath(moduleName) {
  return `/${String(moduleName).replace(/^mango-/, '')}`;
}

function normalizePathList(value) {
  return String(value)
    .split(',')
    .map((item) => item.trim())
    .filter(Boolean)
    .join(',');
}

function parseProperties(source) {
  const values = {};
  for (const line of source.split(/\r?\n/)) {
    const trimmed = line.trim();
    if (!trimmed || trimmed.startsWith('#')) {
      continue;
    }
    const index = trimmed.indexOf('=');
    if (index < 0) {
      continue;
    }
    values[trimmed.slice(0, index).trim()] = trimmed.slice(index + 1).trim();
  }
  return values;
}

function walkModuleProperties(directory, collected = []) {
  if (!existsSync(directory)) {
    return collected;
  }
  for (const entry of readdirSync(directory, { withFileTypes: true })) {
    if (entry.isDirectory()) {
      if (!SKIP_DIRECTORIES.has(entry.name)) {
        walkModuleProperties(join(directory, entry.name), collected);
      }
      continue;
    }
    if (entry.isFile() && entry.name === 'module.properties') {
      const path = join(directory, entry.name);
      if (path.replaceAll('\\', '/').endsWith('src/main/resources/META-INF/mango/module.properties')) {
        collected.push(path);
      }
    }
  }
  return collected;
}

/** 收集平台能力模块中路径不能由模块短码直接推导的声明。 */
export function collectDeclaredPlatformModulePaths(repoRoot) {
  const declared = new Map();
  for (const root of PLATFORM_ROOTS) {
    for (const file of walkModuleProperties(join(repoRoot, root))) {
      const properties = parseProperties(readFileSync(file, 'utf8'));
      const name = properties['module-name'];
      const path = properties['module-path'];
      if (!name || !path) {
        continue;
      }
      const normalized = normalizePathList(path);
      if (normalized && normalized !== defaultModulePath(name)) {
        declared.set(name.trim(), normalized);
      }
    }
  }
  return declared;
}

function unquote(value) {
  const trimmed = value.trim();
  if (trimmed.length >= 2 && (trimmed.startsWith('"') || trimmed.startsWith("'"))) {
    return trimmed.slice(1, -1);
  }
  return trimmed;
}

/** 读取 mango.microservice.module-paths（嵌套在任意 YAML 块下均可）。 */
export function collectConfiguredModulePaths(repoRoot, file = null) {
  const configPath = file ? resolve(file) : join(repoRoot, GATEWAY_CONFIG);
  if (!existsSync(configPath)) {
    throw new Error(`module-paths source not found: ${configPath}`);
  }
  const paths = new Map();
  let sectionIndent = null;
  for (const line of readFileSync(configPath, 'utf8').split(/\r?\n/)) {
    const trimmed = line.trim();
    if (!trimmed || trimmed.startsWith('#')) {
      continue;
    }
    const indent = line.length - line.trimStart().length;
    if (sectionIndent === null) {
      if (/^module-paths:\s*(#.*)?$/.test(trimmed)) {
        sectionIndent = indent;
      }
      continue;
    }
    if (indent <= sectionIndent) {
      break;
    }
    const match = /^([A-Za-z0-9_.-]+):\s*(.*)$/.exec(trimmed);
    if (!match) {
      continue;
    }
    const value = unquote(match[2].replace(/\s+#.*$/, ''));
    if (value) {
      paths.set(match[1], normalizePathList(value));
    }
  }
  return paths;
}

export function evaluate({ declared, configured }) {
  const missing = [];
  const mismatched = [];
  for (const [name, expected] of [...declared].sort(([left], [right]) => left.localeCompare(right))) {
    if (!configured.has(name)) {
      missing.push({ name, expected });
      continue;
    }
    const actual = configured.get(name);
    if (actual !== expected) {
      mismatched.push({ name, expected, actual });
    }
  }
  return { missing, mismatched };
}

export function checkPlatformModuleMetadataPaths(repoRoot = DEFAULT_REPO_ROOT, modulePathsFile = null) {
  const declared = collectDeclaredPlatformModulePaths(repoRoot);
  const configured = collectConfiguredModulePaths(repoRoot, modulePathsFile);
  const { missing, mismatched } = evaluate({ declared, configured });
  return { declared, configured, missing, mismatched, gatewayConfig: GATEWAY_CONFIG };
}

function main() {
  const repoRoot = readArgument('--root') ? resolve(readArgument('--root')) : DEFAULT_REPO_ROOT;
  const modulePathsFile = readArgument('--module-paths');
  const { declared, configured, missing, mismatched } = checkPlatformModuleMetadataPaths(repoRoot, modulePathsFile);

  if (missing.length > 0 || mismatched.length > 0) {
    console.error('[FAIL] Platform module metadata paths are not safely covered:');
    for (const item of missing) {
      console.error(`  ${item.name}: missing explicit path ${item.expected}`);
    }
    for (const item of mismatched) {
      console.error(`  ${item.name}: expected ${item.expected}, configured ${item.actual}`);
    }
    console.error('Declare every non-default platform module path under mango.microservice.module-paths');
    console.error('in the gateway/deployment configuration (for example module-paths.yml).');
    process.exit(1);
  }

  console.log(
    `Module metadata paths passed: declared=${declared.size}, configured=${configured.size}, ` +
      `missing=0, mismatched=0`,
  );
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  main();
}
