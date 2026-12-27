package com.cooltrickshome;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.concurrent.CancellationException;

public class UpdateSmoke {
	private static void check(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
	}

	private static InputStream bytes(String value) {
		return new ByteArrayInputStream(value.getBytes(StandardCharsets.UTF_8));
	}

	public static void main(String[] args) throws Exception {
		Path lib = Utility.libraries;
		Properties versions = LibrarySet.read(lib, "versions.properties");
		check(versions.size() == 10, "missing version data");
		String current = versions.getProperty("zip4j");
		String next = current + ".1";
		check(ReleaseFeed.newer("1.11", "1.9.4") && !ReleaseFeed.newer("2.0", "1.9")
				&& !ReleaseFeed.newer("1.3-rc1", "1.2"), "version filtering");
		Path jar = lib.resolve("zip4j/zip4j-" + current + ".jar");
		String hash = LibrarySet.hash(jar, "SHA-256");
		boolean[] damaged = {true};
		// The simulated newer release contains the known local JAR. No internet required.
		ReleaseFeed feed = new ReleaseFeed(url -> {
			if (url.endsWith("maven-metadata.xml")) {
				String v = url.contains("/zip4j/") ? next : "0.1.0";
				return bytes("<metadata><version>" + v + "</version></metadata>");
			}
			if (url.endsWith("releases/latest")) return bytes("{\"draft\":false,\"prerelease\":false,\"tag_name\":\"v0.1\"}");
			if (url.endsWith("repository2-3.xml")) return bytes("<repository><remotePackage path='ignore'/></repository>");
			if (url.endsWith(".sha256")) return bytes(damaged[0] ? "0".repeat(64) : hash);
			if (url.endsWith(".jar")) return Files.newInputStream(jar);
			throw new IOException("Unexpected URL " + url);
		});
		LibraryUpdater updater = new LibraryUpdater(feed);
		try {
			updater.update();
			throw new AssertionError("corrupt update accepted");
		} catch (IOException expected) {
			check(expected.getMessage().contains("Checksum mismatch"), "wrong update failure: " + expected);
		}
		check(!LibraryUpdater.pending(), "failed update activated");
		damaged[0] = false;
		Operation[] op = new Operation[1];
		op[0] = new Operation(step -> { if (step.percent() >= 40) op[0].cancel(); });
		try {
			op[0].execute(updater::update);
			throw new AssertionError("update not cancelled");
		} catch (CancellationException | java.nio.channels.ClosedByInterruptException expected) {
			check(!LibraryUpdater.pending(), "cancelled update activated");
		}
		String result = updater.update();
		check(result.contains(next) && LibraryUpdater.pending(), "new release not staged");
		Path base = Utility.base;
		Path chosen = LibrarySet.snapshot(base, Files.readString(LibrarySet.updates(base).resolve("active.txt")));
		check(Files.isRegularFile(chosen.resolve("zip4j/zip4j-" + next + ".jar")), "candidate not installed");
		String app = base.resolve("APKRepatcher.jar").toString();
		ProcessHandler.run(ProcessHandler.jdkTool("java"), "-jar", app, "--check");
		Files.writeString(chosen.resolve("zip4j/zip4j-" + next + ".jar"), "bad");
		try {
			ProcessHandler.run(ProcessHandler.jdkTool("java"), "-jar", app, "--check");
			throw new AssertionError("broken update accepted at startup");
		} catch (ProcessHandler.ToolFailure expected) {
			check(expected.code != 0, "missing check failure");
		}
		LibraryUpdater.restore();
		check(!LibraryUpdater.pending() && hash.equals(LibrarySet.hash(jar, "SHA-256")), "rollback failed");
		ProcessHandler.run(ProcessHandler.jdkTool("java"), "-jar", app, "--check");
		System.out.println("Update integrity, cancellation, installation, restart and rollback passed");
	}
}
