"""Build FixCore from an existing GTNH installation without downloading dependencies."""

import argparse
import hashlib
import os
from pathlib import Path
import subprocess
import tempfile
import zipfile


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--branch", choices=("B",), help=argparse.SUPPRESS)
    parser.add_argument("--instance", required=True, type=Path, help="GTNH instance containing mods/")
    parser.add_argument("--libraries", required=True, type=Path, help="Launcher libraries directory")
    parser.add_argument("--compile-support", required=True, type=Path, help="Directory containing Minecraft and Forge SRG jars")
    parser.add_argument("--compile-mod", type=Path, action="append", default=[], help="Additional compile-only mod jar")
    parser.add_argument("--javac", default="javac", help="Path to a Java 21 or newer javac")
    parser.add_argument("--output", type=Path, help="Output directory (defaults to dist/)")
    args = parser.parse_args()

    root = Path(__file__).resolve().parents[1]
    version = (root / "version.txt").read_text("utf-8-sig").strip()
    sources = sorted((root / "src/main/java").rglob("*.java"))
    resources = root / "src/main/resources"
    mods = args.instance.resolve() / "mods"
    libraries = args.libraries.resolve()
    support = args.compile_support.resolve()
    compile_jars = [support / "minecraft-srg.jar", support / "forge-srg.jar"]
    for dependency in [*compile_jars, mods, libraries]:
        if not dependency.exists():
            parser.error(f"Build dependency missing: {dependency}")
    compile_jars.extend(
        jar for jar in sorted(mods.glob("*.jar"))
        if not jar.name.startswith(("E-RUL-FixCore-", "local-erul-"))
    )
    compile_jars.extend(sorted(libraries.rglob("*.jar")))
    for jar in args.compile_mod:
        if not jar.is_file():
            parser.error(f"Compile-only mod missing: {jar}")
        compile_jars.append(jar.resolve())
    output = args.output.resolve() if args.output else root / "dist"
    output.mkdir(parents=True, exist_ok=True)
    filename = f"E-RUL-FixCore-{version}-B.jar"

    with tempfile.TemporaryDirectory(prefix="fixcore-", dir=output) as work:
        folder = Path(work)
        classes = folder / "classes"
        classes.mkdir()
        # AE2's storage API exposes FastUtil types shipped inside GTNH Ext Lib.
        extlibs = sorted(mods.glob("gtnhextlib-*.jar"))
        if len(extlibs) == 1:
            with zipfile.ZipFile(extlibs[0]) as archive:
                for name in archive.namelist():
                    if name.startswith("META-INF/falsepatternlib_repo/it/unimi/dsi/fastutil/") and name.endswith(".jar"):
                        extracted = folder / Path(name).name
                        extracted.write_bytes(archive.read(name))
                        compile_jars.append(extracted)
        classpath = os.pathsep.join(path.as_posix() for path in compile_jars)
        generated = folder / "Version.java"
        generated.write_text(
            "package com.erul.fixcore; public final class Version { "
            f'public static final String VERSION = "{version}"; '
            "private Version() {} }\n",
            "utf-8",
        )
        javac_args = ["--release", "8", "-proc:none", "-encoding", "UTF-8", "-cp", classpath, "-d", classes.as_posix()]
        javac_args.extend(path.as_posix() for path in [*sources, generated])
        arg_file = folder / "javac.args"
        arg_file.write_text("\n".join(f'"{arg}"' for arg in javac_args), "utf-8")
        subprocess.run([args.javac, "@" + str(arg_file)], check=True)

        candidate = folder / filename
        with zipfile.ZipFile(candidate, "w", zipfile.ZIP_DEFLATED) as archive:
            archive.writestr("META-INF/MANIFEST.MF", (resources / "MANIFEST.MF").read_text("utf-8").replace("\n", "\r\n"))
            metadata = (resources / "mcmod.info").read_text("utf-8")
            archive.writestr("mcmod.info", metadata.replace("@VERSION@", version))
            archive.write(root / "LICENSE", "META-INF/erulfixcore/LICENSE")
            archive.write(root / "NOTICE.md", "META-INF/erulfixcore/NOTICE.md")
            archive.write(resources / "THIRD_PARTY_NOTICES.md", "META-INF/erulfixcore/THIRD_PARTY_NOTICES.md")
            for path in sorted((resources / "LICENSES").glob("*.txt")):
                archive.write(path, "META-INF/erulfixcore/LICENSES/" + path.name)
            for path in sorted(resources.glob("mixins.*.json")):
                archive.write(path, path.name)
            for path in sorted((resources / "assets").rglob("*")):
                if path.is_file():
                    archive.write(path, path.relative_to(resources).as_posix())
            for path in sorted(classes.rglob("*.class")):
                archive.write(path, path.relative_to(classes).as_posix())
        with zipfile.ZipFile(candidate) as archive:
            if archive.testzip() is not None:
                raise ValueError("Built jar failed CRC verification")
        digest = hashlib.sha256(candidate.read_bytes()).hexdigest().upper()
        hash_file = folder / (filename + ".sha256")
        hash_file.write_text(f"{digest}  {filename}\n", "ascii")
        candidate.replace(output / filename)
        hash_file.replace(output / hash_file.name)
    print(f"BUILD_PASS {output / filename} {digest}")


if __name__ == "__main__":
    main()
