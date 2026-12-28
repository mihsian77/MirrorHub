#!/usr/bin/env bash
# 阶段 1 的编译入口：核心库和命令行都只依赖 kotlinc 与两个 kotlinx 库，不引 Gradle。
# 用法：
#   KOTLINC=/path/to/kotlinc LIBS=/path/to/jars bash build.sh
# LIBS 目录里需要有 kotlinx-coroutines-core-jvm、kotlinx-serialization-core-jvm、
# kotlinx-serialization-json-jvm 三个 jar。
set -euo pipefail
cd "$(dirname "$0")"

KOTLINC=${KOTLINC:-kotlinc}
LIBS=${LIBS:-}
OUT=${OUT:-build}
# kotlinc 默认只给 256M 堆，核心测试编译会 OOM；未显式指定时给足堆空间。
export JAVA_OPTS="${JAVA_OPTS:--Xmx2g}"

if [ ! -x "$KOTLINC" ] && ! command -v "$KOTLINC" >/dev/null 2>&1; then
  echo "找不到 kotlinc，用 KOTLINC=/path/to/kotlinc 指定" >&2
  exit 1
fi
if [ -z "$LIBS" ]; then
  echo "用 LIBS=/path/to/jars 指定依赖目录" >&2
  exit 1
fi

KOTLIN_HOME=$(dirname "$(dirname "$(readlink -f "$KOTLINC")")")
SER_PLUGIN="$KOTLIN_HOME/lib/kotlinx-serialization-compiler-plugin.jar"
if [ ! -f "$SER_PLUGIN" ]; then
  SER_PLUGIN="$KOTLIN_HOME/lib/kotlin-serialization-compiler-plugin.jar"
fi
if [ ! -f "$SER_PLUGIN" ]; then
  echo "找不到序列化编译器插件，检查 $KOTLIN_HOME/lib" >&2
  exit 1
fi

STDLIB="$KOTLIN_HOME/lib/kotlin-stdlib.jar"
if [ ! -f "$STDLIB" ]; then
  echo "找不到 kotlin-stdlib.jar，检查 $KOTLIN_HOME/lib" >&2
  exit 1
fi
CP=$(find "$LIBS" -maxdepth 1 -name '*.jar' | sort | tr '\n' ':')"$STDLIB"
mkdir -p "$OUT/classes" "$OUT/test-classes"

echo "== 编译 core + cli"
# shellcheck disable=SC2046
"$KOTLINC" $(find core/src cli/src -name '*.kt' | sort) \
  -cp "$CP" -Xplugin="$SER_PLUGIN" -d "$OUT/classes"

echo "== 编译测试"
# shellcheck disable=SC2046
"$KOTLINC" $(find core/src tests/src -name '*.kt' | sort) \
  -cp "$CP" -Xplugin="$SER_PLUGIN" -d "$OUT/test-classes"

echo "== 跑测试"
java -cp "$OUT/test-classes:$OUT/classes:$CP" com.mirrorhub.android.TestMainKt

echo "== 打包 cli"
# shellcheck disable=SC2046
"$KOTLINC" $(find core/src cli/src -name '*.kt' | sort) \
  -cp "$CP" -Xplugin="$SER_PLUGIN" -include-runtime -d "$OUT/mirrorhub-cli.jar"
echo "产物: $OUT/mirrorhub-cli.jar（运行时仍需把 kotlinx jar 放进 classpath）"
