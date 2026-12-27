package com.cooltrickshome;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.imageio.ImageIO;
import javax.swing.*;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rtextarea.RTextScrollPane;

public class UiSmoke {
	private static void check(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
	}

	private static void render(APKRepatcher app, String name) {
		if (System.getProperty("preview") == null) return;
		var pane = app.frame.getRootPane();
		app.frame.validate();
		BufferedImage image = new BufferedImage(pane.getWidth(), pane.getHeight(), BufferedImage.TYPE_INT_RGB);
		var graphics = image.createGraphics();
		pane.printAll(graphics);
		graphics.dispose();
		try {
			ImageIO.write(image, "png", Path.of(System.getProperty("preview"), name + ".png").toFile());
		} catch (Exception e) { throw new AssertionError(e); }
	}

	public static void main(String[] args) throws Exception {
		if (args.length > 0) {
			Thread.sleep(30_000);
			return;
		}
		System.setProperty("flatlaf.animatedLafChange", "false");
		var app = new APKRepatcher();
		Path example = Files.writeString(Path.of("Example.java").toAbsolutePath(), "class Example { }");
		AtomicBoolean success = new AtomicBoolean();
		try {
			SwingUtilities.invokeAndWait(() -> {
				app.createWindow(false);
				check(app.frame.getTitle().equals("APKRepatcher " + app.version), "version");
				render(app, "welcome");
				app.openEditor(example.getFileName(), example.getParent().toString());
				var scroll = (RTextScrollPane)APKRepatcher.tabPane.getSelectedComponent();
				var editor = (RSyntaxTextArea)scroll.getViewport().getView();
				editor.append("\n// unsaved");
				var bg = editor.getBackground();
				JMenu settings = app.frame.getJMenuBar().getMenu(4);
				for (int i = 0; i < settings.getItemCount(); i++) {
					var item = settings.getItem(i);
					if (item != null && item.getText().equals("Dark mode")) item.doClick(0);
				}
				check(!new AppSettings(Utility.base).dark(), "theme was not persisted");
				check(!editor.getBackground().equals(bg) && editor.getText().contains("unsaved"), "editor lost text or theme");
				check(app.frame.getContentPane().getBackground().getRed() > 150, "panel stayed dark");
				check(APKRepatcher.tabPane.getTitleAt(0).startsWith("*"), "unsaved marker lost");
				render(app, "light");
				app.runTask("Cancel test", () -> {
					Operation.progress("Running a test tool", 42);
					ProcessHandler.run(ProcessHandler.jdkTool("java"), "-cp", System.getProperty("java.class.path"),
							UiSmoke.class.getName(), "sleep");
					return true;
				}, success::set);
			});
			long timeout = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
			AtomicBoolean ready = new AtomicBoolean();
			while (!ready.get() && System.nanoTime() < timeout) {
				Thread.sleep(50);
				SwingUtilities.invokeAndWait(() -> ready.set(app.progress.getValue() == 42 && ProcessHandler.runningCount() == 1));
			}
			check(ready.get(), "tool or progress did not start");
			SwingUtilities.invokeAndWait(() -> {
				render(app, "progress");
				app.cancelButton.doClick(0);
			});
			AtomicBoolean cancelled = new AtomicBoolean();
			while (!cancelled.get() && System.nanoTime() < timeout) {
				Thread.sleep(50);
				SwingUtilities.invokeAndWait(() -> cancelled.set("Cancelled".equals(app.status.getText())
						&& !app.progress.isVisible() && app.frame.getJMenuBar().getMenu(0).isEnabled()));
			}
			check(cancelled.get() && ProcessHandler.runningCount() == 0 && !success.get(), "cancel left a worker running");
			System.out.println("Theme, editor, progress and cancellation passed");
		} finally {
			SwingUtilities.invokeAndWait(() -> { if (app.frame != null) app.frame.dispose(); });
		}
	}
}
