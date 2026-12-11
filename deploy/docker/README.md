# Docker 构建脚本

本目录存放仓库级镜像脚本，**不含任何业务项目名、域名、端口或环境值**（这些由各业务仓的 `deploy/application-registry.json` 与部署引擎注入）。

## `mango-microservice.Dockerfile`

把一个 Maven 应用模块打成可部署镜像，构建参数全部来自调用方：

| 参数 | 含义 |
|---|---|
| `MAVEN_ARTIFACT_URL` / `MAVEN_SETTINGS` | 依赖来源（nexus 代理仓库）与 settings.xml |
| `APP_MODULE` | reactor 内的模块路径，例如 `mango-app/microservice/mango-gateway-app` |
| `APP_JAR` | 该模块可执行 jar 的路径（支持通配，`mango-gateway-app-*.jar`；脚本会排除 `.original`） |
| `APP_PORT` | 容器监听的 HTTP 端口 |

运行期基础镜像为 `harbor.inner.yunxinbaokeji.com/library/java21-libreoffice:prod`（含中文字体与 LibreOffice，供文件预览/转换使用），堆参数由 `JAVA_OPTS` 注入。

构建示例：

```bash
docker build -f deploy/docker/mango-microservice.Dockerfile \
  --build-arg APP_MODULE=mango-app/microservice/mango-gateway-app \
  --build-arg APP_JAR='mango-app/microservice/mango-gateway-app/target/mango-gateway-app-*.jar' \
  --build-arg APP_PORT=8080 \
  -t harbor.inner.yunxinbaokeji.com/library/mango-gateway:dev .
```

镜像入口是 `java -jar /workspace/app.jar`，不做 bootstrap；数据升级由部署引擎的 `dataUpgrade`（`mango-bootstrap`）单独执行。
