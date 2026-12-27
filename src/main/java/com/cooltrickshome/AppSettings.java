package com.cooltrickshome;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.GridLayout;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;
import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;

/** Per-installation preferences kept separate from the existing memory settings and signing secrets. */
final class AppSettings {
	private final Properties values = new Properties();
	private final Path path;

	AppSettings(Path base) {
		path = base.resolve("preferences.properties");
		if (Files.exists(path)) {
			try (var in = Files.newInputStream(path)) {
				values.load(in);
			} catch (IOException | IllegalArgumentException e) {
				System.err.println("Could not read preferences: " + e);
			}
		}
	}

	boolean dark() { return Boolean.parseBoolean(values.getProperty("dark", "true")); }
	boolean autoUpdate() { return Boolean.parseBoolean(values.getProperty("autoUpdate", "true")); }
	boolean custom() { return Boolean.parseBoolean(values.getProperty("customKey", "false")); }
	String keyName() { return custom() ? values.getProperty("alias", "") : "Debug"; }

	boolean due() {
		long last;
		try { last = Long.parseLong(values.getProperty("lastCheck", "0")); }
		catch (NumberFormatException e) { last = 0; }
		return autoUpdate() && !LibraryUpdater.pending() && System.currentTimeMillis() - last >= 86_400_000L;
	}

	void save(String name, String value) {
		values.setProperty(name, value);
		try {
			Path tmp = Files.createTempFile(path.getParent(), "preferences-", ".tmp");
			try {
				LibrarySet.write(tmp, values);
				Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} finally {
				Files.deleteIfExists(tmp);
			}
		} catch (IOException error) {
			ConsoleViewer.setText("Preferences are only valid for this session: " + error.getMessage());
		}
	}

	void configureKey(Component parent) {
		JRadioButton debug = new JRadioButton("Local debug key", !custom());
		JRadioButton custom = new JRadioButton("My keystore", custom());
		ButtonGroup group = new ButtonGroup();
		group.add(debug);
		group.add(custom);
		JTextField file = new JTextField(values.getProperty("keystore", ""), 30);
		JTextField alias = new JTextField(values.getProperty("alias", ""));
		JButton browse = new JButton("Browse...");
		browse.addActionListener(event -> {
			JFileChooser chooser = new JFileChooser();
			chooser.setFileFilter(new FileNameExtensionFilter("JKS or PKCS#12", "jks", "keystore", "p12", "pfx"));
			if (chooser.showOpenDialog(parent) == JFileChooser.APPROVE_OPTION) {
				file.setText(chooser.getSelectedFile().getAbsolutePath());
				custom.setSelected(true);
			}
		});
		JPanel row = new JPanel(new BorderLayout(8, 0));
		row.add(file, BorderLayout.CENTER);
		row.add(browse, BorderLayout.EAST);
		JPanel panel = new JPanel(new GridLayout(0, 1, 0, 6));
		for (Component c : new Component[]{debug, custom, new JLabel("Keystore file"), row,
				new JLabel("Key alias"), alias, new JLabel("Passwords are requested each time you sign.")}) panel.add(c);
		while (JOptionPane.showConfirmDialog(parent, panel, "Signing key", JOptionPane.OK_CANCEL_OPTION,
				JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
			if (custom.isSelected()) {
				var selected = new java.io.File(file.getText().trim());
				if (!selected.isFile() || alias.getText().isBlank()) {
					JOptionPane.showMessageDialog(parent, "Select a keystore file and enter the key alias.");
					continue;
				}
				values.setProperty("keystore", selected.getAbsolutePath());
				values.setProperty("alias", alias.getText().trim());
			}
			save("customKey", Boolean.toString(custom.isSelected()));
			return;
		}
	}

	SigningKey askKey(Component parent) {
		if (!custom()) return SigningKey.debug();
		Path store = Path.of(values.getProperty("keystore"));
		JPasswordField first = new JPasswordField(30);
		JPasswordField second = new JPasswordField(30);
		try {
			Object[] fields = {new JLabel(store.getFileName() + "  /  " + keyName()), "Keystore password", first,
					"Key password (leave empty if identical)", second};
			if (JOptionPane.showConfirmDialog(parent, fields, "Sign APK", JOptionPane.OK_CANCEL_OPTION,
					JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return null;
			return SigningKey.custom(store, keyName(), first.getPassword(), second.getPassword());
		} finally {
			first.setText("");
			second.setText("");
		}
	}
}
