package com.cooltrickshome;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.zip.ZipFile;

/** End-to-end test. Run via tests/smoke.py in a disposable copy of the distribution. */
public class ProjectSmoke {
	private static void check(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
	}

	public static void main(String[] args) throws Exception {
		Path apk = Path.of(args[0]);
		javax.swing.SwingUtilities.invokeAndWait(() -> {
			APKRepatcher.tabPane = new ClosableTabbedPane();
			var editor = new org.fife.ui.rsyntaxtextarea.RSyntaxTextArea();
			editor.setSyntaxEditingStyle(org.fife.ui.rsyntaxtextarea.SyntaxConstants.SYNTAX_STYLE_JAVA);
			APKRepatcher.tabPane.addTab("Hello.java", new org.fife.ui.rtextarea.RTextScrollPane(editor));
			check(APKRepatcher.tabPane.getTabCount() == 1, "editor initialization failed");
		});
		Path badDex = Files.writeString(apk.resolveSibling("invalid.dex"), "not a DEX");
		Path previous = Files.writeString(apk.resolveSibling("previous.jar"), "preserve");
		try {
			Utility.changeDex2Jar(badDex.toFile(), previous.toFile());
			throw new AssertionError("invalid DEX reported as converted");
		} catch (IOException expected) {
			check(Files.readString(previous).equals("preserve"), "failed conversion overwrote existing output");
		}
		byte[] original = Files.readAllBytes(apk);
		Operation[] abort = new Operation[1];
		abort[0] = new Operation(progress -> { if (progress.percent() >= 23) abort[0].cancel(); });
		try {
			abort[0].execute(() -> PrepareProject.open(apk.toFile(), false));
			throw new AssertionError("import not cancelled");
		} catch (java.util.concurrent.CancellationException expected) {
			check(!Files.exists(Utility.base.resolve("Projects").resolve(apk.getFileName())), "cancelled import left a project");
			check(Utility.apkPath == null && Utility.dexFileList.isEmpty(), "cancelled import left stale state");
		}
		check(PrepareProject.open(apk.toFile(), false), "unexpected JADX errors");
		Path project = Utility.project;
		check(Utility.dexFileList.size() == 2, "multidex import");
		Files.createDirectory(project.resolve("apkSource/index.dex"));
		Files.createFile(project.resolve("apkSource/classes.dex.bak"));
		PrepareProject.open(project.toFile(), true);
		check(Utility.dexFileList.size() == 2, "reopen should ignore unrelated files and reset DEX state");
		try {
			PrepareProject.open(apk.toFile(), false);
			throw new AssertionError("existing project overwritten");
		} catch (IOException expected) {
			check(expected.getMessage().contains("already exists"), "unexpected project error");
		}
		Path relative = Path.of("classes2.dex/demo/Hello.java");
		Path javaFile = project.resolve("javaCode").resolve(relative);
		String text = Files.readString(javaFile);
		check(text.contains("return 7;"), "JADX did not recover expected method");
		try {
			EditorFiles.compile(relative, "not java", false);
			throw new AssertionError("compiler failure ignored");
		} catch (IOException expected) {
			check(expected.getMessage().contains("exited with code"), "unexpected compiler failure");
		}
		check(text.equals(Files.readString(javaFile)), "failed compilation replaced Java source");
		Path smali = EditorFiles.originalSmali(relative).get(0);
		check(Files.isRegularFile(project.resolve("smali").resolve(smali)), "original Smali missing");
		String changed = text.replace("return 7;", "return 6;");
		EditorFiles.compile(relative, changed.replace("public class Hello {",
				"public class Hello { public android.app.Activity activity;"), false);
		check(EditorFiles.generateSmali(relative, changed).contains(smali), "wrong generated Smali path");
		String code = Files.readString(project.resolve("smali").resolve(smali));
		check(EditorFiles.applySmali(smali, code).contains("return 6;"), "Smali round trip failed");
		Path signed = Utility.buildApk();
		try (ZipFile source = new ZipFile(apk.toFile()); ZipFile built = new ZipFile(signed.toFile())) {
			byte[] first = source.getInputStream(source.getEntry("classes.dex")).readAllBytes();
			check(Arrays.equals(first, built.getInputStream(built.getEntry("classes.dex")).readAllBytes()),
					"unmodified DEX was changed");
			Path modified = project.resolve("inspect.dex");
			Files.copy(built.getInputStream(built.getEntry("classes2.dex")), modified);
			Utility.decompileJar2Java(modified.toFile(), project.resolve("inspect").toString());
			check(Files.readString(project.resolve("inspect/demo/Hello.java")).contains("return 6;"),
					"edited value missing from final APK");
		}
		check(Arrays.equals(original, Files.readAllBytes(apk)), "original APK modified");
		Path resigned = project.resolve("resigned.apk");
		Utility.signApk(signed.toString(), resigned.toString());
		check(Files.isRegularFile(resigned), "could not sign an APK with an existing signature");
		System.out.println("Project smoke test passed");
	}
}
