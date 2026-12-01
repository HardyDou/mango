import assert from 'node:assert/strict';
import test from 'node:test';
import { mkdtempSync, mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { spawnSync } from 'node:child_process';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const packageRoot = join(dirname(fileURLToPath(import.meta.url)), '..');
const cli = join(packageRoot, 'src/index.mjs');

function runWorkspaceInit(root, registry) {
  const result = spawnSync(process.execPath, [cli, 'workspace', 'init'], {
    cwd: root,
    env: { ...process.env, MANGO_WORKSPACE_REGISTRY: registry },
    encoding: 'utf8',
    timeout: 60_000,
  });
  assert.equal(result.status, 0, `workspace init failed:\n${result.stdout}\n${result.stderr}`);
  return result;
}

function writeLegacyEnvFile(root, lines) {
  mkdirSync(join(root, '.mango'), { recursive: true });
  writeFileSync(join(root, '.mango/dev-workspace.env'), `${lines.join('\n')}\n`);
}

// 老工作区（升级 CLI 前写入）里的 MANGO_OFFICE_PLUGIN_ENABLED 必须被搬到
// KK_OFFICE_PLUGIN_ENABLED，否则 manifest 里的 ${env.KK_OFFICE_PLUGIN_ENABLED}
// 会落到默认值 false，用户原本打开的开关静默失效。
test('legacy MANGO_OFFICE_PLUGIN_ENABLED is migrated to KK_OFFICE_PLUGIN_ENABLED', { timeout: 120_000 }, () => {
  const root = mkdtempSync(join(tmpdir(), 'mango-env-migration-'));
  const registry = join(root, '.runtime/workspaces.json');
  try {
    spawnSync('git', ['init', '-q', '.'], { cwd: root });
    writeLegacyEnvFile(root, [
      'MANGO_WORKSPACE_ID=legacy-ws',
      'MANGO_OFFICE_PLUGIN_ENABLED=true',
      'MANGO_CRYPTO_SM4_SECRET_KEY=00112233445566778899aabbccddeeff',
    ]);

    const result = runWorkspaceInit(root, registry);
    assert.match(result.stdout, /Migrated local env keys: MANGO_OFFICE_PLUGIN_ENABLED -> KK_OFFICE_PLUGIN_ENABLED/u);

    const migrated = readFileSync(join(root, '.mango/dev-workspace.env'), 'utf8');
    assert.match(migrated, /^KK_OFFICE_PLUGIN_ENABLED=true$/mu);
    assert.doesNotMatch(migrated, /^MANGO_OFFICE_PLUGIN_ENABLED=/mu);

    const second = runWorkspaceInit(root, registry);
    assert.doesNotMatch(second.stdout, /Migrated local env keys/u);
    assert.equal(
      readFileSync(join(root, '.mango/dev-workspace.env'), 'utf8').match(/^KK_OFFICE_PLUGIN_ENABLED=/gmu).length,
      1,
    );
  } finally {
    rmSync(root, { recursive: true, force: true });
  }
});

// 两个键同时存在时以新键为准，旧的重复行要清掉，避免再次出现两个事实来源。
test('existing KK_OFFICE_PLUGIN_ENABLED wins over the legacy key', { timeout: 120_000 }, () => {
  const root = mkdtempSync(join(tmpdir(), 'mango-env-migration-'));
  const registry = join(root, '.runtime/workspaces.json');
  try {
    spawnSync('git', ['init', '-q', '.'], { cwd: root });
    writeLegacyEnvFile(root, [
      'MANGO_WORKSPACE_ID=legacy-ws',
      'MANGO_OFFICE_PLUGIN_ENABLED=true',
      'KK_OFFICE_PLUGIN_ENABLED=false',
      'MANGO_CRYPTO_SM4_SECRET_KEY=00112233445566778899aabbccddeeff',
    ]);

    runWorkspaceInit(root, registry);

    const migrated = readFileSync(join(root, '.mango/dev-workspace.env'), 'utf8');
    assert.match(migrated, /^KK_OFFICE_PLUGIN_ENABLED=false$/mu);
    assert.doesNotMatch(migrated, /^MANGO_OFFICE_PLUGIN_ENABLED=/mu);
  } finally {
    rmSync(root, { recursive: true, force: true });
  }
});
