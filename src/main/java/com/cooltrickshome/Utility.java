package com.cooltrickshome;

import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.stream.Stream;

import org.apache.commons.io.FileUtils;
import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.ZipParameters;

import static com.cooltrickshome.ProcessHandler.jdkTool;
import static com.cooltrickshome.ProcessHandler.run;

/**
 * Conversions and project files.
 * @author csanuragjain
 */
public class Utility {
	static final Path base = applicationDirectory();
	static final Path libraries = LibrarySet.root(base);
	static Path project = base.resolve("Projects");
	static File apkPath;
	static int memoryAllocated = 1500;
	static String memUnit = "m";
	static final List<File> dexFileList = new ArrayList<>();

	private static Path applicationDirectory() {
		try {
			Path path = Path.of(Utility.class.getProtectionDomain().getCodeSource().getLocation().toURI());
			return Files.isDirectory(path) ? Path.of("").toAbsolutePath() : path.getParent();
		} catch (URISyntaxException e) {
			throw new IllegalStateException(e);
		}
	}

	public static void retrieveAllocatedMemory() {
		Path settings = base.resolve("settings.txt");
		if (!Files.exists(settings)) return;
		try (InputStream input = Files.newInputStream(settings)) {
			Properties prop = new Properties();
			prop.load(input);
			int value = Integer.parseInt(prop.getProperty("memoryAllocated", "1500").trim());
			String unit = prop.getProperty("memoryAllocatedUnit", "m").trim();
			if (value <= 0 || !unit.matches("[mMgG]")) throw new IllegalArgumentException("Invalid heap size");
			memoryAllocated = value;
			memUnit = unit;
		} catch (IOException | IllegalArgumentException e) {
			ConsoleViewer.setText("Ignoring invalid settings.txt: " + e.getMessage());
		}
	}

	private static void java(String... args) throws IOException, InterruptedException {
		List<String> command = new ArrayList<>(List.of(jdkTool("java"), "-Xmx" + memoryAllocated + memUnit));
		command.addAll(Arrays.asList(args));
		run(command.toArray(String[]::new));
	}

	public static void extractAPK(String apkPath, String outputDirectory) throws InterruptedException, IOException {
		java("-jar", libraries.resolve("apktool/apktool.jar").toString(), "d", "-r", "-s", "-o", outputDirectory, apkPath);
	}

	public static void extractSmaliUsingAPKTool(String apkPath, String outputDirectory) throws InterruptedException, IOException {
		java("-jar", libraries.resolve("apktool/apktool.jar").toString(), "d", "-o", outputDirectory, apkPath);
	}

	static List<String> getClassDexFiles(String apkFolder) throws IOException {
		try (Stream<Path> files = Files.list(Path.of(apkFolder))) {
			return files.filter(Files::isRegularFile).map(path -> path.getFileName().toString())
					.filter(name -> name.matches("classes(?:[2-9]|[1-9][0-9]+)?\\.dex")).sorted().toList();
		}
	}

	static void searchAndCopyDexFile() throws IOException {
		dexFileList.clear();
		for (String name : getClassDexFiles(getApkSource())) {
			File dex = new File(getDexPath(), name);
			FileUtils.copyFile(new File(getApkSource(), name), dex);
			dexFileList.add(dex);
		}
		if (dexFileList.isEmpty()) throw new IOException("No classes.dex found in " + getApkSource());
	}

	// Only load the jars selected at build time, even when upgrading over an old installation.
	private static String toolClasspath(String directory) throws IOException {
		return LibrarySet.classpath(libraries, java.util.Set.of(directory));
	}

	private static void dexTool(String name, File input, File output, String extension) throws IOException, InterruptedException {
		Path target = output.toPath().toAbsolutePath();
		Path work = Files.createTempDirectory(target.getParent(), "d2j-");
		try {
			// dex2jar can exit with status 0 even after an error. Never reuse an earlier output.
			boolean directory = extension.equals(".smali") || extension.equals(".class");
			Path result = directory ? Files.createDirectory(work.resolve("out")) : work.resolve("out" + extension);
			List<String> args = new ArrayList<>(List.of("-cp", toolClasspath("dex"), name));
			if (directory) args.add("--force");
			args.addAll(List.of("--output", result.toString(), input.getAbsolutePath()));
			java(args.toArray(String[]::new));
			Operation.check();
			if (directory) {
				try (Stream<Path> files = Files.walk(result)) {
					if (files.noneMatch(p -> p.toString().endsWith(extension))) {
						throw new IOException(name + " did not produce any " + extension + " files.");
					}
				}
				FileUtils.copyDirectory(result.toFile(), target.toFile());
			} else {
				if (!Files.isRegularFile(result) || Files.size(result) == 0) {
					throw new IOException(name + " did not produce " + output);
				}
				if (extension.equals(".jar")) {
					try (java.util.zip.ZipFile jar = new java.util.zip.ZipFile(result.toFile())) {
						if (jar.stream().noneMatch(entry -> entry.getName().endsWith(".class"))) {
							throw new IOException("No classes in converted JAR for " + input);
						}
					}
				}
				Files.move(result, target, StandardCopyOption.REPLACE_EXISTING);
			}
		} finally {
			FileUtils.deleteDirectory(work.toFile());
		}
	}

