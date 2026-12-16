#!/usr/bin/env python3
"""Kompilyatorsiz oddiy tekshiruv: string kalitlari, qavslar, ichki importlar, modul bog'lanishi."""
import re, sys, pathlib
root = pathlib.Path(__file__).resolve().parent.parent
errs = []

# 1) strings: uchala tilda bir xil kalitlar, apostrof escape
keys = {}
for d in ("values", "values-ru", "values-en"):
    t = (root / f"core/src/main/res/{d}/strings.xml").read_text(encoding="utf-8")
    names = re.findall(r'<string name="(\w+)">(.*?)</string>', t)
    keys[d] = {n for n, _ in names}
    for n, v in names:
        if re.search(r"(?<!\\)'", v):
            errs.append(f"{d}: '{n}' ichida escape qilinmagan apostrof")
base = keys["values"]
for d, k in keys.items():
    if k != base:
        errs.append(f"{d}: kalitlar farqi {sorted(k ^ base)}")

# 2) kotlin fayllar
kt = list(root.rglob("*.kt"))
decl = set()
for f in kt:
    txt = f.read_text(encoding="utf-8")
    pkg = re.search(r"^package ([\w.]+)", txt, re.M)
    for m in re.finditer(r"^\s*(?:private |internal |public |data |sealed |enum |abstract |annotation )*(?:class|object|interface|fun|val|var|typealias)\s+(?:<[^>]+>\s*)?(?:[\w.]+\.)?(\w+)", txt, re.M):
        decl.add((pkg.group(1) if pkg else "", m.group(1)))
pkgs = {p for p, _ in decl}
for f in kt:
    txt = f.read_text(encoding="utf-8")
    rel = f.relative_to(root)
    code = re.sub(r'"""[\s\S]*?"""', '""', txt)
    code = re.sub(r'"(?:\\.|[^"\\\n])*"', '""', code)
    code = re.sub(r"'(?:\\.|[^'\\\n])'", "''", code)
    code = re.sub(r"//.*", "", code)
    code = re.sub(r"/\*[\s\S]*?\*/", "", code)
    for a, b in ("{}", "()", "[]"):
        if code.count(a) != code.count(b):
            errs.append(f"{rel}: '{a}{b}' muvozanati buzilgan ({code.count(a)}/{code.count(b)})")
    for m in re.finditer(r"CoreR\.string\.(\w+)|(?<![\w.])R\.string\.(\w+)", txt):
        k = m.group(1) or m.group(2)
        if k not in base:
            errs.append(f"{rel}: yo'q string kaliti '{k}'")
    for m in re.finditer(r"^import (uz\.assistent\.[\w.]+?)(?: as \w+)?$", txt, re.M):
        full = m.group(1)
        pkg, _, name = full.rpartition(".")
        if pkg in ("uz.assistent.core", "uz.assistent.app") and name == "R":
            continue
        if (pkg, name) not in decl:
            errs.append(f"{rel}: import topilmadi {full}")

# 3) settings.gradle'dagi modullar mavjudmi
st = (root / "settings.gradle.kts").read_text()
for m in re.findall(r'":([\w-]+)"', st):
    if not (root / m / "build.gradle.kts").exists():
        errs.append(f"modul papkasi yo'q: {m}")
app = (root / "app/build.gradle.kts").read_text()
for m in re.findall(r'project\(":([\w-]+)"\)', app):
    if m not in st:
        errs.append(f"app dependency settings'da yo'q: {m}")

# 4) catalog: ishlatilgan libs.* aniqlanganmi
cat = (root / "gradle/libs.versions.toml").read_text()
libs = {l.replace("-", ".") for l in re.findall(r"^([\w-]+) = \{ module", cat, re.M)}
plugins = {l.replace("-", ".") for l in re.findall(r"^([\w-]+) = \{ id", cat, re.M)}
for f in root.rglob("build.gradle.kts"):
    t = f.read_text()
    for m in re.findall(r"libs\.plugins\.([\w.]+)", t):
        if m not in plugins: errs.append(f"{f.relative_to(root)}: noma'lum plugin libs.plugins.{m}")
    for m in re.findall(r"libs\.(?!plugins)([\w.]+)", t):
        if m not in libs and m not in {"versions"}: errs.append(f"{f.relative_to(root)}: noma'lum libs.{m}")

print("\n".join(errs) if errs else "Statik tekshiruv: xato topilmadi")
sys.exit(1 if errs else 0)
