#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把上级主仓库的核心文件导出到 public-src/ 并去掉注释。

用法（在上层主仓库任意位置）:
    "E:/Program Files/Python314/python.exe" public-src/tools/export.py

导出范围: src/、res/ 两个目录, 以及下列顶层文件。
  重复运行会清空并重建 src/、res/，顶层文件直接覆盖；
  .git/、.gitignore、tools/ 不参与覆盖。
"""
import os
import re
import shutil
import sys
from pathlib import Path

OUT = Path(__file__).resolve().parents[1]
SRC = OUT.parent

DIRS = ["src", "res"]
FILES = [
    "AndroidManifest.xml",
    "project.properties",
    "proguard-project.txt",
    "build.xml",
    "build.sh",
    "build.bat",
    "clean_build.sh",
    "clean_build.bat",
    "build_release.sh",
    "build_release.bat",
]
BINARY_EXT = {".png", ".jpg", ".jpeg", ".webp", ".gif", ".ico", ".ogg", ".mp3", ".ttf", ".otf"}


def read_text(path):
    data = path.read_bytes()
    for enc in ("utf-8-sig", "utf-8", "gb18030"):
        try:
            return data.decode(enc)
        except UnicodeDecodeError:
            continue
    return data.decode("utf-8", "replace")


def tidy(text):
    text = text.replace("\r\n", "\n").replace("\r", "\n")
    lines = [ln.rstrip() for ln in text.split("\n")]
    out = []
    blank = 0
    for ln in lines:
        if not ln.strip():
            blank += 1
            if blank <= 1:
                out.append("")
        else:
            blank = 0
            out.append(ln)
    while out and out[0] == "":
        out.pop(0)
    while out and out[-1] == "":
        out.pop()
    return "\n".join(out) + "\n"


def strip_java(text):
    """按字面量感知的方式去掉 Java 的 // 与 /* */ 注释，字符串/字符常量原样保留。"""
    text = text.replace("\r\n", "\n").replace("\r", "\n")
    out = []
    i = 0
    n = len(text)
    while i < n:
        c = text[i]
        nxt = text[i + 1] if i + 1 < n else ""
        if c == "/" and nxt == "/":
            i += 2
            while i < n and text[i] != "\n":
                i += 1
            continue
        if c == "/" and nxt == "*":
            j = text.find("*/", i + 2)
            end = n if j < 0 else j
            body = text[i:end]
            nl = body.count("\n")
            out.append("\n" * nl if nl else " ")
            i = n if j < 0 else j + 2
            continue
        if c == '"' or c == "'":
            quote = c
            out.append(c)
            i += 1
            while i < n:
                ch = text[i]
                out.append(ch)
                i += 1
                if ch == "\\" and i < n:
                    out.append(text[i])
                    i += 1
                elif ch == quote:
                    break
            continue
        out.append(c)
        i += 1
    return tidy("".join(out))


def strip_xml(text):
    return tidy(re.sub(r"<!--.*?-->", "", text, flags=re.S))


def strip_properties(text):
    out = []
    for ln in text.replace("\r\n", "\n").replace("\r", "\n").split("\n"):
        s = ln.lstrip()
        if s.startswith("#") or s.startswith("!"):
            continue
        out.append(ln.rstrip())
    return tidy("\n".join(out))


def strip_shell(text):
    lines = text.replace("\r\n", "\n").replace("\r", "\n").split("\n")
    out = []
    for idx, ln in enumerate(lines):
        if idx > 0 and ln.lstrip().startswith("#"):
            continue
        out.append(ln.rstrip())
    return tidy("\n".join(out))


def strip_bat(text):
    lines = text.replace("\r\n", "\n").replace("\r", "\n").split("\n")
    out = []
    for ln in lines:
        s = ln.lstrip().lower()
        if s.startswith("rem ") or s == "rem" or s.startswith("@rem ") or s.startswith("::"):
            continue
        out.append(ln.rstrip())
    return tidy("\n".join(out))


def strip_by_ext(path, text):
    ext = path.suffix.lower()
    if ext == ".java":
        return strip_java(text)
    if ext == ".xml":
        return strip_xml(text)
    if ext == ".sh":
        return strip_shell(text)
    if ext == ".bat":
        return strip_bat(text)
    if ext in (".properties", ".txt"):
        return strip_properties(text)
    return tidy(text)


SECRET_PATTERNS = [
    (re.compile(r'public static final String RAINY_API_KEY = "[^"]*";'),
     'public static final String RAINY_API_KEY = null;'),
    (re.compile(r'conn\.setRequestProperty\("Authorization", "Bearer " \+ RAINY_API_KEY\);'),
     'if (RAINY_API_KEY != null) conn.setRequestProperty("Authorization", "Bearer " + RAINY_API_KEY);'),
]


def sanitize(rel, text):
    if rel.replace("\\", "/").endswith("com/crmusic/legacy/api/ApiClient.java"):
        for pat, repl in SECRET_PATTERNS:
            text = pat.sub(lambda m: repl, text)
    return text


def export_file(src, dst):
    dst.parent.mkdir(parents=True, exist_ok=True)
    if src.suffix.lower() in BINARY_EXT:
        shutil.copy2(src, dst)
        return 0, 0
    raw = read_text(src)
    stripped = strip_by_ext(src, raw)
    rel = src.relative_to(SRC).as_posix()
    stripped = sanitize(rel, stripped)
    dst.write_bytes(stripped.encode("utf-8"))
    return len(raw), len(stripped)


def main():
    if not SRC.is_dir() or not (SRC / "src").is_dir():
        print("源目录不正确: %s" % SRC)
        return 1
    before_total = 0
    after_total = 0
    files = 0
    for d in DIRS:
        target = OUT / d
        if target.exists():
            shutil.rmtree(target)
        root = SRC / d
        for dirpath, _, names in os.walk(root):
            for name in sorted(names):
                p = Path(dirpath) / name
                if not p.is_file():
                    continue
                rel = p.relative_to(SRC)
                dst = OUT / rel
                b, a = export_file(p, dst)
                before_total += b
                after_total += a
                files += 1
    for name in FILES:
        p = SRC / name
        if not p.is_file():
            print("跳过缺失文件: %s" % name)
            continue
        b, a = export_file(p, OUT / name)
        before_total += b
        after_total += a
        files += 1
    print("已导出 %d 个文件 -> %s" % (files, OUT))
    print("文本字节: %d -> %d (减少 %.1f%%)" % (
        before_total, after_total,
        (1 - after_total / before_total) * 100 if before_total else 0))
    return 0


if __name__ == "__main__":
    sys.exit(main())
