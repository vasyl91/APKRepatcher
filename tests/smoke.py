"""Exercise the actual distribution and a synthetic APK. Requires Android SDK Build Tools 37.0.0."""
import os
from pathlib import Path
import shutil
import subprocess
import sys
import secrets
import tempfile
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
SDK = os.getenv("ANDROID_HOME") or os.getenv("ANDROID_SDK_ROOT") or Path.home() / "AppData/Local/Android/Sdk"
TOOLS = Path(SDK) / "build-tools/37.0.0"
work = ROOT / "target/test-run"
work.mkdir(parents=True, exist_ok=True)
with tempfile.TemporaryDirectory(prefix="APK test ", dir=work) as folder:
    tmp = Path(folder)
    dist = tmp / "App with spaces"
    jar = dist / "APKRepatcher.jar"
    lib = dist / "APKRepatcher_lib"
    dist.mkdir()
    if len(sys.argv) > 1:
        with ZipFile(sys.argv[1]) as package:
            if [name for name in package.namelist() if name.startswith("Projects/")] != ["Projects/"]:
                raise AssertionError("Package includes project files")
            package.extractall(dist)
    else:
        shutil.copyfile(ROOT / "target/dist/APKRepatcher.jar", jar)
        shutil.copytree(ROOT / "target/dist/APKRepatcher_lib", lib)
    with ZipFile(jar) as app:
        version = (ROOT / "VERSION").read_text().strip()
        if f"Implementation-Version: {version}\r\n" not in app.read("META-INF/MANIFEST.MF").decode():
            raise AssertionError("JAR version differs from VERSION")

    def run(*cmd):
        subprocess.run(cmd, check=True, cwd=tmp, timeout=120)

    run("java", "-jar", jar, "--check")
    if os.getenv("JAVA8"):
        run(os.environ["JAVA8"], "-jar", jar, "--check")
        subprocess.run([os.environ["JAVA8"], "-jar", jar, "--check"], cwd=tmp, check=True, timeout=30,
                       env={**os.environ, "JAVA_HOME": "invalid"})
    editor = next((lib / "rsyntaxtextarea").glob("*.jar"))
    backup = editor.rename(editor.with_suffix(".missing"))
    result = subprocess.run(["java", "-jar", jar, "--check"], cwd=tmp, capture_output=True, timeout=15)
    if not result.returncode or editor.name.encode() not in result.stderr:
        raise AssertionError("missing dependency was not diagnosed")
    backup.rename(editor)
    pristine = editor.read_bytes()
    with editor.open("ab") as damaged:
        damaged.write(b"x")
    result = subprocess.run(["java", "-jar", jar, "--check"], cwd=tmp, capture_output=True, timeout=15)
    if not result.returncode or editor.name.encode() not in result.stderr:
        raise AssertionError("corrupt dependency was not diagnosed")
    editor.write_bytes(pristine)
    run("javac", "-encoding", "UTF-8", "--release", "17", "-cp", jar, "-d", tmp, *(ROOT / "tests").glob("*.java"))
    test = ["java", "-Duser.home=" + folder, "-cp", str(jar) + os.pathsep + folder]
    run(*test, "com.cooltrickshome.UiSmoke")
    run(*test, "com.cooltrickshome.UpdateSmoke")

    apk = tmp / "Test Application.apk"
    manifest = tmp / "AndroidManifest.xml"
    manifest.write_text('<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="test.demo">'
                        '<uses-sdk android:minSdkVersion="24" android:targetSdkVersion="35"/>'
                        '<application android:label="Fixture"/></manifest>', encoding="utf-8")
    run(TOOLS / "aapt2.exe", "link", "-o", apk, "--manifest", manifest, "-I", lib / "userLibrary/android.jar")
    with ZipFile(apk, "a") as archive:
        for cls, name in (("Main", "classes.dex"), ("Hello", "classes2.dex")):
            source = tmp / (cls + ".java")
            source.write_text("package demo; public class " + cls + " { public static int value() { return 7; } }",
                              encoding="utf-8")
            run("javac", "--release", "8", "-Xlint:-options", "-d", tmp, source)
            run("java", "-cp", lib / "android/d8.jar", "com.android.tools.r8.D8", "--output", tmp,
                tmp / "demo" / (cls + ".class"))
            archive.write(tmp / "classes.dex", name)
    env = {**os.environ, "FIXTURE_STORE": secrets.token_hex(16), "FIXTURE_KEY": secrets.token_hex(16)}
    for extension, store_type in (("jks", "JKS"), ("p12", "PKCS12")):
        subprocess.run(["keytool", "-genkeypair", "-alias", "fixture", "-keyalg", "RSA", "-keysize", "2048",
                        "-keystore", tmp / ("test." + extension), "-storetype", store_type, "-validity", "30",
                        "-dname", "CN=Fixture-" + extension, "-storepass:env", "FIXTURE_STORE", "-keypass:env",
                        "FIXTURE_KEY" if extension == "jks" else "FIXTURE_STORE"], cwd=tmp, env=env, check=True, timeout=30)
    signing = subprocess.run([*test, "com.cooltrickshome.SigningSmoke", apk], env=env, cwd=tmp,
                             capture_output=True, timeout=100)
    log = signing.stdout + signing.stderr
    if any(env[key].encode() in log for key in ("FIXTURE_STORE", "FIXTURE_KEY")):
        raise AssertionError("Signing password appeared in logs")
    if signing.returncode:
        raise RuntimeError(log.decode(errors="replace")[-3500:])
    for extension in ("jks", "p12"):
        cert = subprocess.check_output(["java", "-jar", lib / "android/apksigner.jar", "verify", "--print-certs",
                                        tmp / (extension + ".apk")], cwd=tmp, timeout=30)
        if ("CN=Fixture-" + extension).encode() not in cert:
            raise AssertionError("Wrong signing certificate")
    print("Both signing certificates verified, no passwords logged", flush=True)
    run(*test, "com.cooltrickshome.ProjectSmoke", apk)
    signed = dist / "Projects" / apk.name / "newSigned.apk"
    run(TOOLS / "zipalign.exe", "-c", "-P", "16", "4", signed)
    run("java", "-jar", lib / "android/apksigner.jar", "verify", "--verbose", signed)
