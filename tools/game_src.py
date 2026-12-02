#!/usr/bin/env python3
"""查原版 / NeoForge 的源码、数据标签与客户端资源。

Gradle 把反编译产物放在 `~/.gradle/caches/neoformruntime/intermediate_results/`，
文件名带内容 hash（同一目录可能并存多份），且**源码 / 服务端数据 / 客户端资源在三份
不同的 jar 里**。手工找容易踩三个坑：路径不在依赖缓存里、`ls | head -1` 可能挑到
过期那份、解压后的绝对路径在 Git Bash 下还需要换算。

用法（在仓库根目录）：

    python tools/game_src.py java  net/minecraft/world/level/block/BushBlock.java
    python tools/game_src.py tag   minecraft:dirt
    python tools/game_src.py model minecraft:block/grass_block
    python tools/game_src.py asset minecraft:blockstates/grass_block.json
    python tools/game_src.py list

行为：按 mtime 选**最新**的一份产物，解压到 `build/tmp/game-src/`，打印绝对路径；
`tag` / `model` / `asset` 会把文件内容一并打出来（都很小）。每次都播报选中的 jar
与生成时间 —— 读到过期代码是最难发现的错，别让它静默发生。

约定：
- `java` 用 `sourcesAndCompiledWithNeoForge_*`（**已含 NeoForge 补丁**；纯 vanilla
  反编译里看不到 `canSustainPlant` 这类注入）。
- `tag` 用 `extractServer_*`（`data/<ns>/tags/{block,item}/…`）。
- `model` / `asset` 用 `stripClient_*_resourcesOutput`（`assets/…`）。
"""

from __future__ import annotations

import sys
import time
import zipfile
from pathlib import Path

CACHE = Path.home() / ".gradle" / "caches" / "neoformruntime" / "intermediate_results"
OUT = Path("build") / "tmp" / "game-src"

# kind -> (glob, 说明)
JARS = {
    "java": ("sourcesAndCompiledWithNeoForge_*_output.jar", "Java 源码（含 NeoForge 补丁）"),
    "tag": ("extractServer_*_output.jar", "服务端数据（标签 / 战利品表 / 配方）"),
    "model": ("stripClient_*_resourcesOutput.jar", "客户端资源（模型 / 方块状态）"),
    "asset": ("stripClient_*_resourcesOutput.jar", "客户端资源（任意 assets 文件）"),
}


def newest(kind: str) -> Path | None:
    pattern, _ = JARS[kind]
    found = sorted(CACHE.glob(pattern), key=lambda p: p.stat().st_mtime, reverse=True)
    return found[0] if found else None


def require_jar(kind: str) -> Path:
    jar = newest(kind)
    if jar is None:
        raise SystemExit(
            f"找不到 {kind} 的反编译产物（{JARS[kind][0]}）。\n"
            "这些 jar 由 Gradle 懒生成：先跑一次 `./gradlew compileJava` 再来。"
        )
    return jar


def extract(kind: str, entry: str) -> tuple[Path, Path]:
    """把 jar 内条目解压到缓存目录，返回 (jar, 解压后的绝对路径)。"""
    jar = require_jar(kind)
    dest = OUT / kind / entry
    if not dest.exists() or dest.stat().st_mtime < jar.stat().st_mtime:
        dest.parent.mkdir(parents=True, exist_ok=True)
        with zipfile.ZipFile(jar) as zf:
            try:
                data = zf.read(entry)
            except KeyError:
                raise FileNotFoundError(entry) from None
        dest.write_bytes(data)
    return jar, dest.resolve()


def report(jar: Path) -> None:
    stamp = time.strftime("%Y-%m-%d %H:%M", time.localtime(jar.stat().st_mtime))
    print(f"[game-src] jar: {jar.name}  (生成于 {stamp})")


def show(path: Path, limit: int = 200) -> None:
    text = path.read_text(encoding="utf-8", errors="replace")
    lines = text.splitlines()
    for line in lines[:limit]:
        print(line)
    if len(lines) > limit:
        print(f"...（{len(lines)} 行，只显示前 {limit} 行；完整内容见上面的路径）")


def main(argv: list[str]) -> int:
    if len(argv) < 2 or argv[1] in ("-h", "--help"):
        print(__doc__)
        return 0

    kind = argv[1]
    if kind == "list":
        for key, (_pattern, desc) in JARS.items():
            jar = newest(key)
            stamp = (time.strftime("%Y-%m-%d %H:%M", time.localtime(jar.stat().st_mtime))
                     if jar else "缺失")
            print(f"{key:6s} {desc:36s} {stamp}  {jar.name if jar else '-'}")
        return 0

    if kind not in JARS:
        raise SystemExit(f"未知类型 {kind!r}；可选：{', '.join(JARS)}、list")
    if len(argv) < 3:
        raise SystemExit(f"用法：python tools/game_src.py {kind} <路径或 id>")

    raw = argv[2]

    if kind == "java":
        entry = raw.lstrip("/").replace("\\", "/")
        try:
            jar, path = extract(kind, entry)
        except FileNotFoundError:
            raise SystemExit(f"源码 jar 里没有 {entry}（注意大小写与完整路径）") from None
        report(jar)
        print(path)
        return 0

    # 标签与资源用命名空间 id；缺省命名空间补 minecraft
    if ":" in raw:
        ns, _, rest = raw.partition(":")
    else:
        ns, rest = "minecraft", raw
    rest = rest.lstrip("/")
    if not rest:
        raise SystemExit(f"需要命名空间 id（如 minecraft:dirt），收到 {raw!r}")

    if kind == "tag":
        for folder in ("block", "item"):
            entry = f"data/{ns}/tags/{folder}/{rest}.json"
            try:
                jar, path = extract(kind, entry)
            except FileNotFoundError:
                continue
            report(jar)
            print(path)
            print("-" * 60)
            show(path)
            return 0
        raise SystemExit(f"找不到标签 {raw}（试过 tags/block 与 tags/item）")

    if kind == "model":
        rest = rest.removesuffix(".json")
        if not rest.startswith(("models/", "blockstates/")):
            rest = "models/" + rest
        entry = f"assets/{ns}/{rest}.json"
    else:  # asset：按 assets/<ns>/ 下的完整相对路径
        entry = f"assets/{ns}/{rest}"

    try:
        jar, path = extract(kind, entry)
    except FileNotFoundError:
        raise SystemExit(f"资源 jar 里没有 {entry}") from None
    report(jar)
    print(path)
    print("-" * 60)
    show(path)
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
