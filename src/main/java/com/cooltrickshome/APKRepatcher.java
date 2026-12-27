package com.cooltrickshome;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Insets;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingConstants;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Toolkit;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JTree;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.text.DefaultCaret;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.TreeNode;
import javax.swing.tree.TreePath;
import javax.swing.tree.TreeSelectionModel;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rsyntaxtextarea.SyntaxConstants;
import org.fife.ui.rtextarea.RTextScrollPane;
import org.fife.ui.rtextarea.SearchContext;
import org.fife.ui.rtextarea.SearchEngine;

/**
 * Shows GUI with options
 * @author csanuragjain
 * https://cooltrickshome.blogspot.com
 */
public class APKRepatcher implements Runnable {

	private DefaultMutableTreeNode root;
	private JTree tree;
	static JTextArea consoleArea;
	private JTextField searchField, repWithField;
	private JCheckBox backSearch, regexCB, matchCaseCB, wholeWord,markAll;
	static ClosableTabbedPane tabPane = null;
	static JMenuItem updateSoft;
	private JSplitPane splitPane = null, splitPaneInternal;
	JLabel memLabel;
	JFrame frame = null;
	final String version = java.util.Objects.toString(APKRepatcher.class.getPackage().getImplementationVersion(), "dev");
	final String title = "APKRepatcher " + version;
	private Runnable selectPage;
	String howToUseURL = "https://cooltrickshome.blogspot.com/2017/03/apkrepatcher-now-decompile-recompile.html";
	String gitURL = "https://github.com/vasyl91/APKRepatcher/releases";
	static Font globalFont = new Font("Consolas", Font.PLAIN, 16);

	@Override
	public void run() {
		createWindow(true);
	}

