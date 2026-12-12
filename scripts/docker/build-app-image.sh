#!/usr/bin/env bash
# 为一个应用模块构建运行镜像（复用 scripts/docker/mango-app.Dockerfile 的中文字体基线）。
#
# 用法（在仓库根目录执行）：
#   scripts/docker/build-app-image.sh mango-platform-app
#   scripts/docker/build-app-image.sh mango-platform-app 1.17.2 harbor.inner.yunxinbaokeji.com/mango
#
# 镜像名默认 <app>:<tag>，tag 默认 local；第三个参数是仓库前缀（推送前带上）。
# 要求该 app 已经 package 出可执行 jar：mvn -pl <app> -am package -DskipTests
set -euo pipefail

APP="${1:-}"
TAG="${2:-local}"
REGISTRY="${3:-}"

if [ -z "$APP" ]; then
  echo "用法: $0 <app 目录名，例如 mango-platform-app> [tag] [registry/路径]" >&2
  exit 1
fi

root="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$root"

app_dir="$(find mango/mango-app -maxdepth 3 -type d -name "$APP" | head -1)"
if [ -z "$app_dir" ]; then
  echo "找不到应用模块目录: mango/mango-app/**/$APP" >&2
  exit 1
fi

# 取可执行 jar；排除 sources/javadoc 之类。
jar="$(find "$app_dir/target" -maxdepth 1 -name "${APP}-*.jar" \
  ! -name '*-sources.jar' ! -name '*-javadoc.jar' 2>/dev/null | sort | tail -1)"
if [ -z "$jar" ]; then
  echo "找不到 ${APP} 的可执行 jar，请先执行: mvn -pl ${app_dir#mango/} -am package -DskipTests" >&2
  exit 1
fi

# 端口从 application.yml 的占位默认值里取，取不到就用 8080。
port="$(sed -n 's/.*MANGO_[A-Z_]*_PORT:\([0-9][0-9]*\)}.*/\1/p' "$app_dir/src/main/resources/application.yml" 2>/dev/null | head -1 || true)"
port="${port:-8080}"

image="${REGISTRY:+$REGISTRY/}${APP}:${TAG}"
echo "building $image  (jar=$jar, port=$port)"

docker build \
  -f scripts/docker/mango-app.Dockerfile \
  --build-arg "JAR_FILE=$jar" \
  --build-arg "APP_PORT=$port" \
  -t "$image" \
  .

echo "done: $image"
