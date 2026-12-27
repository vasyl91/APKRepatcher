package com.cooltrickshome;

import javax.swing.SwingUtilities;

/** Send process output to the Swing event thread, or to stdout for CLI tests. */
public final class ConsoleViewer {
	public static void cleanConsole() {
		SwingUtilities.invokeLater(() -> APKRepatcher.consoleArea.setText(""));
	}

	public static void setText(String text) {
		if (APKRepatcher.consoleArea == null) {
			System.out.println(text);
			return;
		}
		SwingUtilities.invokeLater(() -> {
			APKRepatcher.consoleArea.append(text + "\n");
			APKRepatcher.consoleArea.setCaretPosition(APKRepatcher.consoleArea.getDocument().getLength());
		});
	}
}
