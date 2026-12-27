"""Build the Windows distribution using Python 3, a JDK and Android SDK Build Tools."""
import hashlib
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
from urllib.request import urlopen
import xml.etree.ElementTree as ET
from zipfile import ZIP_DEFLATED, ZipFile

ROOT = Path(__file__).resolve().parent
TARGET = ROOT / "target"
CACHE = TARGET / "repatcher-cache"
LIB = "APKRepatcher_lib"
CENTRAL = "https://repo.maven.apache.org/maven2/"
ARTIFACTS = {
    "flatlaf-3.8.jar": "8d8489dee6b9512a669be7670fd2d010f6a7dcfb23b622329ce3c61f8529e76b",
    "gson-2.15.0.jar": "96d3dd843dc2911de01cdabcd50064cb9e860353102a0a78c96fd833d396fc7d",
    "zip4j-2.12.0.jar": "952cb751cd8ea7ec0397edc598ba8c9c772bdb4ab8caf4aa36f32653f0ce8cfa",
    "commons-io-2.22.0.jar": "2b9a7b1f726fb86216dbd2c8321eabe0221dbd5b1be81c18e1cb53811b104758",
    "rsyntaxtextarea-4.1.0.jar": "5dafc12c63522269aa4ab75cfa0fe07a6a81bc760fdeee8fd9b287e3903d881f",
    "apktool_3.0.3.jar": "dbf930b076c6b9be08d57c449cacefc3bdd6b71ebd59b3066fc0e1f5b14f9423",
    "jadx-1.5.7.zip": "1755e4242ade71a077438723689f404079592ec7764a3a0572f98fef94ebcbf3",
    "dex-tools-2.4.39.zip": "e969c5b5bd035265fcfb3841e189f4e98ba7289ad37b4078aec0b25d3b84908a",
    "platform-37.2_r02.zip": "17af98ec1427a1fed9ea278184aba71e53b87eca103655602f9fc64ef11ea4d3",
}


def digest(path):
    with path.open("rb") as stream:
        result = hashlib.sha256()
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            result.update(chunk)
        return result.hexdigest()


def fetch(url):
    path = CACHE / url.rsplit("/", 1)[1]
    expected = ARTIFACTS[path.name]
    if not path.is_file() or digest(path) != expected:
        print("Downloading", url, flush=True)
        tmp = path.with_suffix(".part")
        with urlopen(url, timeout=120) as source, tmp.open("wb") as target:
            shutil.copyfileobj(source, target)
        if digest(tmp) != expected:
            raise ValueError(f"SHA-256 mismatch for {url}")
        tmp.replace(path)
    return path


def dependencies(lib):
    pom = ET.parse(ROOT / "pom.xml")
    manifest = (ROOT / "MANIFEST.MF").read_text().replace("\n ", "").splitlines()
    version = (ROOT / "VERSION").read_text().strip()
    if pom.findtext("{*}version") != version or f"Implementation-Version: {version}" not in manifest:
        raise ValueError("VERSION, pom.xml and MANIFEST.MF must agree")
    jars = []
    for dep in pom.findall("{*}dependencies/{*}dependency"):
        group, name, ver = (dep.findtext("{*}" + key) for key in ("groupId", "artifactId", "version"))
        jar = fetch(f"{CENTRAL}{group.replace('.', '/')}/{name}/{ver}/{name}-{ver}.jar")
        dest = lib / ("commonio" if name == "commons-io" else name) / jar.name
        dest.parent.mkdir(exist_ok=True)
        shutil.copyfile(jar, dest)
        jars.append(dest)
    entries = " ".join(path.relative_to(lib.parent).as_posix() for path in jars)
    if "Class-Path: " + entries not in manifest:
        raise ValueError("Class-Path in MANIFEST.MF does not match pom.xml")
    return jars


def tools(lib):
    sdk = os.getenv("ANDROID_HOME") or os.getenv("ANDROID_SDK_ROOT") or Path.home() / "AppData/Local/Android/Sdk"
    build_tools = Path(sdk) / "build-tools/37.0.0"
    for filename in ("lib/d8.jar", "lib/apksigner.jar", "zipalign.exe", "libwinpthread-1.dll", "NOTICE.txt"):
        source = build_tools / filename
        if not source.is_file():
            raise FileNotFoundError(f"Install Android SDK Build Tools 37.0.0 or set ANDROID_HOME. Missing {source}")
        shutil.copyfile(source, lib / "android" / source.name)

    with ZipFile(fetch("https://dl.google.com/android/repository/platform-37.2_r02.zip")) as platform:
        (lib / "userLibrary/android.jar").write_bytes(platform.read("android-37.2/android.jar"))
    apktool = fetch("https://github.com/iBotPeaches/Apktool/releases/download/v3.0.3/apktool_3.0.3.jar")
    shutil.copyfile(apktool, lib / "apktool/apktool.jar")
    with ZipFile(fetch("https://github.com/skylot/jadx/releases/download/v1.5.7/jadx-1.5.7.zip")) as jadx:
        for entry in ("lib/jadx-1.5.7-all.jar", "LICENSE", "NOTICE", "README.md"):
            (lib / "jadx" / Path(entry).name).write_bytes(jadx.read(entry))
    with ZipFile(fetch("https://github.com/ThexXTURBOXx/dex2jar/releases/download/2.4.39/dex-tools-2.4.39.zip")) as dex:
        for entry in dex.namelist():
            if entry.startswith("dex-tools-2.4.39/lib/") and entry.endswith(".jar"):
                (lib / "dex" / Path(entry).name).write_bytes(dex.read(entry))


