package com.cooltrickshome;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;

/** Immutable library installations. The running JVM keeps its own class path until restart. */
final class LibrarySet {
	static final Set<String> GUI = Set.of("zip4j", "commonio", "rsyntaxtextarea", "flatlaf", "gson");
	static final String ACTIVE = "apkrepatcher.librarySet";
	static final String BUNDLED = "APKRepatcher_lib";

	static Path updates(Path base) {
		return base.resolve(".library-updates");
	}

	static Path root(Path base) {
		String id = System.getProperty(ACTIVE);
		return id == null ? base.resolve(BUNDLED) : snapshot(base, id);
	}

	static Path snapshot(Path base, String id) {
		if (!id.matches("set-[0-9]+")) throw new IllegalArgumentException("Invalid update identifier");
		return updates(base).resolve(id);
	}

	static Properties read(Path root, String file) throws IOException {
		Properties props = new Properties();
		try (InputStream input = root.getFileName().toString().equals(BUNDLED)
				? LibrarySet.class.getResourceAsStream("/" + file) : Files.newInputStream(root.resolve(file))) {
			if (input != null) props.load(input);
		}
		return props;
	}

	static void write(Path path, Properties data) throws IOException {
		try (var out = Files.newOutputStream(path)) {
			data.store(out, null);
		}
	}

	static String hash(Path path, String algorithm) throws IOException {
		try (var stream = Files.newInputStream(path)) {
			var digest = MessageDigest.getInstance(algorithm);
			byte[] buf = new byte[65536];
			int n;
			while ((n = stream.read(buf)) >= 0) {
				Operation.check();
				digest.update(buf, 0, n);
			}
			return HexFormat.of().formatHex(digest.digest());
		} catch (java.security.NoSuchAlgorithmException e) {
			throw new IOException(e);
		}
	}

	static String classpath(Path root, Set<String> folders) throws IOException {
		Properties index = read(root, "libraries.properties");
		if (index.isEmpty()) return folders.stream().map(f -> root.resolve(f) + File.separator + "*")
				.collect(Collectors.joining(File.pathSeparator));
		return index.stringPropertyNames().stream().filter(n -> n.endsWith(".jar")
				&& folders.contains(n.split("/", 2)[0])).sorted().map(n -> root.resolve(n).toString())
				.collect(Collectors.joining(File.pathSeparator));
	}

	static void verify(Path base, Path root) throws IOException {
		Properties index = read(root, "libraries.properties");
		Properties bundled = read(base.resolve(BUNDLED), "libraries.properties");
		if (index.isEmpty() || !read(root, "versions.properties").keySet()
				.equals(read(base.resolve(BUNDLED), "versions.properties").keySet())) {
			throw new IOException("Incomplete update index");
		}
		for (String file : bundled.stringPropertyNames()) {
			String folder = file.split("/", 2)[0];
			if (GUI.contains(folder) || folder.equals("dex") || folder.equals("jadx")) {
				if (index.stringPropertyNames().stream().noneMatch(n -> n.startsWith(folder + "/") && n.endsWith(".jar")))
					throw new IOException("Missing " + folder);
			} else if (!index.containsKey(file)) throw new IOException("Missing " + file);
		}
		for (String file : index.stringPropertyNames()) {
			if (!file.matches("[A-Za-z0-9]+/[a-zA-Z0-9_.+-]+") || !index.getProperty(file)
					.equals(hash(root.resolve(file), "SHA-256"))) throw new IOException("Invalid library " + file);
		}
	}

	static void select(Path base, Path root) throws IOException {
		Path dir = updates(base);
		Path tmp = Files.createTempFile(dir, "pending-", ".txt");
		try {
			Files.writeString(tmp, root.getFileName().toString());
			Files.move(tmp, dir.resolve("active.txt"), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(tmp);
		}
	}

	static List<String> command(Path jar, Path root, boolean check) throws IOException {
		String exe = check || File.separatorChar != '\\' ? "java" : "javaw";
		return new ArrayList<>(List.of(ProcessHandler.jdkTool(exe), "-D" + ACTIVE + "=" + root.getFileName(),
				"-cp", classpath(root, GUI) + File.pathSeparator + jar, "com.cooltrickshome.Launcher"));
	}

	// Run after the Java 8 handoff, before any Swing, FlatLaf or application classes are loaded.
	static boolean route(File jar, String[] args, boolean check) throws Exception {
		Path base = jar.toPath().getParent();
		if (System.getProperty(ACTIVE) != null) {
			verify(base, root(base));
			return false;
		}
		Path marker = updates(base).resolve("active.txt");
		if (!Files.isRegularFile(marker)) return false;
		try {
			Path active = snapshot(base, Files.readString(marker).trim());
			verify(base, active);
			var cmd = command(jar.toPath(), active, check);
			cmd.addAll(List.of(args));
			Process child = new ProcessBuilder(cmd).directory(base.toFile()).inheritIO().start();
			if (check) System.exit(child.waitFor());
			return true;
		} catch (IOException | IllegalArgumentException error) {
			if (check) throw error;
			System.setProperty("apkrepatcher.updateError", error.toString());
			return false;
		}
	}
}
