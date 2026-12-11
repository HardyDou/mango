# Maven 构建设置

`settings.xml` 提供构建期依赖来源（nexus 代理仓库 + 发布仓库），供 Docker 构建与服务端构建复用；文件内**不含口令**，用户名/口令由部署环境注入（`MAVEN_USER` / `MAVEN_PASSWORD` 或 CI secret）。

```bash
mvn -s deploy/maven/settings.xml -B -pl <module> -am -DskipTests package
```

镜像构建把该文件复制进构建阶段（见 `deploy/docker/mango-microservice.Dockerfile` 的 `MAVEN_SETTINGS` 参数）；本地开发默认使用 `~/.m2/settings.xml`，不需要此文件。
