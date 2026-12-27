package com.cooltrickshome;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.apache.commons.io.FileUtils;

/** Prepare or reopen a project without mixing files from different APKs. */
public class PrepareProject {
	static boolean open(File selected, boolean existing) throws IOException, InterruptedException {
		Operation.progress(existing ? "Reading project" : "Copying APK", 5);
		Path input = selected.toPath().toAbsolutePath();
		Path directory = existing ? input : Utility.base.resolve("Projects").resolve(input.getFileName());
		Path apk = directory.resolve(directory.getFileName());
		if (existing) {
			if (!Files.isRegularFile(apk) || !Files.isDirectory(directory.resolve("javaCode"))
					|| !Files.isDirectory(directory.resolve("apkSource"))) {
				throw new IOException("Invalid APKRepatcher project: " + directory);
			}
		} else {
			if (!Files.isRegularFile(input) || !selected.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".apk")) {
				throw new IOException("Select an APK file.");
			}
			Files.createDirectories(directory.getParent());
			if (Files.exists(directory)) throw new IOException("Project already exists. Use Open Project or rename the APK.");
			Files.createDirectory(directory);
		}

		Path previous = Utility.project;
		List<File> previousDex = List.copyOf(Utility.dexFileList);
		Utility.project = directory;
		try {
			for (String folder : List.of("dexFile", "javaCode", "dex2Jar", "classFile", "modifiedJar", "modifiedDex", "smali")) {
				Files.createDirectories(directory.resolve(folder));
			}
			if (!existing) {
				Files.copy(input, apk);
				Operation.progress("Extracting APK", 12);
				Utility.extractAPK(apk.toString(), Utility.getApkSource());
				Operation.progress("Decoding resources and Smali", 23);
				Utility.extractSmaliUsingAPKTool(apk.toString(), Utility.getApkToolSource());
			}
			Operation.progress("Collecting DEX files", 35);
			Utility.searchAndCopyDexFile();
			boolean complete = existing || decompile();
			Operation.progress("Loading source tree", 97);
			Operation.commit();
			Utility.apkPath = apk.toFile();
			return complete;
		} catch (IOException | InterruptedException | RuntimeException e) {
			Utility.project = previous;
			Utility.dexFileList.clear();
			Utility.dexFileList.addAll(previousDex);
			if (!existing) {
				// Only the new directory created by this invocation can be incomplete.
				try {
					FileUtils.deleteDirectory(directory.toFile());
				} catch (IOException cleanup) {
					e.addSuppressed(cleanup);
				}
			}
			throw e;
		}
	}

	private static boolean decompile() throws IOException, InterruptedException {
		boolean complete = true;
		int step = 0;
		int total = 2 * Utility.dexFileList.size();
		for (File dex : Utility.dexFileList) {
			Operation.progress("Converting " + dex.getName(), 40 + 55 * step++ / total);
			String jarName = dex.getName().replace(".dex", ".jar");
			File jar = new File(Utility.getDex2JarPath(), jarName);
			Utility.changeDex2Jar(dex, jar);
			FileUtils.copyFile(jar, new File(Utility.getModifiedJar(), jarName));
			Path sources = Path.of(Utility.getJavaCodeFolder(), dex.getName());
			try {
				Operation.progress("Decompiling " + dex.getName(), 40 + 55 * step++ / total);
				Utility.decompileJar2Java(dex, sources.toString());
			} catch (ProcessHandler.ToolFailure e) {
				// JADX 1.5.7 returns 3 for a completed run with individual decompilation errors.
				if (e.code != 3 || !Files.isDirectory(sources)) throw e;
				try (var files = Files.walk(sources)) {
					if (files.noneMatch(f -> f.toString().endsWith(".java"))) throw e;
				}
				complete = false;
			}
		}
		ConsoleViewer.setText(complete ? "Decompilation complete" : "JADX reported errors. Some sources are incomplete.");
		return complete;
	}
}
