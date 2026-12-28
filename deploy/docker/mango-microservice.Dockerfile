# syntax=docker/dockerfile:1
# 平台微服务镜像：源码内构建 jar，运行期与 scripts/docker/mango-app.Dockerfile 同基线（含中文字体）。
# 构建目标通过 buildArgs 传入：
#   APP_MODULE = maven 模块路径（例如 mango-app/microservice/mango-gateway-app）
#   APP_JAR    = 该模块产出的可执行 jar 相对路径，支持通配（例如 mango-gateway-app/target/mango-gateway-app*.jar）
#   APP_PORT   = 容器内监听端口（仅用于 EXPOSE）
ARG DOCKERHUB_PROXY=harbor.inner.yunxinbaokeji.com/docker.io
ARG RUNTIME_BASE_IMAGE=harbor.inner.yunxinbaokeji.com/library/java21-libreoffice:prod

FROM ${DOCKERHUB_PROXY}/library/maven:3.9.9-eclipse-temurin-21 AS build

ARG MAVEN_MIRROR_URL=https://nexus.inner.yunxinbaokeji.com/repository/maven-public/
ARG APP_MODULE
ARG APP_JAR

WORKDIR /workspace

COPY deploy/maven/settings.xml /root/.m2/settings.xml
COPY . .

RUN --mount=type=cache,id=mango-platform-maven-repository,target=/root/.m2/repository,sharing=locked \
    set -eu; \
    test -n "${APP_MODULE}"; \
    test -n "${APP_JAR}"; \
    mvn -B -ntp -s /root/.m2/settings.xml -f mango/pom.xml \
        -pl "${APP_MODULE}" -am -DskipTests package; \
    jar="$(ls ${APP_JAR} 2>/dev/null | grep -v '\.original$' | head -1)"; \
    test -n "${jar}"; \
    cp "${jar}" /workspace/app.jar

FROM ${RUNTIME_BASE_IMAGE}

ARG APP_JAR
ARG APP_PORT=8080

ENV SPRING_PROFILES_ACTIVE=nacos \
    MANGO_NACOS_SERVER_ADDR=127.0.0.1:8848 \
    MANGO_NACOS_CONFIG_ENABLED=false \
    JAVA_OPTS="" \
    APP_ARGS=""

WORKDIR /opt/mango

# 中文字体：与 scripts/docker/mango-app.Dockerfile 保持一致（Aspose 不走 fontconfig，两边必须同时可用）。
RUN apt-get update \
    && DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends \
        fonts-noto-cjk \
        fonts-noto-cjk-extra \
        fonts-noto-color-emoji \
        fonts-liberation \
        fonts-crosextra-carlito \
        fonts-crosextra-caladea \
        fonts-arphic-ukai \
        fonts-arphic-uming \
        fonts-wqy-microhei \
    && rm -rf /var/lib/apt/lists/*

RUN groupadd --system mango \
    && useradd --system --gid mango --create-home --home-dir /home/mango --shell /usr/sbin/nologin mango

COPY --from=build /workspace/app.jar /opt/mango/app.jar

RUN chown -R mango:mango /opt/mango

USER mango
EXPOSE ${APP_PORT}

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /opt/mango/app.jar $APP_ARGS"]
