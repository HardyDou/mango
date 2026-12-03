#!/usr/bin/env node
/**
 * 检查网关路由前缀是否覆盖了各模块 Controller 的根路径。
 *
 * 背景：网关是显式路由表，路径前缀漏一个就是 404，而且回的是网关自己的 404，
 * 日志里看起来像"服务没起来"。`/calendar/**`、`/notice/**` 就是因为路由表是手写枚举、
 * 加模块时没人更新而漏掉的。
 *
 * 规则：
 * - 扫描 `mango/**` 下所有带 `@RestController` 的 `*Controller.java`，取**类级**
 *   `@RequestMapping("/prefix")` 的首段作为根路径；
 * - 读取网关 `application.yml` 里所有 `Path=` 断言，取首段作为已覆盖前缀；
 * - 每个 Controller 根路径必须被某个网关前缀覆盖；
 * - 确实不该经网关暴露的登记在 `mango-pmo/baselines/gateway-route-exemptions.txt`，
 *   每行 `<prefix> -- 原因`；
 * - 类级映射是常量/变量（不是字面量）的 Controller 记为 unknown，只提示不计失败。
 */
import { readdirSync, readFileSync, existsSync } from 'node:fs';
import { dirname, join, relative, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const SCRIPT_DIR = dirname(fileURLToPath(import.meta.url));
const DEFAULT_REPO_ROOT = resolve(SCRIPT_DIR, '..', '..');

const GATEWAY_CONFIG = join(
  'mango',
  'mango-app',
  'microservice',
  'mango-gateway-app',
  'src',
  'main',
  'resources',
  'application.yml',
);
const GATEWAY_DEFAULTS = join(
  'mango',
  'mango-app',
  'microservice',
  'mango-gateway-app',
  'src',
  'main',
  'java',
  'io',
  'mango',
  'app',
  'microservice',
  'gateway',
  'route',
  'MangoGatewayRouteDefaults.java',
);
const SOURCE_ROOT = 'mango';
const SKIP_DIRECTORIES = new Set(['node_modules', '.git', 'target', 'dist', 'build', '.runtime', 'test']);

function readArgument(name) {
  const index = process.argv.indexOf(name);
  return index >= 0 && index + 1 < process.argv.length ? process.argv[index + 1] : null;
}

function normalizePrefix(path) {
  const trimmed = String(path ?? '').trim();
  if (!trimmed.startsWith('/')) {
    return null;
  }
  const withoutWildcard = trimmed.replace(/\/\*\*.*$/, '').replace(/\/$/, '');
  const [first] = withoutWildcard.split('/').filter(Boolean);
  return first ? `/${first}` : null;
}

function walkJavaFiles(directory, collected = []) {
  if (!existsSync(directory)) {
    return collected;
  }
  for (const entry of readdirSync(directory, { withFileTypes: true })) {
    if (entry.isDirectory()) {
      if (!SKIP_DIRECTORIES.has(entry.name)) {
        walkJavaFiles(join(directory, entry.name), collected);
      }
      continue;
    }
    if (entry.isFile() && entry.name.endsWith('Controller.java')) {
      collected.push(join(directory, entry.name));
    }
  }
  return collected;
}

/** 取类级 `@RequestMapping` 的字面量根路径。 */
export function classLevelMapping(source) {
  const classIndex = source.search(/public\s+(?:final\s+|abstract\s+)?class\s+/);
  const head = classIndex >= 0 ? source.slice(0, classIndex) : source;
  const matches = [...head.matchAll(/@RequestMapping\s*\(([^)]*)\)/g)];
  if (matches.length === 0) {
    return { prefix: null, literal: true };
  }
  const annotation = matches[matches.length - 1][1];
  const literal = /"([^"]+)"/.exec(annotation);
  if (!literal) {
    return { prefix: null, literal: false };
  }
  return { prefix: normalizePrefix(literal[1]), literal: true, raw: literal[1] };
}