	void createWindow(boolean show) {
		Appearance.install(settingsFile.dark());
		frame = new JFrame(title);
		ImageIcon imgIcon = new ImageIcon(Utility.getIconPath());
		frame.setIconImage(imgIcon.getImage());
		frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
		JMenuBar menuBar = new JMenuBar();
		JMenu file = new JMenu("File");
		JMenu edit = new JMenu("Edit");
		JMenu extra = new JMenu("Extra");
		JMenu advanced = new JMenu("Advanced");
		JMenu settings = new JMenu("Settings");
		JMenu help = new JMenu("Help");

		JMenuItem memory = new JMenuItem("Change Memory Allocation");
		settings.add(memory);
		JMenuItem signing = new JMenuItem("Signing key...");
		settings.add(signing);
		signing.addActionListener(event -> {
			settingsFile.configureKey(frame);
			keyLabel.setText("Key  " + settingsFile.keyName());
		});
		JCheckBoxMenuItem darkMode = new JCheckBoxMenuItem("Dark mode", settingsFile.dark());
		settings.add(darkMode);
		darkMode.addActionListener(event -> {
			settingsFile.save("dark", Boolean.toString(darkMode.isSelected()));
			changeAppearance(darkMode.isSelected());
		});
		settings.addSeparator();
		JCheckBoxMenuItem auto = new JCheckBoxMenuItem("Automatic library updates", settingsFile.autoUpdate());
		auto.addActionListener(event -> {
			settingsFile.save("autoUpdate", Boolean.toString(auto.isSelected()));
			if (auto.isSelected()) updateLibraries(false);
		});
		settings.add(auto);
		JMenuItem check = new JMenuItem("Update libraries now");
		settings.add(check);
		check.addActionListener(event -> updateLibraries(false));
		JMenuItem restore = new JMenuItem("Restore bundled libraries");
		settings.add(restore);
		restore.addActionListener(event -> {
			try {
				LibraryUpdater.restore();
				auto.setSelected(false);
				settingsFile.save("autoUpdate", "false");
				status.setText("Bundled libraries selected. Restart to apply.");
			} catch (IOException e) {
				JOptionPane.showMessageDialog(frame, e.getMessage());
			}
		});
		JMenuItem open = new JMenuItem("Open APK");
		open.setAccelerator(KeyStroke.getKeyStroke('O', Toolkit
				.getDefaultToolkit().getMenuShortcutKeyMaskEx()));
		file.add(open);
		file.addSeparator();
		JMenuItem openProj = new JMenuItem("Open Project");
		openProj.setAccelerator(KeyStroke.getKeyStroke('P', Toolkit
				.getDefaultToolkit().getMenuShortcutKeyMaskEx()));
		file.add(openProj);
		file.addSeparator();
		JMenuItem save = new JMenuItem("Compile & Save", KeyEvent.VK_S);
		save.setAccelerator(KeyStroke.getKeyStroke('S', Toolkit
				.getDefaultToolkit().getMenuShortcutKeyMaskEx()));
		file.add(save);
		file.addSeparator();
		JMenuItem build = new JMenuItem("Build APK");
		build.setAccelerator(KeyStroke.getKeyStroke('B', Toolkit
				.getDefaultToolkit().getMenuShortcutKeyMaskEx()));
		file.add(build);
		JMenuItem incFont = new JMenuItem("Increase Code Fontsize");
		incFont.setAccelerator(KeyStroke.getKeyStroke('I', Toolkit
				.getDefaultToolkit().getMenuShortcutKeyMaskEx()));
		edit.add(incFont);
		edit.addSeparator();
		JMenuItem decFont = new JMenuItem("Decrease Code Fontsize");
		decFont.setAccelerator(KeyStroke.getKeyStroke('D', Toolkit
				.getDefaultToolkit().getMenuShortcutKeyMaskEx()));
		edit.add(decFont);
		edit.addSeparator();
		JMenuItem removeAllTab = new JMenuItem("Remove all tabs");
		edit.add(removeAllTab);
		JMenuItem extractAPK = new JMenuItem("Extract APK - APKTOOL");
		extra.add(extractAPK);
		extra.addSeparator();
		JMenuItem dex2Jar = new JMenuItem("Convert Dex to Jar");
		extra.add(dex2Jar);
		extra.addSeparator();
		JMenuItem dex2Class = new JMenuItem("Convert Dex to Class");
		extra.add(dex2Class);
		extra.addSeparator();
		JMenuItem jar2Dex = new JMenuItem("Convert Jar/Class to Dex");
		extra.add(jar2Dex);
		extra.addSeparator();
		JMenuItem class2Smali = new JMenuItem("Convert Class to Smali");
		extra.add(class2Smali);
		extra.addSeparator();
		JMenuItem smali2Class = new JMenuItem("Convert Smali to Class");
		extra.add(smali2Class);
		extra.addSeparator();
		JMenuItem smali2Java = new JMenuItem("Convert Smali to Java");
		extra.add(smali2Java);
		extra.addSeparator();
		JMenuItem dex2Smali = new JMenuItem("Convert Dex to Smali");
		extra.add(dex2Smali);
		extra.addSeparator();
		JMenuItem smali2Dex = new JMenuItem("Convert Smali to Dex");
		extra.add(smali2Dex);
		extra.addSeparator();
		JMenuItem dexjar2Java = new JMenuItem("Convert Dex/Jar to Java");
		extra.add(dexjar2Java);
		extra.addSeparator();
		JMenuItem signAPK = new JMenuItem("Sign your APK");
		extra.add(signAPK);

		JMenuItem generateSmali = new JMenuItem("Edit smali using current code");
		advanced.add(generateSmali);
		JMenuItem editSmali = new JMenuItem("Edit smali using original apk");
		advanced.add(editSmali);
		JMenuItem saveSmaliChange = new JMenuItem("Save & apply smali changes");
		advanced.add(saveSmaliChange);

		updateSoft = new JMenuItem("Update Software");
		help.add(updateSoft);
		JMenuItem howToUse = new JMenuItem("How to use APKRepatcher");
		help.add(howToUse);

		menuBar.add(file);
		menuBar.add(edit);
		menuBar.add(extra);
		menuBar.add(advanced);
		menuBar.add(settings);
		menuBar.add(help);

		memory.addActionListener(event -> {
			long megabytes = Utility.memUnit.equalsIgnoreCase("g") ? 1024L * Utility.memoryAllocated : Utility.memoryAllocated;
			String input = JOptionPane.showInputDialog(frame, "Tool memory limit for this session (MB)", megabytes);
			if (input == null) return;
			try {
				int value = Integer.parseInt(input.trim());
				if (value <= 0) throw new NumberFormatException();
				Utility.memoryAllocated = value;
				Utility.memUnit = "m";
				memLabel.setText(value + "m heap");
			} catch (NumberFormatException e) {
				JOptionPane.showMessageDialog(frame, "Enter a positive number of MB.");
			}
		});

		howToUse.addActionListener(event -> Utility.open(java.net.URI.create(howToUseURL)));
		updateSoft.addActionListener(event -> Utility.open(java.net.URI.create(gitURL)));

		convert(extractAPK, (input, stem) -> {
			File output = new File(input.getParentFile(), "extractedAPK");
			Utility.extractSmaliUsingAPKTool(input.getAbsolutePath(), output.getAbsolutePath());
			return output;
		}, "apk");
		convert(dex2Jar, (input, stem) -> {
			File output = new File(input.getParentFile(), stem + ".jar");
			Utility.changeDex2Jar(input, output);
			return output;
		}, "dex");
		convert(dex2Class, (input, stem) -> {
			File output = new File(input.getParentFile(), stem);
			Files.createDirectories(output.toPath());
			Utility.changeDex2Jar(input, output);
			return output;
		}, "dex");
		convert(jar2Dex, (input, stem) -> {
			File output = new File(input.getParentFile(), stem + ".dex");
			Utility.jar2Dex(input.getAbsolutePath(), output.getAbsolutePath());
			return output;
		}, "jar", "class");
		convert(class2Smali, (input, stem) -> {
			File dex = new File(input.getParentFile(), "temp/" + stem + ".dex");
			Files.createDirectories(dex.toPath().getParent());
			Utility.jar2Dex(input.getAbsolutePath(), dex.getAbsolutePath());
			File output = new File(input.getParentFile(), stem + ".smali");
			Utility.changeDex2Smali(dex, output);
			return output;
		}, "class");
		convert(smali2Class, (input, stem) -> {
			File output = new File(input.getParentFile(), input.getName() + "ConvertedCode");
			Files.createDirectories(output.toPath());
			Utility.changeDex2Jar(convertSmali(input), output);
			return output;
		}, "smali");
		convert(smali2Java, (input, stem) -> {
			File output = new File(input.getParentFile(), input.getName() + "ConvertedCode");
			Utility.decompileJar2Java(convertSmali(input), output.getAbsolutePath());
			return output;
		}, "smali");
		convert(dex2Smali, (input, stem) -> {
			File output = new File(input.getParentFile(), "extractedSmali");
			Utility.changeDex2Smali(input, output);
			return output;
		}, "dex");
		convert(smali2Dex, (input, stem) -> convertSmali(input), "smali");
		convert(dexjar2Java, (input, stem) -> {
			File output = new File(input.getParentFile(), "javaCode" + input.getName());
			Utility.decompileJar2Java(input, output.getAbsolutePath());
			return output;
		}, "dex", "jar");
		signAPK.addActionListener(event -> {
			JFileChooser chooser = new JFileChooser(Utility.getProjectPath());
			FileNameExtensionFilter apk = new FileNameExtensionFilter("APK files", "apk");
			chooser.setFileFilter(apk);
			chooser.setAcceptAllFileFilterUsed(false);
			if (chooser.showOpenDialog(frame) == JFileChooser.APPROVE_OPTION && chooser.getSelectedFile().isFile()
					&& apk.accept(chooser.getSelectedFile())) sign(chooser.getSelectedFile());
		});

		open.addActionListener(event -> chooseProject(false));
		openProj.addActionListener(event -> chooseProject(true));
		build.addActionListener(event -> sign(null));
		save.addActionListener(event -> withEditor(".java", (path, text) -> {
			runTask("Compiling Java", () -> EditorFiles.compile(path, text, false), compiled -> {
				markSaved(path, text);
				JOptionPane.showMessageDialog(frame, "Compiled successfully");
			});
		}));
		generateSmali.addActionListener(event -> withEditor(".java", (path, text) ->
				runTask("Generating Smali", () -> EditorFiles.generateSmali(path, text), this::openSmali)));
		editSmali.addActionListener(event -> withEditor(".java", (path, text) ->
				runTask("Opening original Smali", () -> EditorFiles.originalSmali(path), this::openSmali)));
		saveSmaliChange.addActionListener(event -> withEditor(".smali", (path, text) -> {
			Path source = EditorFiles.javaSource(path);
			if (isModified(source)) {
				JOptionPane.showMessageDialog(frame, "Save or close the modified Java tab first.");
				return;
			}
			runTask("Applying Smali edits", () -> EditorFiles.applySmali(path, text), code -> {
				markSaved(path, text);
				int index = tabFor(source);
				if (index >= 0 && !isModified(source)) {
					editorAt(index).setText(code);
					markSaved(source, code);
				}
				JOptionPane.showMessageDialog(frame, "Smali applied and Java code updated.");
			});
		}));

		incFont.addActionListener(event -> changeFontSize(1));
		decFont.addActionListener(event -> changeFontSize(-1));
		removeAllTab.addActionListener(event -> {
			if (confirmDiscard()) tabPane.removeAll();
		});
		tabPane = new ClosableTabbedPane() {
			private static final long serialVersionUID = 1L;

			public boolean tabAboutToClose(int index) {
				if (busy) return false;
				return !getTitleAt(index).startsWith("*") || JOptionPane.showConfirmDialog(frame,
						"Discard unsaved changes?", "Close tab", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION;
			}
		};
		consoleArea = new JTextArea();
		consoleArea.setEditable(false);
		consoleArea.setLineWrap(true);
		consoleArea.setWrapStyleWord(true);
		consoleArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
		consoleArea.setMargin(new Insets(10, 14, 10, 14));
		((DefaultCaret)consoleArea.getCaret()).setUpdatePolicy(DefaultCaret.ALWAYS_UPDATE);
		Utility.retrieveAllocatedMemory();
		memLabel = new JLabel(Utility.memoryAllocated + Utility.memUnit + " heap");
		keyLabel.setText("Key  " + settingsFile.keyName());
		frame.setJMenuBar(menuBar);

		JPanel header = new JPanel(new BorderLayout());
		header.setBorder(BorderFactory.createEmptyBorder(10, 16, 10, 16));
		JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
		JLabel product = new JLabel("APKRepatcher    ", new Appearance.PackageIcon(30), SwingConstants.LEFT);
		product.setIconTextGap(10);
		product.setFont(product.getFont().deriveFont(Font.BOLD, 17f));
		left.add(product);
		left.add(Appearance.action("Open APK", open, true));
		left.add(Appearance.action("Project", openProj, false));
		left.add(Appearance.action("Compile & save", save, false));
		left.add(Appearance.action("Build APK", build, false));
		header.add(left, BorderLayout.WEST);
		JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
		JButton find = new JButton("Find   Ctrl+F");
		right.add(find);
		right.add(Appearance.action("Signing key", signing, false));
		themeButton = new JButton();
		themeButton.addActionListener(event -> darkMode.doClick());
		right.add(themeButton);
		header.add(right, BorderLayout.EAST);
		JPanel top = new JPanel(new BorderLayout());
		top.add(header, BorderLayout.NORTH);
		JPanel search = searchBar();
		top.add(search, BorderLayout.CENTER);
		search.setVisible(false);
		find.addActionListener(event -> {
			search.setVisible(!search.isVisible());
			if (search.isVisible()) searchField.requestFocusInWindow();
		});
		frame.getRootPane().registerKeyboardAction(event -> {
			search.setVisible(true);
			searchField.requestFocusInWindow();
			searchField.selectAll();
		}, KeyStroke.getKeyStroke("control F"), JComponent.WHEN_IN_FOCUSED_WINDOW);
		frame.add(top, BorderLayout.NORTH);

		JPanel pages = new JPanel(new CardLayout());
		pages.add(Appearance.welcome(open, openProj), "start");
		pages.add(tabPane, "editor");
		JLabel emptyEditor = new JLabel("Select a Java file from the project tree", SwingConstants.CENTER);
		pages.add(emptyEditor, "empty");
		selectPage = () -> ((CardLayout)pages.getLayout()).show(pages,
				tabPane.getTabCount() > 0 ? "editor" : root == null ? "start" : "empty");
		tabPane.addChangeListener(event -> selectPage.run());
		JPanel log = new JPanel(new BorderLayout());
		JLabel logTitle = new JLabel("  Console");
		logTitle.setFont(logTitle.getFont().deriveFont(Font.BOLD, 13f));
		JButton clear = new JButton("Clear");
		clear.putClientProperty("JButton.buttonType", "borderless");
		clear.addActionListener(e -> ConsoleViewer.cleanConsole());
		JPanel logHeader = new JPanel(new BorderLayout());
		logHeader.add(logTitle, BorderLayout.WEST);
		logHeader.add(clear, BorderLayout.EAST);
		log.add(logHeader, BorderLayout.NORTH);
		log.add(new JScrollPane(consoleArea));
		log.setMinimumSize(new Dimension(100, 55));
		log.setPreferredSize(new Dimension(300, 180));
		splitPaneInternal = new JSplitPane(JSplitPane.VERTICAL_SPLIT, pages, log);
		splitPaneInternal.setResizeWeight(1);
		splitPaneInternal.setOneTouchExpandable(true);
		splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, null, splitPaneInternal);
		splitPane.setDividerSize(0);
		frame.add(splitPane, BorderLayout.CENTER);
		footer.setBorder(BorderFactory.createEmptyBorder(7, 16, 8, 16));
		footer.add(status, BorderLayout.CENTER);
		JPanel details = new JPanel(new FlowLayout(FlowLayout.RIGHT, 14, 0));
		details.add(progress);
		details.add(cancelButton);
		details.add(keyLabel);
		details.add(memLabel);
		details.add(new JLabel("v" + version));
		progress.setPreferredSize(new Dimension(180, 10));
		cancelButton.addActionListener(e -> cancelTask());
		progress.setVisible(false);
		cancelButton.setVisible(false);
		footer.add(details, BorderLayout.EAST);
		frame.add(footer, BorderLayout.SOUTH);
		frame.getRootPane().registerKeyboardAction(e -> {
			if (busy) cancelTask(); else search.setVisible(false);
		}, KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_IN_FOCUSED_WINDOW);
		changeAppearance(settingsFile.dark());
		frame.setMinimumSize(new Dimension(990, 600));
		frame.setSize(1190, 800);
		frame.setLocationRelativeTo(null);
		if (show) {
			frame.setExtendedState(JFrame.MAXIMIZED_BOTH);
			frame.setVisible(true);
		} else {
			frame.addNotify();
			frame.validate();
		}
		splitPaneInternal.setDividerLocation(0.76);
		ConsoleViewer.setText("APKRepatcher " + version + "   /   JDK " + System.getProperty("java.version")
				+ "   /   " + Utility.libraries.getFileName());
		if (System.getProperty("apkrepatcher.updateError") != null) {
			status.setText("Invalid update. Using bundled libraries.");
			ConsoleViewer.setText(System.getProperty("apkrepatcher.updateError"));
		}
		if (show && settingsFile.due()) {
			autoTimer = new javax.swing.Timer(10000, event -> {
				if (busy) return;
				autoTimer.stop();
				if (settingsFile.due()) updateLibraries(true);
			});
			autoTimer.start();
		}
		frame.addWindowListener(new java.awt.event.WindowAdapter() {
			@Override public void windowClosing(java.awt.event.WindowEvent event) {
				if (!confirmDiscard()) return;
				if (busy) {
					if (JOptionPane.showConfirmDialog(frame, "Stop the current operation and exit?", "APKRepatcher",
							JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
					exitWhenDone = true;
					cancelTask();
				} else frame.dispose();
			}
			@Override public void windowClosed(java.awt.event.WindowEvent event) {
				if (autoTimer != null) autoTimer.stop();
			}
		});
	}

	private JPanel searchBar() {
		JPanel bar = new JPanel(new BorderLayout());
		JPanel fields = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
		fields.add(new JLabel("Find"));
		searchField = new JTextField(17);
		fields.add(searchField);
		fields.add(new JLabel("Replace"));
		repWithField = new JTextField(17);
		fields.add(repWithField);
		for (String action : new String[]{"Find", "Replace", "Replace all", "Find class"}) {
			JButton button = new JButton(action);
			button.addActionListener(event -> {
				if (action.equals("Find class")) searchClass(searchField.getText());
				else searchText(action.equals("Replace all") ? "replaceAll" : action.toLowerCase(java.util.Locale.ROOT),
						regexCB.isSelected(), matchCaseCB.isSelected(), wholeWord.isSelected(),
						markAll.isSelected(), !backSearch.isSelected());
			});
			fields.add(button);
			if (action.equals("Find")) searchField.addActionListener(event -> button.doClick());
		}
		bar.add(fields, BorderLayout.CENTER);
		JPanel flags = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 3));
		flags.add(backSearch = new JCheckBox("Backwards"));
		flags.add(regexCB = new JCheckBox("Regex"));
		flags.add(matchCaseCB = new JCheckBox("Match case"));
		flags.add(wholeWord = new JCheckBox("Whole word"));
		flags.add(markAll = new JCheckBox("Highlight all", true));
		bar.add(flags, BorderLayout.SOUTH);
		return bar;
	}

