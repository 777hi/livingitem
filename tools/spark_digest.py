#!/usr/bin/env python3
"""Spark .sparkprofile 摘要工具：自动找 libs/spark-*.jar 并运行 tools/SparkDigest.java。"""

from __future__ import annotations

import os
import re
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
USAGE = """用法: python tools/spark_digest.py <profile.sparkprofile> [选项]
  --thread <name>    分析哪个线程（默认 Server thread；找不到时用第一个线程）
  --top <n>          每个排行榜的条数（默认 25）
  --focus <regex>    专项帧正则（默认 living_item|com\\.qiqi\\.li）
  --children <regex> 打印匹配帧的直接子调用汇总
  --paths <regex>    打印匹配帧的祖先调用链汇总
  --depth <n>        --paths 的调用链深度（默认 8）
  --per-window       额外打印每个时间窗口的 top 帧
  --packages <n>     包名 self 排行条数（默认 15；0 关闭）
  -h, --help         显示本帮助"""


def _version_key(path: Path) -> tuple[tuple[int, ...], str]:
    nums = tuple(int(x) for x in re.findall(r"\d+", path.name))
    return nums, path.name


def _find_java() -> str | None:
    java = shutil.which("java")
    if java:
        return java
    java_home = os.environ.get("JAVA_HOME")
    if java_home:
        candidate = Path(java_home) / "bin" / ("java.exe" if os.name == "nt" else "java")
        if candidate.is_file():
            return str(candidate)
    return None


def main(argv: list[str]) -> int:
    if not argv or argv[0] in {"-h", "--help"}:
        print(USAGE)
        return 0
    jars = sorted((ROOT / "libs").glob("spark-*.jar"))
    if not jars:
        print(
            "[spark_digest] 找不到 spark jar：请把 spark 的 NeoForge jar 放到 libs/（例如 libs/spark-1.10.124-neoforge.jar）",
            file=sys.stderr,
        )
        return 2
    jar = max(jars, key=_version_key)
    java = _find_java()
    if not java:
        print("[spark_digest] 找不到 java 可执行文件，请确认 JDK 在 PATH 中（需要 Java 21+）", file=sys.stderr)
        return 2
    source = ROOT / "tools" / "SparkDigest.java"
    print(f"[spark_digest] 使用 {jar.relative_to(ROOT)}", file=sys.stderr)
    cmd = [java, "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8", "-cp", str(jar), str(source), *argv]
    return subprocess.call(cmd)


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))