export function collectControllerRoots(repoRoot) {
  const roots = new Map();
  const unknown = [];
  for (const file of walkJavaFiles(join(repoRoot, SOURCE_ROOT))) {
    const source = readFileSync(file, 'utf8');
    if (!source.includes('@RestController')) {
      continue;
    }
    const mapping = classLevelMapping(source);
    if (!mapping.prefix) {
      if (!mapping.literal) {
        unknown.push(relative(repoRoot, file));
      }
      continue;
    }
    const files = roots.get(mapping.prefix) ?? [];
    files.push(relative(repoRoot, file));
    roots.set(mapping.prefix, files);
  }
  return { roots, unknown };
}

export function collectGatewayPrefixes(repoRoot) {
  const configPath = join(repoRoot, GATEWAY_CONFIG);
  const defaultsPath = join(repoRoot, GATEWAY_DEFAULTS);
  if (!existsSync(configPath) && !existsSync(defaultsPath)) {
    throw new Error(`gateway route source not found: ${GATEWAY_CONFIG} or ${GATEWAY_DEFAULTS}`);
  }
  const prefixes = new Set();
  if (existsSync(configPath)) {
    for (const line of readFileSync(configPath, 'utf8').split('\n')) {
      const match = /^\s*-\s*Path=(.+)$/.exec(line);
      if (!match) {
        continue;
      }
      for (const raw of match[1].split(',')) {
        const prefix = normalizePrefix(raw);
        if (prefix) {
          prefixes.add(prefix);
        }
      }
    }
  }
  // 平台默认路由自 1.17.0 起由 MangoGatewayRouteDefaults 内置，yml 只保留业务自定义路由。
  if (existsSync(defaultsPath)) {
    for (const match of readFileSync(defaultsPath, 'utf8').matchAll(/"([^"\n]*)"/g)) {
      const prefix = normalizePrefix(match[1]);
      if (prefix) {
        prefixes.add(prefix);
      }
    }
  }
  return prefixes;
}

export function loadExemptions(repoRoot, file = null) {
  const path = file
    ? resolve(file)
    : join(repoRoot, 'mango-pmo', 'baselines', 'gateway-route-exemptions.txt');
  const exemptions = new Map();
  if (!existsSync(path)) {
    return exemptions;
  }
  for (const line of readFileSync(path, 'utf8').split('\n')) {
    const trimmed = line.split('--')[0].trim();
    if (!trimmed || trimmed.startsWith('#')) {
      continue;
    }
    const prefix = normalizePrefix(trimmed);
    if (prefix) {
      exemptions.set(prefix, line.trim());
    }
  }
  return exemptions;
}

export function evaluate({ roots, gatewayPrefixes, exemptions }) {
  const missing = [];
  const exempted = [];
  for (const prefix of [...roots.keys()].sort()) {
    if (gatewayPrefixes.has(prefix)) {
      continue;
    }
    if (exemptions.has(prefix)) {
      exempted.push(prefix);
      continue;
    }
    missing.push({ prefix, files: roots.get(prefix) });
  }
  return { missing, exempted };
}

function main() {
  const repoRoot = readArgument('--root') ? resolve(readArgument('--root')) : DEFAULT_REPO_ROOT;
  const exemptions = loadExemptions(repoRoot, readArgument('--exemptions'));
  const { roots, unknown } = collectControllerRoots(repoRoot);
  const gatewayPrefixes = collectGatewayPrefixes(repoRoot);
  const { missing, exempted } = evaluate({ roots, gatewayPrefixes, exemptions });

  if (missing.length > 0) {
    console.error('[FAIL] Gateway routes do not cover controller roots:');
    for (const entry of missing) {
      console.error(`  ${entry.prefix} <- ${entry.files.join(', ')}`);
    }
    console.error('Add the prefix to the gateway route Path list, or register it in');
    console.error('mango-pmo/baselines/gateway-route-exemptions.txt with a reason.');
    process.exit(1);
  }

  const summary = [
    `controllers=${roots.size}`,
    `gatewayPrefixes=${gatewayPrefixes.size}`,
    `exempted=${exempted.length}`,
  ];
  if (unknown.length > 0) {
    summary.push(`unknown=${unknown.length}`);
  }
  console.log(`Gateway route coverage passed: ${summary.join(', ')}`);
  if (unknown.length > 0) {
    console.log('Controllers without a literal class-level @RequestMapping (not checked):');
    for (const file of unknown) {
      console.log(`  ${file}`);
    }
  }
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  main();
}