	private void changeAppearance(boolean dark) {
		Appearance.install(dark);
		SwingUtilities.updateComponentTreeUI(frame);
		themeButton.setText(dark ? "Light mode" : "Dark mode");
		consoleArea.setBackground(Appearance.color(0x101419, 0xffffff));
		consoleArea.setForeground(Appearance.color(0xbed0db, 0x22334b));
		footer.setBackground(Appearance.color(0x171c23, 0xe9eff5));
		footer.getComponent(1).setBackground(footer.getBackground());
		frame.validate();
		for (int i = 0; i < tabPane.getTabCount(); i++) Appearance.editor(editorAt(i), globalFont);
	}

	private void updateLibraries(boolean automatic) {
		if (busy) return;
		var updater = new LibraryUpdater(new ReleaseFeed(ReleaseFeed::https));
		runTask("Checking for library updates", updater::update, message -> {
			settingsFile.save("lastCheck", Long.toString(System.currentTimeMillis()));
			status.setText(message);
			ConsoleViewer.setText(message);
			if (!automatic) JOptionPane.showMessageDialog(frame, message);
		}, automatic, null);
	}

	private void sign(File input) {
		if (busy) return;
		if (input == null && Utility.apkPath == null) {
			JOptionPane.showMessageDialog(frame, "Open a project first.");
			return;
		}
		SigningKey key = settingsFile.askKey(frame);
		if (key == null) return;
		runTask(input == null ? "Building APK" : "Preparing signature", () -> {
			if (input == null) return Utility.buildApk(key);
			Path out = input.toPath().resolveSibling("newSigned.apk");
			Utility.signApk(input.getAbsolutePath(), out.toString(), key);
			return out;
		}, path -> JOptionPane.showMessageDialog(frame,
				"Signed and verified with " + (key.debug ? "the debug key" : key.alias) + "\n" + path), false, key);
	}

