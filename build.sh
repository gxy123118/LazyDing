#!/usr/bin/env bash
# LazyDing 一键打包脚本
#
#   ./build.sh               只打定时打卡功能（不需要极光推送凭证）
#   ./build.sh --with-push   额外包含"兜底远程控制"，交互输入极光 AppKey / Master Secret
#
# 也可以用环境变量免交互：
#   JPUSH_APPKEY=xxx JPUSH_MASTER_SECRET=yyy ./build.sh --with-push

set -euo pipefail
cd "$(dirname "$0")"
ROOT="$(pwd)"

WITH_PUSH=0
for arg in "$@"; do
  case "$arg" in
    --with-push) WITH_PUSH=1 ;;
    -h|--help) sed -n '2,9p' "$0"; exit 0 ;;
    *) echo "未知参数: $arg（可用：--with-push / --help）"; exit 1 ;;
  esac
done

info() { printf '\033[36m==>\033[0m %s\n' "$*"; }
fail() { printf '\033[31m错误:\033[0m %s\n' "$*" >&2; exit 1; }

# ---------- 1. JDK ----------
if [ -z "${JAVA_HOME:-}" ] || [ ! -x "${JAVA_HOME}/bin/javac" ]; then
  for candidate in \
    /opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home \
    /opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home \
    /usr/local/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home \
    /usr/lib/jvm/java-17-openjdk-amd64 \
    /usr/lib/jvm/java-17-openjdk; do
    if [ -x "$candidate/bin/javac" ]; then JAVA_HOME="$candidate"; break; fi
  done
fi
if [ -z "${JAVA_HOME:-}" ] && [ -x /usr/libexec/java_home ]; then
  JAVA_HOME="$(/usr/libexec/java_home -v 17 2>/dev/null || true)"
fi
[ -n "${JAVA_HOME:-}" ] && [ -x "${JAVA_HOME}/bin/javac" ] || fail "找不到 JDK 17+。安装后设置 JAVA_HOME，macOS 可用：brew install openjdk@17"
export JAVA_HOME
info "JDK: $("$JAVA_HOME/bin/java" -version 2>&1 | head -1)"

# ---------- 2. Android SDK ----------
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [ -z "$SDK" ] && [ -f local.properties ]; then
  SDK="$(grep -E '^sdk\.dir=' local.properties | cut -d= -f2- || true)"
fi
if [ -z "$SDK" ]; then
  for candidate in "$HOME/Library/Android/sdk" "$HOME/Android/Sdk"; do
    if [ -d "$candidate" ]; then SDK="$candidate"; break; fi
  done
fi
[ -n "$SDK" ] && [ -d "$SDK" ] || fail "找不到 Android SDK。设置 ANDROID_HOME，或在项目根目录 local.properties 写 sdk.dir=<路径>"
if ! grep -q '^sdk\.dir=' local.properties 2>/dev/null; then
  printf 'sdk.dir=%s\n' "$SDK" > local.properties
fi
export ANDROID_HOME="$SDK"
export ANDROID_SDK_ROOT="$SDK"
info "Android SDK: $SDK"

# ---------- 3. 极光推送凭证（可选） ----------
HAS_PUSH=0
if [ "$WITH_PUSH" = "1" ]; then
  APPKEY="${JPUSH_APPKEY:-}"
  SECRET="${JPUSH_MASTER_SECRET:-}"
  if [ -z "$APPKEY" ]; then read -r -p "极光 AppKey: " APPKEY; fi
  if [ -z "$SECRET" ]; then read -r -p "极光 Master Secret: " SECRET; fi
  [ -n "$APPKEY" ] && [ -n "$SECRET" ] || fail "AppKey / Master Secret 不能为空"
  if [ -f keystore.properties ]; then
    TMP="$(mktemp)"
    grep -vE '^(appKey|masterSecret)=' keystore.properties > "$TMP" || true
    { printf 'appKey=%s\n' "$APPKEY"; printf 'masterSecret=%s\n' "$SECRET"; cat "$TMP"; } > keystore.properties
    rm -f "$TMP"
  else
    printf 'appKey=%s\nmasterSecret=%s\n' "$APPKEY" "$SECRET" > keystore.properties
  fi
  HAS_PUSH=1
  info "已写入极光推送凭证到 keystore.properties（该文件已被 .gitignore 排除）"
elif [ -f keystore.properties ] && grep -qE '^appKey=.+' keystore.properties; then
  HAS_PUSH=1
  info "检测到已有 keystore.properties，本次会包含远程控制功能"
else
  info "未提供推送凭证：本次构建只含定时打卡（远程控制不可用，不影响日常打卡）"
fi

# ---------- 4. 构建 ----------
[ -x gradlew ] || chmod +x gradlew
info "开始构建（首次会下载 Gradle 和依赖，可能需要几分钟）..."
./gradlew assembleRelease --console=plain

APK="$ROOT/app/build/outputs/apk/release/app-release.apk"
[ -f "$APK" ] || fail "构建结束但没找到 APK: $APK"
echo
info "打包完成"
echo "  APK  : $APK"
echo "  大小 : $(du -h "$APK" | cut -f1)"
if [ "$HAS_PUSH" = "1" ]; then
  echo "  功能 : 定时打卡 + 兜底远程控制"
else
  echo "  功能 : 定时打卡（未包含远程控制）"
fi
