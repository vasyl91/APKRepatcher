package com.cooltrickshome;

import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;

/** Resolve only stable releases from the same major line of each bundled component. */
final class ReleaseFeed {
	static final String CENTRAL = "https://repo.maven.apache.org/maven2/";
	static final String GOOGLE = "https://dl.google.com/android/repository/";
	static final Map<String,String> MAVEN = Map.of("zip4j", "net/lingala/zip4j/zip4j", "commonio", "commons-io/commons-io",
			"rsyntaxtextarea", "com/fifesoft/rsyntaxtextarea", "flatlaf", "com/formdev/flatlaf", "gson", "com/google/code/gson/gson");
	static final Map<String,String> GITHUB = Map.of("apktool", "iBotPeaches/Apktool", "dex", "ThexXTURBOXx/dex2jar", "jadx", "skylot/jadx");

	record Release(String module, String version, String url, String checksum) {}
	interface Source { InputStream open(String url) throws IOException; }
	private final Source source;
	ReleaseFeed(Source source) { this.source = source; }

	static InputStream https(String url) throws IOException {
		URI uri = URI.create(url);
		for (int n = 0; n < 4; n++) {
			if (!"https".equals(uri.getScheme()) || !Set.of("github.com", "api.github.com", "objects.githubusercontent.com",
					"release-assets.githubusercontent.com", "repo.maven.apache.org", "dl.google.com",
					"maven-central.storage-download.googleapis.com").contains(uri.getHost())) {
				throw new IOException("Unexpected download location");
			}
			HttpURLConnection conn = (HttpURLConnection)uri.toURL().openConnection();
			conn.setInstanceFollowRedirects(false);
			conn.setRequestProperty("User-Agent", "APKRepatcher");
			conn.setConnectTimeout(8000);
			conn.setReadTimeout(15000);
			int status = conn.getResponseCode();
			if (status == 200) return conn.getInputStream();
			String next = conn.getHeaderField("Location");
			conn.disconnect();
			if (status == 404) throw new java.io.FileNotFoundException(uri.getPath());
			if (status < 300 || status >= 400 || next == null) throw new IOException(uri.getHost() + " HTTP " + status);
			uri = uri.resolve(next);
		}
		throw new IOException("Too many redirects");
	}

	private byte[] read(String url) throws IOException {
		Operation.check();
		try (InputStream input = source.open(url)) {
			byte[] bytes = input.readNBytes(8_000_001);
			if (bytes.length > 8_000_000) throw new IOException("Metadata too large");
			return bytes;
		}
	}