	private boolean busy, exitWhenDone;
	private Operation active;
	private javax.swing.Timer autoTimer;
	private final AppSettings settingsFile = new AppSettings(Utility.base);
	final JProgressBar progress = new JProgressBar(0, 100);
	final JLabel status = new JLabel("Ready");
	final JButton cancelButton = new JButton("Cancel");
	private final JPanel footer = new JPanel(new BorderLayout(8, 0));
	private final JLabel keyLabel = new JLabel();
	private JButton themeButton;

	void cancelTask() {
		if (active != null && active.cancel()) {
			cancelButton.setEnabled(false);
			status.setText("Cancelling...");
		}
	}

	<T> void runTask(String name, java.util.concurrent.Callable<T> operation, java.util.function.Consumer<T> success) {
		runTask(name, operation, success, false, null);
	}

	private <T> void runTask(String name, java.util.concurrent.Callable<T> operation,
			java.util.function.Consumer<T> success, boolean quiet, SigningKey key) {
		if (busy) return;
		setBusy(true);
		status.setText(name);
		if (!quiet) ConsoleViewer.cleanConsole();
		new SwingWorker<T, Operation.Progress>() {
			final Operation task = new Operation(update -> publish(update));
			{ active = task; }

			protected T doInBackground() throws Exception {
				try (key) { return task.execute(operation); }
			}

			protected void process(java.util.List<Operation.Progress> messages) {
				if (task.cancelled() || active != task) return;
				var update = messages.get(messages.size() - 1);
				status.setText(update.stage());
				progress.setIndeterminate(false);
				progress.setValue(update.percent());
			}

			protected void done() {
				active = null;
				setBusy(false);
				if (exitWhenDone) { frame.dispose(); return; }
				if (task.cancelled()) {
					status.setText("Cancelled");
					ConsoleViewer.setText("Operation cancelled.");
					return;
				}
				try {
					T result = get();
					status.setText("Ready");
					success.accept(result);
				} catch (Exception e) {
					Throwable cause = e.getCause() == null ? e : e.getCause();
					status.setText(quiet ? "Update check unavailable" : "Operation failed");
					ConsoleViewer.setText(cause.toString());
					if (!quiet) JOptionPane.showMessageDialog(frame, cause.getMessage(), "APKRepatcher", JOptionPane.ERROR_MESSAGE);
				}
			}
		}.execute();
	}

