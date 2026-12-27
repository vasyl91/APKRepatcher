package com.cooltrickshome;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Run tools without a shell and always propagate failures to the calling action. */
final class ProcessHandler {
	private static final Set<Process> running = ConcurrentHashMap.newKeySet();

	static final class ToolFailure extends IOException {
		private static final long serialVersionUID = 1L;
		final int code;

		ToolFailure(String program, int code) {
			super(Path.of(program).getFileName() + " exited with code " + code + ". See console.");
			this.code = code;
		}
	}

	static String jdkTool(String name) {
		return Path.of(System.getProperty("java.home"), "bin", name + (java.io.File.separatorChar == '\\' ? ".exe" : "")).toString();
	}

	static void run(String... command) throws IOException, InterruptedException {
		runWithInput(new char[0][], command);
	}

	static void runWithInput(char[][] input, String... command) throws IOException, InterruptedException {
		Operation.check();
		String[] display = command.clone();
		for (int i = 1; i < command.length; i++) {
			if (command[i - 1].matches("--?(storepass|keypass|ks-pass|key-pass)")) display[i] = "***";
		}
		ConsoleViewer.setText(String.join(" ", display));
		Process process = new ProcessBuilder(command).directory(Utility.base.toFile()).redirectErrorStream(true).start();
		running.add(process);
		try {
			Thread output = new Thread(() -> {
				try (BufferedReader lines = process.inputReader()) {
					lines.lines().forEach(ConsoleViewer::setText);
				} catch (IOException | java.io.UncheckedIOException e) {
					ConsoleViewer.setText(e.getMessage());
				}
			}, "APKRepatcher tool output");
			output.start();
			try (var writer = process.outputWriter(java.nio.charset.StandardCharsets.UTF_8)) {
				for (char[] line : input) {
					writer.write(line);
					writer.newLine();
				}
			}
			int code = process.waitFor();
			output.join();
			Operation.check();
			if (code != 0) {
				throw new ToolFailure(command[0], code);
			}
		} finally {
			if (process.isAlive()) {
				process.descendants().forEach(ProcessHandle::destroyForcibly);
				process.destroyForcibly().waitFor();
			}
			running.remove(process);
		}
	}

	static int runningCount() { return running.size(); }
}
