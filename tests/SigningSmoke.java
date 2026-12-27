package com.cooltrickshome;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

public final class SigningSmoke {
	public static void main(String[] args) throws Exception {
		Path test = Path.of(args[0]);
		for (String type : new String[] {"jks", "p12"}) {
			Path store = test.resolveSibling("test." + type);
			String output = test.resolveSibling(type + ".apk").toString();
			char[] password = System.getenv("FIXTURE_STORE").toCharArray();
			char[] entry = type.equals("p12") ? new char[0] : System.getenv("FIXTURE_KEY").toCharArray();
			try (SigningKey key = SigningKey.custom(store, "fixture", password, entry)) {
				Utility.signApk(test.toString(), output, key);
			}
			if (!Arrays.equals(password, new char[password.length]) || !Arrays.equals(entry, new char[entry.length])) {
				throw new AssertionError("Password was not cleared");
			}
			byte[] good = Files.readAllBytes(Path.of(output));
			try (SigningKey wrong = SigningKey.custom(store, "fixture", "incorrect".toCharArray(), new char[0])) {
				Utility.signApk(test.toString(), output, wrong);
				throw new AssertionError("Signed despite wrong password");
			} catch (IOException expected) {
				if (!Arrays.equals(good, Files.readAllBytes(Path.of(output)))) throw new AssertionError("Output lost");
			}
		}
		System.out.println("Custom keys, password clearing and error handling passed");
	}
}