	private Element xml(String url) throws Exception {
		var factory = DocumentBuilderFactory.newInstance();
		factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
		factory.setAttribute(javax.xml.XMLConstants.ACCESS_EXTERNAL_DTD, "");
		factory.setAttribute(javax.xml.XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
		return factory.newDocumentBuilder().parse(new ByteArrayInputStream(read(url))).getDocumentElement();
	}

	static boolean newer(String candidate, String installed) {
		if (!candidate.matches("[0-9]{1,6}(\\.[0-9]{1,6}){1,3}")) return false;
		String[] a = candidate.split("\\."), b = installed.split("\\.");
		if (!a[0].equals(b[0])) return false;
		for (int i = 1; i < Math.max(a.length, b.length); i++) {
			int x = i < a.length ? Integer.parseInt(a[i]) : 0;
			int y = i < b.length ? Integer.parseInt(b[i]) : 0;
			if (x != y) return x > y;
		}
		return false;
	}

	private Release maven(String id, String path, String installed) throws Exception {
		String base = CENTRAL + path + "/";
		var nodes = xml(base + "maven-metadata.xml").getElementsByTagName("version");
		if (nodes.getLength() == 0) throw new IOException("No versions for " + id);
		String latest = installed;
		for (int i = 0; i < nodes.getLength(); i++) {
			String version = nodes.item(i).getTextContent().trim();
			if (newer(version, latest)) latest = version;
		}
		if (latest.equals(installed)) return null;
		String artifact = path.substring(path.lastIndexOf('/') + 1);
		String url = base + latest + "/" + artifact + "-" + latest + ".jar";
		String hash;
		try {
			hash = new String(read(url + ".sha256"), StandardCharsets.US_ASCII).trim().split("\\s+")[0];
			if (!hash.matches("(?i)[a-f0-9]{64}")) throw new IOException("Invalid Maven digest");
		} catch (java.io.FileNotFoundException absent) {
			// Some projects don't publish SHA-256 files. Compare full bytes against a second mirror.
			hash = "mirror";
		}
		return new Release(id, latest, url, hash);
	}

	private Release github(String id, String repo, String installed) throws IOException {
		var json = JsonParser.parseString(new String(read("https://api.github.com/repos/" + repo + "/releases/latest"),
				StandardCharsets.UTF_8)).getAsJsonObject();
		if (json.get("prerelease").getAsBoolean() || json.get("draft").getAsBoolean()) return null;
		String tag = json.get("tag_name").getAsString();
		String version = tag.replaceFirst("^v", "");
		if (!newer(version, installed)) return null;
		String name = switch (id) {
			case "jadx" -> "jadx-" + version + ".zip";
			case "dex" -> "dex-tools-" + version + ".zip";
			default -> "apktool_" + version + ".jar";
		};
		for (var element : json.getAsJsonArray("assets")) {
			var asset = element.getAsJsonObject();
			if (!name.equals(asset.get("name").getAsString())) continue;
			String digest = asset.get("digest").getAsString();
			if (!digest.matches("sha256:[0-9a-f]{64}")) throw new IOException("Missing release digest");
			return new Release(id, version, "https://github.com/" + repo + "/releases/download/" + tag + "/" + name, digest.substring(7));
		}
		throw new IOException("Missing official asset " + name);
	}

	private static String text(Element e, String name) {
		return e.getElementsByTagName(name).item(0).getTextContent().trim();
	}

	private List<Release> sdk(Properties versions) throws Exception {
		var packages = xml(GOOGLE + "repository2-3.xml").getElementsByTagName("remotePackage");
		if (packages.getLength() == 0) throw new IOException("No Android SDK packages");
		Map<String,Release> results = new java.util.HashMap<>();
		for (int i = 0; i < packages.getLength(); i++) {
			Element pkg = (Element)packages.item(i);
			String name = pkg.getAttribute("path");
			boolean platform = name.matches("platforms;android-\\d+\\.\\d+");
			if (!platform && !name.matches("build-tools;\\d+\\.\\d+\\.\\d+")) continue;
			String id = platform ? "platform" : "android";
			String version = platform ? name.substring("platforms;android-".length()) + "." + text(pkg, "major")
					: name.substring("build-tools;".length());
			if (!newer(version, results.containsKey(id) ? results.get(id).version : versions.getProperty(id))) continue;
			var archives = pkg.getElementsByTagName("archive");
			for (int j = 0; j < archives.getLength(); j++) {
				Element archive = (Element)archives.item(j);
				if (!platform && !"windows".equals(text(archive, "host-os"))) continue;
				Element complete = (Element)archive.getElementsByTagName("complete").item(0);
				String filename = text(complete, "url");
				String digest = text(complete, "checksum");
				if (!filename.matches("[a-zA-Z0-9_.-]+\\.zip") || !digest.matches("[a-f0-9]{40}|[a-f0-9]{64}"))
					throw new IOException("Invalid SDK package");
				results.put(id, new Release(id, version, GOOGLE + filename, digest));
			}
		}
		return List.copyOf(results.values());
	}

	List<Release> check(Properties installed) throws Exception {
		List<Release> found = new ArrayList<>();
		int step = 0;
		for (String id : installed.stringPropertyNames().stream().sorted().toList()) {
			Operation.progress("Checking " + id, 3 + step++ * 35 / installed.size());
			if (id.equals("android")) found.addAll(sdk(installed));
			if (!MAVEN.containsKey(id) && !GITHUB.containsKey(id)) continue;
			Release release = MAVEN.containsKey(id) ? maven(id, MAVEN.get(id), installed.getProperty(id))
					: github(id, GITHUB.get(id), installed.getProperty(id));
			if (release != null) found.add(release);
		}
		return found;
	}

	private void copy(String url, Path dest) throws IOException {
		try (InputStream in = source.open(url); var out = Files.newOutputStream(dest)) {
			byte[] buffer = new byte[65536];
			long bytes = 0;
			int len;
			while ((len = in.read(buffer)) != -1) {
				Operation.check();
				if ((bytes += len) > 400_000_000L) throw new IOException("Download too large");
				out.write(buffer, 0, len);
			}
		}
	}

	void download(Release release, Path file) throws IOException {
		copy(release.url, file);
		String expected = release.checksum;
		if (expected.equals("mirror")) {
			Path mirror = file.resolveSibling("mirror.jar");
			copy(release.url.replace(CENTRAL, "https://maven-central.storage-download.googleapis.com/maven2/"), mirror);
			expected = LibrarySet.hash(mirror, "SHA-256");
			Files.delete(mirror);
		}
		if (!LibrarySet.hash(file, expected.length() == 40 ? "SHA-1" : "SHA-256").equalsIgnoreCase(expected)) {
			throw new IOException("Checksum mismatch for " + release.module);
		}
	}
}