def build(stage):
    dist = stage / "dist"
    lib = dist / LIB
    classes = stage / "classes"
    classes.mkdir()
    for folder in ("android", "apktool", "commonio", "dex", "icon", "jadx", "userLibrary", "zip4j"):
        (lib / folder).mkdir(parents=True)
    for name in ("icon/icon.png", "apktool/LICENSE", "commonio/LICENSE-2.0.txt", "zip4j/LICENSE.txt",
                 "dex/LICENSE.txt", "dex/NOTICE.txt", "dex/open-source-license.txt"):
        shutil.copyfile(ROOT / LIB / name, lib / name)
    jars = dependencies(lib)
    for folder in ("flatlaf", "gson"):
        shutil.copyfile(lib / "commonio/LICENSE-2.0.txt", lib / folder / "LICENSE-2.0.txt")
    with ZipFile(next(jar for jar in jars if jar.name.startswith("rsyntaxtextarea-"))) as editor:
        (lib / "rsyntaxtextarea/License.txt").write_bytes(editor.read("META-INF/LICENSE"))
    tools(lib)
    required = sorted(p for p in lib.rglob("*") if p.suffix in (".jar", ".exe", ".dll", ".png"))
    (classes / "libraries.properties").write_text(
        "".join(f"{p.relative_to(lib).as_posix()}={digest(p)}\n" for p in required), encoding="ascii")
    (classes / "versions.properties").write_text(
        "".join(f"{jar.parent.name}={jar.stem.rsplit('-', 1)[1]}\n" for jar in jars)
        + "apktool=3.0.3\njadx=1.5.7\ndex=2.4.39\nandroid=37.0.0\nplatform=37.2.2\n", encoding="ascii")
    source = ROOT / "src/main/java/com/cooltrickshome"
    launcher = source / "Launcher.java"
    javac = ["javac", "-encoding", "UTF-8", "-d", classes, "-proc:none"]
    subprocess.run([*javac, "--release", "17", "-cp", os.pathsep.join(map(str, jars)),
                    *(p for p in source.glob("*.java") if p != launcher)], check=True)
    subprocess.run([*javac, "--release", "8", "-Xlint:-options", "-cp", classes, launcher], check=True)
    jar = dist / "APKRepatcher.jar"
    subprocess.run(["jar", "cfm", jar, ROOT / "MANIFEST.MF", "-C", classes, "."], check=True)
    subprocess.run(["java", "-jar", jar, "--check"], check=True)
    for name in ("LICENSE", "README.md"):
        shutil.copyfile(ROOT / name, dist / name)
    # Archive only staged files and defaults. Never include a user's projects, settings or local keys.
    version = (ROOT / "VERSION").read_text().strip()
    preview = Path("docs/images") / f"apkrepatcher-{version}.png"
    (dist / preview.parent).mkdir(parents=True, exist_ok=True)
    shutil.copyfile(ROOT / preview, dist / preview)
    package = stage / f"APKRepatcher-{version}-windows.zip"
    with ZipFile(package, "w", ZIP_DEFLATED, compresslevel=2) as archive:
        archive.writestr("Projects/", b"")
        archive.write(ROOT / "settings.txt", "settings.txt")
        for path in sorted(dist.rglob("*")):
            if path.is_file():
                archive.write(path, path.relative_to(dist))
    print("Running regression tests on the staged ZIP", flush=True)
    subprocess.run([sys.executable, ROOT / "tests/smoke.py", package], check=True, cwd=ROOT, timeout=480)
    package.replace(TARGET / package.name)
    output = TARGET / "dist"
    output.mkdir(exist_ok=True)
    (output / "Projects").mkdir(exist_ok=True)
    if not (output / "settings.txt").exists():
        shutil.copyfile(ROOT / "settings.txt", output / "settings.txt")
    shutil.copytree(dist, output, dirs_exist_ok=True)
    print("Built", output / jar.name)


if __name__ == "__main__":
    CACHE.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=TARGET, prefix="package-") as tmp:
        build(Path(tmp))