	private void setBusy(boolean state) {
		busy = state;
		progress.setVisible(state);
		progress.setIndeterminate(state);
		progress.setValue(state ? 0 : 100);
		cancelButton.setVisible(state);
		cancelButton.setEnabled(state);
		JMenuBar bar = frame.getJMenuBar();
		for (int i = 0; i < bar.getMenuCount(); i++) bar.getMenu(i).setEnabled(!state);
		for (int i = 0; i < tabPane.getTabCount(); i++) editorAt(i).setEditable(!state);
		setActionsEnabled(frame.getContentPane(), !state);
	}

	private void setActionsEnabled(Container parent, boolean enabled) {
		for (Component c : parent.getComponents()) {
			if (c == cancelButton || c instanceof JScrollPane || c == tabPane) continue;
			if (c instanceof JButton b && b.getText() != null && !b.getText().isEmpty()) b.setEnabled(enabled);
			else if (c instanceof Container child) setActionsEnabled(child, enabled);
		}
	}

	@FunctionalInterface
	private interface Conversion {
		File convert(File file, String stem) throws Exception;
	}

	private void convert(JMenuItem item, Conversion action, String... extensions) {
		item.addActionListener(event -> {
			JFileChooser chooser = new JFileChooser(Utility.getProjectPath());
			FileNameExtensionFilter filter = new FileNameExtensionFilter(String.join(", ", extensions), extensions);
			chooser.setFileFilter(filter);
			boolean allowDirectory = extensions[0].equals("smali");
			if (allowDirectory) chooser.setFileSelectionMode(JFileChooser.FILES_AND_DIRECTORIES);
			if (chooser.showOpenDialog(frame) != JFileChooser.APPROVE_OPTION) return;
			File input = chooser.getSelectedFile();
			if (!(input.isFile() && filter.accept(input)) && !(allowDirectory && input.isDirectory())) {
				JOptionPane.showMessageDialog(frame, "Invalid file type. Expected " + filter.getDescription());
				return;
			}
			String name = input.getName();
			String stem = input.isDirectory() ? name : name.substring(0, name.lastIndexOf('.'));
			runTask(item.getText(), () -> action.convert(input, stem), output -> JOptionPane.showMessageDialog(frame, "Saved to " + output));
		});
	}

