# APKRepatcher 1.1.3

Windows desktop editor based on [Anurag Jain's APKRepatcher](https://github.com/csanuragjain/APKRepatcher).
See the [original tutorial](https://cooltrickshome.blogspot.com/2017/03/apkrepatcher-now-decompile-recompile.html) for the basic workflow.

[Download APKRepatcher 1.1.3 for Windows](https://github.com/vasyl91/APKRepatcher/releases/download/v1.1.3/APKRepatcher-1.1.3-windows.zip)

![APKRepatcher 1.1.3 welcome screen in dark mode](docs/images/apkrepatcher-1.1.3.png)

## Run

Keep `APKRepatcher.jar`, `APKRepatcher_lib`, `settings.txt` and `Projects` together in a writable directory.
Double-click the JAR. The launcher works with a Java 8 file association and selects a JDK 17+ from
`JAVA_HOME` or `PATH` if needed. The GUI and tools use that JDK. The launcher does not edit the registry.

To check the packaged libraries against the file list and SHA-256 hashes embedded in the distribution, run

```powershell
java -jar .\APKRepatcher.jar --check
```

If a file is missing or damaged, replace the application JAR and library directory together from the same
build. Keep your projects, settings and any custom compilation libraries in `APKRepatcher_lib/userLibrary`.

## Desktop controls

- The application starts in dark mode. Use the toolbar or **Settings → Dark mode** to switch palettes. Open tabs and unsaved edits stay in place.
- Press **Ctrl+F** to show search and replace. The toolbar also offers quick access to project and signing actions.
- The status bar shows the current operation, progress by stage, the selected key and the tool memory limit.
  Use **Cancel** or **Esc** to stop a task. The next operation is enabled after cleanup. The final save step cannot be interrupted.
- Interface preferences, the selected keystore path and alias are stored in `preferences.properties` beside the application.
  Keep this directory writable. The original memory configuration stays in `settings.txt`.

## Library updates

When enabled, **Settings → Automatic library updates** checks when the app is idle after startup,
at most once per 24 hours after a successful check. **Settings → Update libraries now** runs the same
check on demand. The check contacts Maven Central, the GitHub release API and Google's Android SDK repository.
It sends no project, keystore or password data. Only stable versions in the same major release line are considered.

The updater verifies publisher checksums, or compares a Maven JAR with Google's Maven Central mirror if no
SHA-256 file is available. It builds an isolated set under `.library-updates`, checks the contents and runs
tool startup tests before selecting the set. **Restart the application** to activate the selected libraries.
Failed or interrupted checks leave the current selection unchanged. **Settings → Restore bundled libraries**
disables automatic updates and selects the original dependencies for the next launch. If a third-party library
prevents startup, remove only `.library-updates/active.txt` while the application is closed.

## Work with a project

- Use **File → Open APK** to create a project from a local APK. A second import with the same name is rejected to protect existing work.
- Use **File → Open Project** to reopen its directory. The original APK inside must have the directory's name.
- Use **Compile & Save** for Java and **Advanced → Save & apply smali changes** for Smali. The editor compiles for Java 8 and disables annotation processing.
- **Build APK** keeps unmodified DEX files and rebuilds only the ones with class files in `classFile`. It aligns the archive, signs it with the selected key and verifies the signature before publishing `newSigned.apk`. If that name belongs to the source, the output is `rebuiltSigned.apk`.
- **Extra → Sign your APK** uses the same key selection and produces `newSigned.apk` next to the selected file. Existing output may be replaced after successful verification.

## Signing

Use **Settings → Signing key** to choose a local JKS or PKCS#12 keystore and enter the key alias.
Enter passwords when building or signing. Leave the second field empty when the passwords are identical.
The application passes passwords to [apksigner](https://developer.android.com/tools/apksigner) via standard input.
It does not save passwords in preferences, logs or command-line arguments. A failed custom signature never falls back to the debug key.

The test key is created on first signing in `%USERPROFILE%\.apkrepatcher\debug.p12`. It is independent of
Android Studio and any production keystore. Keep it if you want to update your own test builds. It cannot
replace the publisher's signature. Choose the appropriate signing key for your own release workflow.

JADX can produce incomplete Java for complex or obfuscated APKs. Check the console for warnings.
A valid signature does not establish that the edited app runs correctly. Test the result on an emulator or device.

## Build the local Windows package

Use Python 3.10+, a JDK 17–25 on PATH and Android SDK Build Tools 37.0.0. Set `ANDROID_HOME` if the SDK
is outside `%LOCALAPPDATA%\Android\Sdk`. The build uses the installed Windows SDK tools and downloads
the platform stubs and pinned dependencies into `target/repatcher-cache`. Use the Android SDK under its license.

```powershell
python build.py
java -jar .\target\dist\APKRepatcher.jar --check
```

Each build runs the regression suite on an extracted copy of the staged ZIP before replacing the output.
The Windows GitHub Actions workflow runs the build on push, pull request or manual dispatch using JDK 17 and 25.
Run `python tests/smoke.py` to test an existing distribution again. Update tests simulate a new release using
local files. They cover rejection of corrupt downloads, cancellation, activation, restart and rollback.
Signing tests generate temporary JKS and PKCS#12 keys and verify the resulting certificate identities.
UI tests cover both palettes, unsaved text, progress, stopping a child process and restoring the controls.

The output is in `target/dist` and `target/APKRepatcher-1.1.3-windows.zip`. The ZIP contains default
settings and an empty Projects folder. The smoke test uses a disposable installation and a synthetic two-DEX APK.
Set `JAVA8` to an absolute path to a Java 8 `java.exe` to include launcher fallback tests.
The test exercises the editor, an invalid DEX, a compiler error, project import and reopen, Smali conversion,
DEX replacement, alignment, signing and verification. It leaves the user's projects and debug key alone.

Maven's `mvn package` builds the application JAR only. Use `python build.py` for the complete package,
including the integrity index. The build rejects inconsistent version numbers and manifest class paths.
In Eclipse, import the Maven project and use the distribution directory as the working directory.
Exporting every class with the IDE's default JDK target can break Java 8 launching.

## Dependency inventory

| Component | Version | Source |
| --- | --- | --- |
| Zip4j | 2.12.0 | [Maven Central](https://central.sonatype.com/artifact/net.lingala.zip4j/zip4j/2.12.0) |
| Apache Commons IO | 2.22.0 | [Maven Central](https://central.sonatype.com/artifact/commons-io/commons-io/2.22.0) |
| RSyntaxTextArea | 4.1.0 | [Maven Central](https://central.sonatype.com/artifact/com.fifesoft/rsyntaxtextarea/4.1.0) |
| FlatLaf | 3.8 | [FlatLaf](https://github.com/JFormDesigner/FlatLaf) |
| Gson | 2.15.0 | [Gson](https://github.com/google/gson/releases/tag/gson-parent-2.15.0) |
| Apktool | 3.0.3 | [Official release](https://github.com/iBotPeaches/Apktool/releases/tag/v3.0.3) |
| JADX | 1.5.7 | [Complete release JAR](https://github.com/skylot/jadx/releases/tag/v1.5.7) including mapping-io |
| dex2jar | 2.4.39 | [Release libraries](https://github.com/ThexXTURBOXx/dex2jar/releases/tag/2.4.39) including ASM and ANTLR dependencies |
| Android SDK | Platform 37.2 revision 2 | [Android SDK](https://developer.android.com/tools/sdkmanager) stubs including TargetApi and SuppressLint |
| Android SDK Build Tools | 37.0.0 | [D8](https://developer.android.com/tools/d8), [zipalign](https://developer.android.com/tools/zipalign) and [apksigner](https://developer.android.com/tools/apksigner) |

The old helper classes and loose copies of JADX plugins, ASM, DX and Android annotations are no longer required.
The application invokes the release CLIs directly. Update the download pins in `build.py` together with
`pom.xml`, `MANIFEST.MF` and `VERSION`, then build and rerun the smoke test.
