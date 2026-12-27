package com.cooltrickshome;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.apache.commons.io.FileUtils;

/** All editor paths are relative to javaCode or smali, starting with classes[N].dex. */
final class EditorFiles {
	private static Path changeExtension(Path source, String extension) {
		String name = source.getFileName().toString();
		return source.resolveSibling(name.substring(0, name.lastIndexOf('.')) + extension);
	}

	// Older JADX builds inserted an extra "sources" directory above the packages.
	private static Path packagePath(Path source) {
		Path dex = source.getName(0);
		if (source.getNameCount() > 2 && source.getName(1).toString().equals("sources")
				&& !Files.exists(smaliRoot(dex).resolve(changeExtension(source.subpath(1, source.getNameCount()), ".smali")))) {
			return dex.resolve(source.subpath(2, source.getNameCount()));
		}
		return source;
	}

	private static Path smaliRoot(Path dex) {
		String base = dex.toString().replace(".dex", "");
		return Path.of(Utility.getApkToolSource(), base.equals("classes") ? "smali" : "smali_" + base);
	}

	static Path compile(Path source, String text, boolean forSmali) throws Exception {
		Path relative = packagePath(source);
		Path root = Path.of(forSmali ? Utility.getSmaliPath() : Utility.getClassFile());
		Path work = Files.createTempDirectory(Utility.project, "compile-");
		try {
			Path input = Files.writeString(work.resolve(relative.getFileName()), text);
			Path output = Files.createDirectory(work.resolve("classes"));
			Path destination = root.resolve(relative.getName(0));
			Utility.compileFile(input, destination, output);
			Path compiled = changeExtension(relative.subpath(1, relative.getNameCount()), ".class");
			if (!Files.isRegularFile(output.resolve(compiled))) {
				throw new IOException("Class name or package does not match " + source);
			}
			if (forSmali) Operation.check(); else Operation.commit();
			FileUtils.copyDirectory(output.toFile(), destination.toFile());
			if (!forSmali) Utility.writeFile(Path.of(Utility.getJavaCodeFolder()).resolve(source).toString(), text);
			return destination.resolve(compiled);
		} finally {
			FileUtils.deleteDirectory(work.toFile());
		}
	}

	static List<Path> generateSmali(Path source, String text) throws Exception {
		Operation.progress("Compiling Java", 15);
		Path compiled = compile(source, text, true);
		Operation.progress("Generating Smali", 55);
		String base = changeExtension(compiled, "").getFileName().toString();
		List<Path> results = new ArrayList<>();
		Path root = Path.of(Utility.getSmaliPath());
		Path work = Files.createTempDirectory(root, "generate-");
		try {
			for (String name : Utility.searchInternalClass(base, ".class", compiled.getParent().toFile())) {
				Path dex = work.resolve("compiled.dex");
				Utility.jar2Dex(compiled.resolveSibling(name).toString(), dex.toString());
				Path folder = Files.createTempDirectory(work, "smali-");
				Utility.changeDex2Smali(dex.toFile(), folder.toFile());
				// dex2jar escapes package separators as -u002f. Use the actual output of this one-class conversion.
				Path target = changeExtension(compiled.resolveSibling(name), ".smali");
				try (Stream<Path> files = Files.walk(folder)) {
					List<Path> generated = files.filter(path -> path.toString().endsWith(".smali")).toList();
					if (generated.size() != 1) throw new IOException("Expected one Smali file for " + name);
					Files.copy(generated.get(0), target, StandardCopyOption.REPLACE_EXISTING);
				}
				results.add(root.relativize(target));
			}
			return results;
		} finally {
			FileUtils.deleteDirectory(work.toFile());
		}
	}

	static List<Path> originalSmali(Path source) throws IOException {
		Path relative = changeExtension(packagePath(source), ".smali");
		Path file = smaliRoot(relative.getName(0)).resolve(relative.subpath(1, relative.getNameCount()));
		List<Path> files = new ArrayList<>();
		for (File smali : relatedFiles(file)) {
			Path path = relative.resolveSibling(smali.getName());
			FileUtils.copyFile(smali, Path.of(Utility.getSmaliPath()).resolve(path).toFile());
			files.add(path);
		}
		return files;
	}

	private static List<File> relatedFiles(Path file) {
		String name = changeExtension(file, "").getFileName().toString();
		return Utility.searchInternalSmali(name, ".smali", file.getParent().toFile());
	}

	static Path javaSource(Path smali) {
		String name = changeExtension(smali, "").getFileName().toString().split("\\$", 2)[0] + ".java";
		Path source = smali.resolveSibling(name);
		Path legacy = source.getName(0).resolve("sources").resolve(source.subpath(1, source.getNameCount()));
		Path root = Path.of(Utility.getJavaCodeFolder());
		return !Files.exists(root.resolve(source)) && Files.exists(root.resolve(legacy)) ? legacy : source;
	}

	static String applySmali(Path relative, String text) throws Exception {
		Path root = Path.of(Utility.getSmaliPath());
		Path file = root.resolve(relative);
		Files.writeString(file, text);
		Path work = Files.createTempDirectory(root, "assemble-");
		try {
			Path input = Files.createDirectory(work.resolve("input"));
			for (File smali : relatedFiles(file)) {
				Files.copy(smali.toPath(), input.resolve(smali.getName()));
			}
			File dex = work.resolve("compiled.dex").toFile();
			Operation.progress("Assembling Smali", 15);
			Utility.changeSmali2Dex(input.toFile(), dex);
			Path classes = Files.createDirectory(work.resolve("classes"));
			Operation.progress("Generating classes", 45);
			Utility.changeDex2Jar(dex, classes.toFile());
			Operation.progress("Restoring Java source", 75);
			Path java = work.resolve("java");
			Utility.decompileJar2Java(dex, java.toString());
			Path source = javaSource(relative);
			Path path = packagePath(source);
			String code = Files.readString(java.resolve(path.subpath(1, path.getNameCount())));
			Operation.commit();
			FileUtils.copyDirectory(classes.toFile(), new File(Utility.getClassFile(), relative.getName(0).toString()));
			Utility.writeFile(Path.of(Utility.getJavaCodeFolder()).resolve(source).toString(), code);
			return code;
		} finally {
			FileUtils.deleteDirectory(work.toFile());
		}
	}
}