	private static File convertSmali(File input) throws Exception {
		File output = new File(input.getParentFile(), input.getName() + "Converted.dex");
		Utility.changeSmali2Dex(input, output);
		return output;
	}

	private void chooseProject(boolean existing) {
		JFileChooser chooser = new JFileChooser(Utility.base.resolve("Projects").toFile());
		chooser.setDialogTitle(existing ? "Open APKRepatcher Project" : "Open APK File");
		if (existing) chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
		else chooser.setFileFilter(new FileNameExtensionFilter("APK Files", "apk"));
		if (chooser.showOpenDialog(frame) != JFileChooser.APPROVE_OPTION || !confirmDiscard()) return;
		File selected = chooser.getSelectedFile();
		runTask(existing ? "Opening project" : "Importing APK", () -> {
			boolean complete = PrepareProject.open(selected, existing);
			DefaultMutableTreeNode node = new DefaultMutableTreeNode();
			createChildren(new File(Utility.getJavaCodeFolder()), node);
			return new ProjectTree(node, complete);
		}, project -> {
			tabPane.removeAll();
			root = project.root();
			selectPage.run();
			tree = new JTree(root);
			tree.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 16));
			tree.getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
			tree.setShowsRootHandles(true);
			tree.setRootVisible(false);
			tree.addMouseListener(new MouseAdapter() {
				public void mouseClicked(MouseEvent event) {
					if (busy) return;
					TreePath selection = tree.getPathForLocation(event.getX(), event.getY());
					if (selection == null) return;
					Path path = Path.of("");
					for (int i = 1; i < selection.getPathCount(); i++) {
						path = path.resolve(selection.getPathComponent(i).toString());
					}
					if (path.toString().endsWith(".java")) openEditor(path, Utility.getJavaCodeFolder());
				}
			});
			if (root.getChildCount() > 0) tree.expandRow(0);
			splitPane.setLeftComponent(new JScrollPane(tree));
			splitPane.setDividerSize(6);
			splitPane.setDividerLocation(260);
			frame.setTitle(title + " - " + selected.getName());
			if (!project.complete()) {
				JOptionPane.showMessageDialog(frame, "JADX could not decompile all methods. See console for details.",
						"Incomplete sources", JOptionPane.WARNING_MESSAGE);
			}
		});
	}

	private record ProjectTree(DefaultMutableTreeNode root, boolean complete) {}

	private static void createChildren(File folder, DefaultMutableTreeNode node) {
		File[] files = folder.listFiles();
		if (files == null) return;
		for (File file : files) {
			if (Files.isSymbolicLink(file.toPath())) continue;
			DefaultMutableTreeNode child = new DefaultMutableTreeNode(file.getName());
			node.add(child);
			if (file.isDirectory()) createChildren(file, child);
		}
	}

	private void changeFontSize(int delta) {
		globalFont = globalFont.deriveFont((float) Math.max(6, globalFont.getSize() + delta));
		for (int i = 0; i < tabPane.getTabCount(); i++) editorAt(i).setFont(globalFont);
	}

	private RSyntaxTextArea editorAt(int index) {
		RTextScrollPane view = (RTextScrollPane) tabPane.getComponentAt(index);
		return (RSyntaxTextArea) view.getViewport().getView();
	}

	private int tabFor(Path path) {
		for (int i = 0; i < tabPane.getTabCount(); i++) {
			if (path.toString().equals(tabPane.getToolTipTextAt(i))) return i;
		}
		return -1;
	}

	private void withEditor(String extension, java.util.function.BiConsumer<Path, String> action) {
		int index = tabPane.getSelectedIndex();
		if (index < 0 || !tabPane.getToolTipTextAt(index).endsWith(extension)) {
			JOptionPane.showMessageDialog(frame, "Select a " + extension + " tab first.");
			return;
		}
		action.accept(Path.of(tabPane.getToolTipTextAt(index)), editorAt(index).getText());
	}

	private boolean confirmDiscard() {
		for (int i = 0; i < tabPane.getTabCount(); i++) {
			if (tabPane.getTitleAt(i).startsWith("*")) {
				return JOptionPane.showConfirmDialog(frame, "Discard unsaved changes?", "APKRepatcher",
						JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION;
			}
		}
		return true;
	}

	private boolean isModified(Path path) {
		int index = tabFor(path);
		return index >= 0 && tabPane.getTitleAt(index).startsWith("*");
	}

	private void markSaved(Path path, String text) {
		int index = tabFor(path);
		if (index >= 0 && text.equals(editorAt(index).getText())) {
			tabPane.setTitleAt(index, path.getFileName() + "  ");
		}
	}

	private void openSmali(java.util.List<Path> paths) {
		for (Path path : paths) openEditor(path, Utility.getSmaliPath());
	}

	void openEditor(Path path, String directory) {
		int index = tabFor(path);
		if (index >= 0) {
			tabPane.setSelectedIndex(index);
			return;
		}
		if (tabPane.getTabCount() >= 200) {
			JOptionPane.showMessageDialog(frame, "Close a tab first. The limit is 200 tabs.");
			return;
		}
		RSyntaxTextArea area = getHtmlPane();
		try {
			area.setText(Files.readString(Path.of(directory).resolve(path)));
		} catch (IOException e) {
			JOptionPane.showMessageDialog(frame, e.getMessage());
			return;
		}
		RTextScrollPane view = new RTextScrollPane(area);
		tabPane.addTab(path.getFileName().toString(), view);
		tabPane.setSelectedComponent(view);
		tabPane.setToolTipTextAt(tabPane.indexOfComponent(view), path.toString());
		area.setCaretPosition(0);
		area.getDocument().addDocumentListener(new DocumentListener() {
			private void markModified() {
				int i = tabPane.indexOfComponent(view);
				if (i >= 0 && !tabPane.getTitleAt(i).startsWith("*")) {
					tabPane.setTitleAt(i, "*" + tabPane.getTitleAt(i));
				}
			}
			public void removeUpdate(DocumentEvent e) { markModified(); }
			public void insertUpdate(DocumentEvent e) { markModified(); }
			public void changedUpdate(DocumentEvent e) { }
		});
	}

	public void searchClass(String className) {
		if (root == null || className.isBlank()) {
			JOptionPane.showMessageDialog(frame, "Open a project and enter a class name first.");
			return;
		}
		ConsoleViewer.cleanConsole();
		Enumeration<TreeNode> nodes = root.depthFirstEnumeration();
		TreePath first = null;
		while (nodes.hasMoreElements()) {
			DefaultMutableTreeNode node = (DefaultMutableTreeNode) nodes.nextElement();
			if (node.toString().toLowerCase().contains(className.toLowerCase())) {
				TreePath path = new TreePath(node.getPath());
				ConsoleViewer.setText(path.toString());
				if (first == null) first = path;
			}
		}
		if (first != null) {
			tree.setSelectionPath(first);
			tree.scrollPathToVisible(first);
		} else JOptionPane.showMessageDialog(frame, "Class not found");
	}

	public void searchText(String operation, boolean regex, boolean matchCase,
			boolean wholeWord, boolean markAll, boolean forSearch) {
		int chosenIndex = tabPane.getSelectedIndex();
		if (chosenIndex < 0) {
			JOptionPane.showMessageDialog(null, "No files opened to search on");
			return;
		}
		RTextScrollPane htmlScroll = (RTextScrollPane) tabPane
				.getComponentAt(chosenIndex);
		RSyntaxTextArea searchtextArea = (RSyntaxTextArea) htmlScroll
				.getViewport().getView();
		SearchContext context = new SearchContext();
		if (busy && operation.startsWith("replace")) return;
		String text = searchField.getText();
		if (text.length() == 0) {
			return;
		}
		context.setSearchFor(text);
		context.setMatchCase(matchCase);
		context.setRegularExpression(regex);
		context.setSearchForward(forSearch);
		context.setWholeWord(wholeWord);
		context.setMarkAll(markAll);
		boolean found = false;
		if (operation.equals("replace")) {
			context.setReplaceWith(repWithField.getText());
			found = SearchEngine.replace(searchtextArea, context).wasFound();
		} else if (operation.equals("replaceAll")) {
			context.setReplaceWith(repWithField.getText());
			found = SearchEngine.replaceAll(searchtextArea, context).wasFound();
		} else {
			found = SearchEngine.find(searchtextArea, context).wasFound();
		}
		if (!found) {
			JOptionPane.showMessageDialog(null, "Text not found");
		}
	}

	private static RSyntaxTextArea getHtmlPane() {
		RSyntaxTextArea textArea = new RSyntaxTextArea();
		textArea.setSyntaxEditingStyle(SyntaxConstants.SYNTAX_STYLE_JAVA);
		textArea.setCodeFoldingEnabled(true);
		Appearance.editor(textArea, globalFont);
		return textArea;
	}

	public static void main(String[] args) {
		SwingUtilities.invokeLater(() -> {
			try {
				new APKRepatcher().run();
			} catch (RuntimeException | LinkageError error) {
				error.printStackTrace();
				JOptionPane.showMessageDialog(null, error.toString(), "APKRepatcher", JOptionPane.ERROR_MESSAGE);
			}
		});
	}
}
