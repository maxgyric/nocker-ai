#!/usr/bin/env python3
"""Remap decompiled Fabric mod sources from intermediary names to Yarn names.

Usage: remap.py <mappings> <src_dir_in> <src_dir_out>
  <mappings> is either a Yarn tiny v2 file (mappings.tiny, intermediary -> named)
  or a directory of Enigma .mapping files (Yarn repo checkout).

Intermediary method_/field_/comp_/class_ numbers are globally unique, so a
token-level replacement is safe. Imports and fully-qualified names are
resolved through the full class path map. When two imports would end up with
the same simple name, the later one is dropped and its uses are written fully
qualified.
"""
import os
import re
import sys
from pathlib import Path

classes = {}  # 'net/minecraft/class_1297$class_5529' -> 'net/minecraft/entity/Entity$RemovalReason'
members = {}  # 'method_123' / 'field_1' / 'comp_5' -> name
MEMBER = re.compile(r"(method|field|comp)_\d+")


def load_tiny(path):
    with open(path, encoding="utf-8") as fh:
        header = fh.readline().rstrip("\n").split("\t")
        ns = header[3:]
        i_idx, n_idx = ns.index("intermediary"), ns.index("named")
        for line in fh:
            line = line.rstrip("\n")
            depth = len(line) - len(line.lstrip("\t"))
            parts = line.lstrip("\t").split("\t")
            if depth == 0 and parts[0] == "c":
                names = parts[1:]
                classes[names[i_idx]] = names[n_idx] or names[i_idx]
            elif depth == 1 and parts[0] in ("m", "f"):
                names = parts[2:]
                inter, named = names[i_idx], names[n_idx]
                if MEMBER.fullmatch(inter) and named and named != inter:
                    members[inter] = named


def load_enigma(directory):
    for root, _, files in os.walk(directory):
        for f in files:
            if not f.endswith(".mapping"):
                continue
            stack = []
            for raw in Path(root, f).read_text(encoding="utf-8").splitlines():
                if not raw.strip():
                    continue
                indent = len(raw) - len(raw.lstrip("\t"))
                parts = raw.strip().split()
                while stack and stack[-1][0] >= indent:
                    stack.pop()
                if parts[0] == "CLASS":
                    inter = parts[1]
                    named = parts[2] if len(parts) > 2 else None
                    if stack and stack[-1][1]:
                        full_i = stack[-1][1] + "$" + inter
                        full_n = stack[-1][2] + "$" + (named or inter)
                    else:
                        full_i, full_n = inter, named or inter
                    classes[full_i] = full_n
                    stack.append((indent, full_i, full_n))
                else:
                    if parts[0] in ("METHOD", "FIELD") and len(parts) >= 4 and MEMBER.fullmatch(parts[1]):
                        members[parts[1]] = parts[2]
                    stack.append((indent, None, None))


def main():
    mappings, src_in, src_out = sys.argv[1:4]
    if os.path.isdir(mappings):
        load_enigma(mappings)
    else:
        load_tiny(mappings)

    dotted = {k.replace("/", ".").replace("$", "."): v.replace("/", ".").replace("$", ".") for k, v in classes.items()}
    simple = {}
    fqn_of_token = {}
    for k, v in classes.items():
        tok = re.split(r"[/$]", k)[-1]
        simple[tok] = re.split(r"[/$]", v)[-1]
        fqn_of_token[tok] = v.replace("/", ".").replace("$", ".")

    fq_re = re.compile(r"net\.minecraft(?:\.[a-z0-9_]+)*\.class_\d+(?:\.class_\d+)*")
    tok_re = re.compile(r"\b(class_\d+|method_\d+|field_\d+|comp_\d+)\b")
    imp_re = re.compile(r"^import (static )?([\w.]+);\s*$", re.M)
    unresolved = set()

    for root, _, files in os.walk(src_in):
        for f in files:
            if not f.endswith(".java"):
                continue
            p = Path(root, f)
            text = p.read_text(encoding="utf-8")

            # Work out which imported intermediary classes would clash after renaming.
            taken = {}
            force_fqn = set()
            imports = [(m.group(1), m.group(2)) for m in imp_re.finditer(text)]
            for static, path in imports:  # non-Minecraft imports keep their names
                if not static and "class_" not in path:
                    taken[path.rsplit(".", 1)[-1]] = path
            own = p.stem
            taken.setdefault(own, "<self>")
            for static, path in imports:
                if static or "class_" not in path:
                    continue
                tok = path.rsplit(".", 1)[-1]
                name = simple.get(tok, tok)
                target = dotted.get(path, path)
                if name in taken and taken[name] != target:
                    force_fqn.add(tok)
                else:
                    taken[name] = target

            def import_line(m):
                static, path = m.group(1), m.group(2)
                if not static and path.rsplit(".", 1)[-1] in force_fqn:
                    return ""
                return m.group(0)

            text = imp_re.sub(import_line, text)

            def fq(m):
                s = m.group(0)
                if s in dotted:
                    return dotted[s]
                unresolved.add(s)
                return s

            text = fq_re.sub(fq, text)

            def tok(m):
                t = m.group(1)
                # Skip tokens that are already part of a qualified name we just wrote.
                if t.startswith("class_"):
                    if t in force_fqn:
                        return fqn_of_token[t]
                    if t in simple:
                        return simple[t]
                elif t in members:
                    return members[t]
                unresolved.add(t)
                return t

            text = tok_re.sub(tok, text)
            out = Path(src_out, p.relative_to(src_in))
            out.parent.mkdir(parents=True, exist_ok=True)
            out.write_text(text, encoding="utf-8")
            if force_fqn:
                print(f"{p.name}: qualified {sorted(simple.get(t, t) for t in force_fqn)}")

    print(f"classes={len(classes)} members={len(members)}")
    print(f"unresolved ({len(unresolved)}): {' '.join(sorted(unresolved))}")
    if unresolved and os.environ.get("REMAP_STRICT"):
        sys.exit(1)


if __name__ == "__main__":
    main()