	public static void changeDex2Jar(File dexFile, File outputFile) throws IOException, InterruptedException {
		dexTool("com.googlecode.dex2jar.tools.Dex2jarCmd", dexFile, outputFile, outputFile.isDirectory() ? ".class" : ".jar");
	}

	public static void changeDex2Smali(File dexFile, File outputFile) throws IOException, InterruptedException {
		dexTool("com.googlecode.d2j.smali.BaksmaliCmd", dexFile, outputFile, ".smali");
	}

	public static void changeSmali2Dex(File smaliFile, File outputFile) throws IOException, InterruptedException {
		dexTool("com.googlecode.d2j.smali.SmaliCmd", smaliFile, outputFile, ".dex");
	}

	public static void decompileJar2Java(File input, String outputDirectory) throws IOException, InterruptedException {
		// The package path must immediately follow classes[N].dex in the editor tree.
		java("-cp", toolClasspath("jadx"), "jadx.cli.JadxCLI",
				"--no-res", "--output-dir-src", outputDirectory, input.getAbsolutePath());
	}

	public static void jar2Dex(String input, String output) throws IOException, InterruptedException {
		// D8 always names its output classes.dex, even when converting classes2.jar.
		Path target = Path.of(output).toAbsolutePath();
		Path temp = Files.createTempDirectory(target.getParent(), "d8-");
		try {
			java("-cp", libraries.resolve("android/d8.jar").toString(), "com.android.tools.r8.D8",
					"--lib", libraries.resolve("userLibrary/android.jar").toString(), "--output", temp.toString(), input);
			if (Files.exists(temp.resolve("classes2.dex"))) {
				throw new IOException("D8 produced multiple DEX files for " + input);
			}
			Operation.check();
			Files.move(temp.resolve("classes.dex"), target, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			FileUtils.deleteDirectory(temp.toFile());
		}
	}

	public static void signApk(String input, String output) throws IOException, InterruptedException {
		try (SigningKey key = SigningKey.debug()) {
			signApk(input, output, key);
		}
	}

	static void signApk(String input, String output, SigningKey key) throws IOException, InterruptedException {
		Path target = Path.of(output).toAbsolutePath();
		if (Files.exists(target) && Files.isSameFile(Path.of(input), target)) {
			throw new IOException("Choose a different output file. The input APK must not be overwritten.");
		}
		Path temp = Files.createTempDirectory(target.getParent(), "sign-");
		try {
			String signer = libraries.resolve("android/apksigner.jar").toString();
			String aligned = temp.resolve("aligned.apk").toString();
			Path signed = temp.resolve("signed.apk");
			Operation.progress("Aligning APK", 75);
			run(libraries.resolve("android/zipalign.exe").toString(), "-P", "16", "4", input, aligned);
			Operation.progress("Signing APK", 85);
			key.sign(signer, aligned, signed);
			Operation.progress("Verifying signature", 95);
			java("-jar", signer, "verify", signed.toString());
			Operation.commit();
			Files.move(signed, target, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			FileUtils.deleteDirectory(temp.toFile());
		}
	}

	static Path buildApk() throws IOException, InterruptedException {
		try (SigningKey key = SigningKey.debug()) {
			return buildApk(key);
		}
	}

	static Path buildApk(SigningKey key) throws IOException, InterruptedException {
		Operation.progress("Preparing APK", 5);
		if (apkPath == null || dexFileList.isEmpty()) throw new IOException("Open a project first.");
		Path output = project.resolve("newSigned.apk");
		if (Files.exists(output) && Files.isSameFile(apkPath.toPath(), output)) {
			output = project.resolve("rebuiltSigned.apk");
		}
		Path temp = Files.createTempFile(project, "unsigned-", ".apk");
		try {
			Files.copy(apkPath.toPath(), temp, StandardCopyOption.REPLACE_EXISTING);
			try (ZipFile apk = new ZipFile(temp.toFile())) {
				int count = 0;
				for (File dex : dexFileList) {
					Operation.progress("Packaging " + dex.getName(), 10 + 60 * count++ / dexFileList.size());
					File classes = new File(getClassFile(), dex.getName());
					// Leave unmodified DEX files intact. Recompiling all of them is lossy.
					if (!classes.isDirectory() || FileUtils.listFiles(classes, new String[]{"class"}, true).isEmpty()) continue;
					String jarName = dex.getName().replace(".dex", ".jar");
					File jar = new File(getModifiedJar(), jarName);
					FileUtils.copyFile(new File(getDex2JarPath(), jarName), jar);
					try (ZipFile archive = new ZipFile(jar)) {
						ZipParameters params = new ZipParameters();
						params.setIncludeRootFolder(false);
						params.setExcludeFileFilter(f -> f.isFile() && !f.getName().endsWith(".class"));
						archive.addFolder(classes, params);
					}
					File modified = new File(getModifiedDex(), dex.getName());
					jar2Dex(jar.getAbsolutePath(), modified.getAbsolutePath());
					apk.addFile(modified);
				}
			}
			signApk(temp.toString(), output.toString(), key);
			return output;
		} finally {
			Files.deleteIfExists(temp);
		}
	}

	/**
	 * If one class has several subclass then this module will find all
	 * subclass.
	 * 
	 * @param firstPart
	 *            First name of class before extension
	 * @param lastPart
	 *            extension with .
	 * @param directorySearch
	 *            Directory to search class
	 * @return
	 */
	public static List<String> searchInternalClass(String firstPart,
			String lastPart, File directorySearch) {
		if (firstPart.contains("$")) {
			firstPart = firstPart.substring(0, firstPart.indexOf("$"));
		}
		List<String> classesFoundList = new ArrayList<>();
		String[] classList = directorySearch.list();
		if (classList == null) return classesFoundList;
		classesFoundList.add(firstPart + lastPart);
		for (String c : classList) {
			if (c.startsWith(firstPart + "$") && c.endsWith(lastPart)) {
				classesFoundList.add(c);
			}
		}
		return classesFoundList;
	}

	/**
	 * If one class has several subclass then this module will find all
	 * subclass. In this case it will find smali
	 * 
	 * @param firstPart
	 *            First name of smali before extension
	 * @param lastPart
	 *            extension with .
	 * @param directorySearch
	 *            Directory to search smali
	 * @return
	 */
	public static List<File> searchInternalSmali(String firstPart,
			String lastPart, File directorySearch) {
		if (firstPart.contains("$")) {
			firstPart = firstPart.substring(0, firstPart.indexOf("$"));
		}
		List<File> classesFoundList = new ArrayList<>();
		classesFoundList.add(new File(directorySearch + File.separator
				+ firstPart + lastPart));
		File[] classList = directorySearch.listFiles();
		if (classList == null) return classesFoundList;
		for (File c : classList) {
			if (c.getName().startsWith(firstPart + "$")
					&& c.getName().endsWith(lastPart)) {
				classesFoundList.add(c);
			}
		}
		return classesFoundList;
	}

	public static void writeFile(String newFilePath, String content) throws IOException {
		Path file = Path.of(newFilePath);
		Files.createDirectories(file.getParent());
		Files.writeString(file, content);
	}

	static void compileFile(Path source, Path classes, Path output) throws IOException, InterruptedException {
		String classpath = String.join(File.pathSeparator, classes.toString(),
				getModifiedJar() + File.separator + "*", libraries.resolve("userLibrary/android.jar").toString(),
				getLibraryPath() + File.separator + "*");
		run(jdkTool("javac"), "-proc:none", "-encoding", "UTF-8", "--release", "8", "-Xlint:-options",
				"-cp", classpath, "-d", output.toString(), source.toString());
	}

	public static String getProjectPath()    { return project.toString(); }
	public static String getLibraryPath()    { return base.resolve("APKRepatcher_lib/userLibrary").toString(); }
	public static String getIconPath()       { return libraries.resolve("icon/icon.png").toString(); }
	public static String getDexPath()        { return project.resolve("dexFile").toString(); }
	public static String getDex2JarPath()    { return project.resolve("dex2Jar").toString(); }
	public static String getClassFile()      { return project.resolve("classFile").toString(); }
	public static String getJavaCodeFolder() { return project.resolve("javaCode").toString(); }
	public static String getApkSource()      { return project.resolve("apkSource").toString(); }
	public static String getApkToolSource()  { return project.resolve("apkToolSource").toString(); }
	public static String getModifiedJar()    { return project.resolve("modifiedJar").toString(); }
	public static String getModifiedDex()    { return project.resolve("modifiedDex").toString(); }
	public static String getSmaliPath()      { return project.resolve("smali").toString(); }

	public static void open(URI uri) {
		try {
			Desktop.getDesktop().browse(uri);
		} catch (IOException | UnsupportedOperationException e) {
			javax.swing.JOptionPane.showMessageDialog(null, "Open this link in your browser:\n" + uri);
		}
	}
}
