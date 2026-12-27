package com.cooltrickshome;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static com.cooltrickshome.ProcessHandler.jdkTool;
import static com.cooltrickshome.ProcessHandler.run;

/** One signing request. The caller owns it and must close it, including on cancellation. */
final class SigningKey implements AutoCloseable {
	final Path file;
	final String alias;
	final boolean debug;
	private final char[] storePassword;
	private final char[] keyPassword;

	private SigningKey(Path file, String alias, char[] store, char[] key, boolean debug) {
		this.file = file;
		this.alias = alias;
		this.storePassword = store;
		this.keyPassword = key;
		this.debug = debug;
	}

	static SigningKey debug() {
		return new SigningKey(Path.of(System.getProperty("user.home"), ".apkrepatcher", "debug.p12"),
				"debug", "android".toCharArray(), "android".toCharArray(), true);
	}

	static SigningKey custom(Path file, String alias, char[] store, char[] key) {
		return new SigningKey(file.toAbsolutePath(), alias, store, key.length == 0 ? store : key, false);
	}

	void sign(String signer, String aligned, Path signed) throws IOException, InterruptedException {
		if (debug && Files.notExists(file)) {
			Files.createDirectories(file.getParent());
			run(jdkTool("keytool"), "-genkeypair", "-keystore", file.toString(), "-storetype", "PKCS12",
					"-alias", "debug", "-storepass", "android", "-keypass", "android", "-keyalg", "RSA",
					"-keysize", "2048", "-validity", "10000", "-dname", "CN=APKRepatcher Debug");
		}
		if (!Files.isRegularFile(file) || alias.isBlank()) throw new IOException("Check the signing key file and alias.");
		ProcessHandler.runWithInput(new char[][] { storePassword, keyPassword },
				jdkTool("java"), "-Xmx" + Utility.memoryAllocated + Utility.memUnit, "-jar", signer,
				"sign", "--ks", file.toString(), "--ks-key-alias", alias, "--ks-pass", "stdin",
				"--key-pass", "stdin", "--pass-encoding", "utf-8", "--v4-signing-enabled", "false",
				"--out", signed.toString(), aligned);
	}

	@Override
	public void close() {
		Arrays.fill(storePassword, '\0');
		Arrays.fill(keyPassword, '\0');
	}
}
