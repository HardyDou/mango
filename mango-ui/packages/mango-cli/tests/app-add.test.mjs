import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { existsSync, mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import test from 'node:test';

const packageRoot = join(dirname(fileURLToPath(import.meta.url)), '..');
const cli = join(packageRoot, 'src/index.mjs');

const backendPom = `<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0">
    <modelVersion>4.0.0</modelVersion>
    <groupId>com.example.mango</groupId>
    <artifactId>demo-backend</artifactId>
    <version>\${revision}</version>
    <packaging>pom</packaging>
    <modules>
        <module>app</module>
        <!-- mango-cli:business-modules:start -->
        <module>modules/order</module>
<!-- mango-cli:business-modules:end -->
        <module>architecture-verification</module>
    </modules>
</project>
`;

function createProject(root) {
  mkdirSync(join(root, 'backend/modules/order/order-starter/src/main/resources/META-INF/mango'), {
    recursive: true,
  });
  writeFileSync(
    join(root, 'mango.config.json'),
    `${JSON.stringify(
      {
        project: 'demo',
        preset: 'full',
        topology: 'microservice',
        basePackage: 'com.example.mango',
        groupId: 'com.example.mango',
        projectVersion: '1.0.0-SNAPSHOT',
      },
      null,
      2,
    )}\n`,
  );
  writeFileSync(
    join(root, 'mango.dev.json'),
    `${JSON.stringify(
      {
        version: 1,
        apps: {
          backend: {
            type: 'spring-boot-maven',
            processMode: 'runtime',
            lifecycleKey: 'demo-backend',
            cwd: 'backend',
            pom: 'app/pom.xml',
            goal: 'org.springframework.boot:spring-boot-maven-plugin:3.5.14:run',
            portEnv: 'MANGO_BACKEND_PORT',
            port: 5555,
            health: '/actuator/health',
            args: ['--server.port=${port}'],
          },
        },
        groups: { default: ['backend'] },
      },
      null,
      2,
    )}\n`,
  );
  mkdirSync(join(root, 'backend/app'), { recursive: true });
  writeFileSync(join(root, 'backend/pom.xml'), backendPom);
  writeFileSync(join(root, 'backend/app/pom.xml'), '<project><artifactId>demo-app</artifactId></project>\n');
  writeFileSync(
    join(root, 'backend/modules/order/order-starter/src/main/resources/META-INF/mango/module.properties'),
    'module-name=order\nmodule-path=order\n',
  );
}

function runAppAdd(root, args) {
  return spawnSync(process.execPath, [cli, 'app', 'add', ...args], {
    cwd: root,
    encoding: 'utf8',
    timeout: 60_000,
  });
}

test('app add generates an app module and wires pom, manifest and module-service', { timeout: 120_000 }, () => {
  const root = mkdtempSync(join(tmpdir(), 'mango-app-add-'));
  try {
    createProject(root);

    const result = runAppAdd(root, ['order-service', '--module', 'order', '--port', '5561']);
    assert.equal(result.status, 0, `${result.stdout}\n${result.stderr}`);

    const appDir = join(root, 'backend/apps/order-service');
    assert.equal(existsSync(join(appDir, 'pom.xml')), true);
    assert.equal(existsSync(join(appDir, 'src/main/java/com/example/mango/OrderServiceApplication.java')), true);
    const pom = readFileSync(join(appDir, 'pom.xml'), 'utf8');
    assert.match(pom, /<artifactId>order-service<\/artifactId>/u);
    assert.match(pom, /<relativePath>\.\.\/\.\.\/pom\.xml<\/relativePath>/u);
    assert.match(pom, /<artifactId>order-starter<\/artifactId>/u);
    assert.match(pom, /<skip>false<\/skip>/u);

    const yml = readFileSync(join(appDir, 'src/main/resources/application.yml'), 'utf8');
    assert.match(yml, /name: order-service/u);
    assert.match(yml, /MANGO_ORDER_SERVICE_PORT/u);
    assert.match(yml, /enabled: true/u);
    assert.match(
      yml,
      /bootstrap:\n    control:\n      url: \$\{MANGO_BOOTSTRAP_CONTROL_URL:\}\n      username: \$\{MANGO_BOOTSTRAP_CONTROL_USERNAME:root\}\n      password: \$\{MANGO_BOOTSTRAP_CONTROL_PASSWORD:\}/u,
    );
    assert.match(yml, /microservice:\n    token: \$\{MANGO_INTERNAL_CALL_TOKEN:\}/u);
    assert.match(yml, /mango-platform-app: http:\/\/mango-platform-app:8081/u);
    assert.match(
      yml,
      /mango\.persistence\.datasources\.<name>\..* \+ mango\.persistence\.modules\.<module>\.datasource=<name>/u,
    );
    assert.doesNotMatch(yml, /persistence\.module-service/u);
    assert.match(yml, /authorization:/u);

    const backendPomText = readFileSync(join(root, 'backend/pom.xml'), 'utf8');
    assert.match(backendPomText, /<module>apps\/order-service<\/module>/u);

    const manifest = JSON.parse(readFileSync(join(root, 'mango.dev.json'), 'utf8'));
    assert.equal(manifest.apps['order-service'].pom, 'apps/order-service/pom.xml');
    assert.equal(manifest.apps['order-service'].port, 5561);
    assert.equal(manifest.apps['order-service'].portEnv, 'MANGO_ORDER_SERVICE_PORT');
    assert.deepEqual(manifest.groups.default, ['backend', 'order-service']);

    const properties = readFileSync(
      join(root, 'backend/modules/order/order-starter/src/main/resources/META-INF/mango/module.properties'),
      'utf8',
    );
    assert.match(properties, /^module-service=order-service$/mu);
  } finally {
    rmSync(root, { recursive: true, force: true });
  }
});

test('app add rejects names that collide with an existing module artifact', { timeout: 120_000 }, () => {
  const root = mkdtempSync(join(tmpdir(), 'mango-app-add-collision-'));
  try {
    createProject(root);
    mkdirSync(join(root, 'backend/modules/order/order-api'), { recursive: true });
    writeFileSync(
      join(root, 'backend/modules/order/order-api/pom.xml'),
      '<project><artifactId>order-api</artifactId></project>\n',
    );
    const result = runAppAdd(root, ['order-api', '--module', 'order']);
    assert.notEqual(result.status, 0);
    assert.match(`${result.stdout}${result.stderr}`, /collides with existing Maven artifact/u);
    assert.equal(existsSync(join(root, 'backend/apps/order-api')), false);
  } finally {
    rmSync(root, { recursive: true, force: true });
  }
});

test('app add rejects a port already used by another app', { timeout: 120_000 }, () => {
  const root = mkdtempSync(join(tmpdir(), 'mango-app-add-port-'));
  try {
    createProject(root);
    const result = runAppAdd(root, ['order-service', '--module', 'order', '--port', '5555']);
    assert.notEqual(result.status, 0);
    assert.match(`${result.stdout}${result.stderr}`, /already used by another app/u);
  } finally {
    rmSync(root, { recursive: true, force: true });
  }
});
