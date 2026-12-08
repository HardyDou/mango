import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { mkdirSync, mkdtempSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import test from 'node:test';

import {
  classLevelMapping,
  collectControllerRoots,
  collectGatewayPrefixes,
  evaluate,
  loadExemptions,
} from '../tools/check-gateway-routes.mjs';

const TOOL = new URL('../tools/check-gateway-routes.mjs', import.meta.url).pathname;
const REPO_ROOT = new URL('../../', import.meta.url).pathname;
const GATEWAY_YML = 'mango/mango-app/microservice/mango-gateway-app/src/main/resources/application.yml';

function gatewayYml(paths) {
  return `spring:
  cloud:
    gateway:
      routes:
        - id: demo
          uri: http://localhost:8081
          predicates:
            - Path=${paths}
`;
}

function controller(rootPath, { className = 'DemoController', extra = '' } = {}) {
  return `package demo;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${rootPath}")
public class ${className} {
${extra}}
`;
}

function writeTree(files) {
  const root = mkdtempSync(join(tmpdir(), 'check-gateway-routes-'));
  for (const [path, content] of Object.entries(files)) {
    mkdirSync(join(root, path, '..'), { recursive: true });
    writeFileSync(join(root, path), content, 'utf8');
  }
  return root;
}

test('classLevelMapping picks the literal class-level mapping only', () => {
  const methodLevelInsideClass = controller(
    '/calendar',
    { extra: '  @RequestMapping(value = "/method-level")\n  public String list() { return "ok"; }\n' },
  );
  assert.equal(classLevelMapping(methodLevelInsideClass).prefix, '/calendar');

  const dynamic = classLevelMapping(controller('/unused').replace('@RequestMapping("/unused")', '@RequestMapping(ApiPaths.CALENDAR)'));
  assert.equal(dynamic.prefix, null);
  assert.equal(dynamic.literal, false);

  const none = classLevelMapping('@RestController\npublic class NoMappingController {}\n');
  assert.equal(none.prefix, null);
  assert.equal(none.literal, true);
});

test('collectGatewayPrefixes normalizes wildcard path assertions', () => {
  const root = writeTree({
    [GATEWAY_YML]: gatewayYml('/auth/**,/calendar/**,/information/open/**'),
  });
  const prefixes = collectGatewayPrefixes(root);
  assert.deepEqual([...prefixes].sort(), ['/auth', '/calendar', '/information']);
});

test('evaluate reports controller roots the gateway does not route', () => {
  const roots = new Map([
    ['/calendar', ['a/CalendarController.java']],
    ['/notice', ['b/NoticeController.java']],
  ]);
  const result = evaluate({ roots, gatewayPrefixes: new Set(['/calendar']), exemptions: new Map() });
  assert.deepEqual(result.missing.map((entry) => entry.prefix), ['/notice']);
  assert.deepEqual(result.exempted, []);
});

test('evaluate honours exemptions declared in the baseline file', () => {
  const root = writeTree({
    'mango-pmo/baselines/gateway-route-exemptions.txt': '# header\n/_job -- worker 直连\n',
  });
  const exemptions = loadExemptions(root);
  const result = evaluate({
    roots: new Map([['/_job', ['MangoJobWorkerInternalController.java']]]),
    gatewayPrefixes: new Set(),
    exemptions,
  });
  assert.deepEqual(result.missing, []);
  assert.deepEqual(result.exempted, ['/_job']);
});

test('collectControllerRoots ignores non-controller classes and test sources', () => {
  const root = writeTree({
    'mango/demo/src/main/java/demo/CalendarController.java': controller('/calendar'),
    'mango/demo/src/main/java/demo/CalendarService.java': 'package demo;\npublic class CalendarService {}\n',
    'mango/demo/src/test/java/demo/TestOnlyController.java': controller('/test-only', { className: 'TestOnlyController' }),
  });
  const { roots } = collectControllerRoots(root);
  assert.deepEqual([...roots.keys()], ['/calendar']);
});

test('tool fails when a controller root is missing from the gateway routes', () => {
  const root = writeTree({
    [GATEWAY_YML]: gatewayYml('/auth/**'),
    'mango/demo/src/main/java/demo/NoticeController.java': controller('/notice', { className: 'NoticeController' }),
  });
  const result = spawnSync(process.execPath, [TOOL, '--root', root], { encoding: 'utf8' });
  assert.equal(result.status, 1);
  assert.match(result.stderr, /\[FAIL] Gateway routes do not cover controller roots:/);
  assert.match(result.stderr, /\/notice/);
});

test('tool passes when every controller root is routed or exempted', () => {
  const root = writeTree({
    [GATEWAY_YML]: gatewayYml('/auth/**,/notice/**'),
    'mango/demo/src/main/java/demo/NoticeController.java': controller('/notice', { className: 'NoticeController' }),
    'mango/demo/src/main/java/demo/WorkerController.java': controller('/_job', { className: 'WorkerController' }),
    'mango-pmo/baselines/gateway-route-exemptions.txt': '/_job -- worker 直连\n',
  });
  const result = spawnSync(process.execPath, [TOOL, '--root', root], { encoding: 'utf8' });
  assert.equal(result.status, 0, result.stderr);
  assert.match(result.stdout, /Gateway route coverage passed: controllers=2, gatewayPrefixes=2, exempted=1/);
});

test('repository gateway routes cover every controller root', () => {
  const result = spawnSync(process.execPath, [TOOL, '--root', REPO_ROOT], { encoding: 'utf8' });
  assert.equal(result.status, 0, result.stderr);
  assert.match(result.stdout, /^Gateway route coverage passed:/);
});
