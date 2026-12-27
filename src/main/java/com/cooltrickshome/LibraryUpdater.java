package com.cooltrickshome;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.zip.ZipFile;
import org.apache.commons.io.FileUtils;

/** Stage and test a complete set. Never replace a JAR or a native library in use. */
final class LibraryUpdater {
	private final ReleaseFeed feed;
	LibraryUpdater(ReleaseFeed feed) { this.feed = feed; }

	static boolean pending() {
		try {
			Path marker = LibrarySet.updates(Utility.base).resolve("active.txt");
			String selected = Files.isRegularFile(marker) ? Files.readString(marker).trim() : LibrarySet.BUNDLED;
			return !selected.equals(Utility.libraries.getFileName().toString());
		} catch (IOException e) {
			return true;
		}
	}

	static void restore() throws IOException {
		Files.deleteIfExists(LibrarySet.updates(Utility.base).resolve("active.txt"));
	}

	String update() throws Exception {
		if (pending()) return "Restart APKRepatcher to finish switching libraries.";
		Properties versions = LibrarySet.read(Utility.libraries, "versions.properties");
		if (versions.isEmpty()) throw new IOException("Library updates require a packaged build.");
		List<ReleaseFeed.Release> releases = feed.check(versions);
		if (releases.isEmpty()) return "Libraries are up to date.";
		install(releases);
		return "Updated " + String.join(", ", releases.stream().map(r -> r.module() + " " + r.version()).toList())
				+ ". Restart APKRepatcher to use the new libraries.";
	}

	void install(List<ReleaseFeed.Release> changes) throws Exception {
		Path dir = Files.createDirectories(LibrarySet.updates(Utility.base));
		Path set = Files.createTempDirectory(dir, "set-");
		boolean installed = false;
		try {
			Properties versions = LibrarySet.read(Utility.libraries, "versions.properties");
			Properties files = LibrarySet.read(Utility.libraries, "libraries.properties");
			for (String file : files.stringPropertyNames()) {
				Operation.check();
				String folder = file.split("/", 2)[0];
				if (changes.stream().anyMatch(r -> folder(r.module()).equals(folder))) continue;
				Path dest = set.resolve(file);
				Files.createDirectories(dest.getParent());
				Files.copy(Utility.libraries.resolve(file), dest);
				if (!LibrarySet.hash(dest, "SHA-256").equals(files.getProperty(file))) {
					throw new IOException("Damaged local library " + file);
				}
			}
			int i = 0;
			for (var release : changes) {
				String id = release.module();
				Operation.progress("Updating " + id + " " + release.version(), 40 + 40 * i++ / changes.size());
				Path download = set.resolve("download.tmp");
				feed.download(release, download);
				extract(release, download, Files.createDirectory(set.resolve(folder(id))));
				Files.deleteIfExists(download);
				versions.setProperty(id, release.version());
			}
			Operation.progress("Checking library integrity", 82);
			Properties index = new Properties();
			try (var paths = Files.walk(set)) {
				for (Path path : paths.filter(Files::isRegularFile).toList()) {
					index.put(set.relativize(path).toString().replace('\\', '/'), LibrarySet.hash(path, "SHA-256"));
				}
			}
			LibrarySet.write(set.resolve("versions.properties"), versions);
			LibrarySet.write(set.resolve("libraries.properties"), index);
			LibrarySet.verify(Utility.base, set);
			Operation.progress("Testing updated tools", 90);
			probe(set);
			Operation.commit();
			LibrarySet.select(Utility.base, set);
			installed = true;
		} finally {
			if (!installed) FileUtils.deleteDirectory(set.toFile());
		}
	}

	private static String folder(String id) { return id.equals("platform") ? "userLibrary" : id; }

	private static void extract(ReleaseFeed.Release r, Path download, Path folder) throws IOException {
		String id = r.module();
		if (LibrarySet.GUI.contains(id) || id.equals("apktool")) {
			String name = id.equals("apktool") ? "apktool.jar" : r.url().substring(r.url().lastIndexOf('/') + 1);
			if (!name.matches("[a-zA-Z0-9._-]+\\.jar")) throw new IOException("Unexpected JAR name");
			Files.move(download, folder.resolve(name));
			return;
		}
		long total = 0;
		try (ZipFile zip = new ZipFile(download.toFile())) {
			for (var entry : java.util.Collections.list(zip.entries())) {
				Operation.check();
				String path = entry.getName();
				String name = path.substring(path.lastIndexOf('/') + 1);
				if (entry.isDirectory() || !name.matches("[a-zA-Z0-9_.+-]+")) continue;
				boolean keep = switch (id) {
					case "jadx" -> path.equals("lib/jadx-" + r.version() + "-all.jar");
					case "dex" -> path.equals("dex-tools-" + r.version() + "/lib/" + name) && name.endsWith(".jar");
					case "platform" -> path.matches("[^/]+/android\\.jar");
					case "android" -> path.matches("[^/]+/(lib/(apksigner|d8)\\.jar|zipalign\\.exe|libwinpthread-1\\.dll)");
					default -> false;
				};
				if (!keep) continue;
				if (entry.getSize() < 0 || (total += entry.getSize()) > 600_000_000L) throw new IOException("Invalid archive size");
				try (var in = zip.getInputStream(entry)) {
					Files.copy(in, folder.resolve(name));
				}
			}
		}
	}

	private static void probe(Path set) throws Exception {
		Path jar = Path.of(LibraryUpdater.class.getProtectionDomain().getCodeSource().getLocation().toURI());
		var command = LibrarySet.command(jar, set, true);
		command.add("--check");
		ProcessHandler.run(command.toArray(String[]::new));
		String java = ProcessHandler.jdkTool("java");
		ProcessHandler.run(java, "-jar", set.resolve("apktool/apktool.jar").toString(), "--version");
		ProcessHandler.run(java, "-cp", LibrarySet.classpath(set, Set.of("jadx")), "jadx.cli.JadxCLI", "--version");
		String dex = LibrarySet.classpath(set, Set.of("dex"));
		for (String tool : List.of("com.googlecode.dex2jar.tools.Dex2jarCmd", "com.googlecode.d2j.smali.BaksmaliCmd",
				"com.googlecode.d2j.smali.SmaliCmd")) ProcessHandler.run(java, "-cp", dex, tool, "--help");
		ProcessHandler.run(java, "-cp", set.resolve("android/d8.jar").toString(), "com.android.tools.r8.D8", "--version");
		ProcessHandler.run(java, "-jar", set.resolve("android/apksigner.jar").toString(), "version");
		try (ZipFile platform = new ZipFile(set.resolve("userLibrary/android.jar").toFile())) {
			if (platform.getEntry("android/app/Activity.class") == null) throw new IOException("Incomplete Android platform");
		}
	}

	public static void main(String[] args) throws Exception {
		var versions = LibrarySet.read(Utility.libraries, "versions.properties");
		System.out.println("Installed " + versions);
		System.out.println("Available updates " + new ReleaseFeed(ReleaseFeed::https).check(versions));
	}
}
