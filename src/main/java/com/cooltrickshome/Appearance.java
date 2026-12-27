package com.cooltrickshome;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import java.awt.*;
import java.io.IOException;
import javax.swing.*;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rsyntaxtextarea.Theme;

final class Appearance {
	static boolean dark;
	static void install(boolean night) {
		dark = night;
		if (night) FlatDarkLaf.setup(); else FlatLightLaf.setup();
		Color panel = color(0x1b2028, 0xf6f8fa);
		Color sheet = color(0x13181f, 0xffffff);
		Color accent = color(0x64dec6, 0x006e5c);
		UIManager.put("defaultFont", new javax.swing.plaf.FontUIResource("Segoe UI", Font.PLAIN, 14));
		for (String key : new String[]{"Panel", "MenuBar", "ToolBar", "TabbedPane", "Viewport", "OptionPane", "CheckBox",
				"RadioButton", "SplitPane", "ProgressBar"}) UIManager.put(key + ".background", panel);
		UIManager.put("TitlePane.background", panel);
		UIManager.put("TitlePane.inactiveBackground", panel);
		UIManager.put("Button.background", color(0x2d3542, 0xffffff));
		UIManager.put("Button.borderColor", color(0x424e60, 0xcdd5dd));
		UIManager.put("Component.borderColor", color(0x343e4c, 0xd7dfe7));
		UIManager.put("TextArea.background", sheet);
		UIManager.put("Tree.background", sheet);
		UIManager.put("Tree.rowHeight", 26);
		UIManager.put("Component.accentColor", accent);
		UIManager.put("Component.focusColor", accent);
		UIManager.put("ProgressBar.foreground", accent);
		UIManager.put("TabbedPane.underlineColor", accent);
		UIManager.put("TabbedPane.selectedBackground", sheet);
		UIManager.put("Button.arc", 10);
		UIManager.put("Component.arc", 9);
		UIManager.put("ScrollBar.showButtons", false);
		UIManager.put("SplitPane.dividerSize", 6);
	}

	static Color color(int night, int day) { return new javax.swing.plaf.ColorUIResource(dark ? night : day); }

	static void editor(RSyntaxTextArea area, Font font) {
		String name = dark ? "dark" : "idea";
		try (var xml = Theme.class.getResourceAsStream("/org/fife/ui/rsyntaxtextarea/themes/" + name + ".xml")) {
			Theme.load(xml).apply(area);
		} catch (IOException e) {
			ConsoleViewer.setText("Editor theme: " + e.getMessage());
		}
		area.setBackground(color(0x151a21, 0xffffff));
		area.setCurrentLineHighlightColor(color(0x222d39, 0xecf5f6));
		area.setFont(font);
	}

	static JButton action(String text, JMenuItem item, boolean primary) {
		JButton button = new JButton(text);
		button.setFocusable(false);
		button.addActionListener(event -> item.doClick(0));
		button.putClientProperty("FlatLaf.style", primary
				? "background: #66e1c4; foreground: #102927; borderWidth: 0; font: bold; margin: 6,14,6,14"
				: "margin: 6,12,6,12");
		return button;
	}

	static JPanel welcome(JMenuItem open, JMenuItem project) {
		JPanel center = new JPanel(new GridBagLayout());
		JPanel content = new JPanel();
		content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
		JLabel logo = new JLabel(new PackageIcon(78));
		JLabel title = new JLabel("APKRepatcher");
		title.setFont(title.getFont().deriveFont(Font.BOLD, 32f));
		JLabel caption = new JLabel("Open an APK to explore Java and Smali, or resume a project.");
		JPanel buttons = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 0));
		buttons.add(action("Open APK", open, true));
		buttons.add(action("Open project", project, false));
		JLabel hint = new JLabel("Ctrl + O    Open APK             Ctrl + P    Open project");
		hint.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
		for (JComponent c : new JComponent[]{logo, title, caption, buttons, hint}) {
			c.setAlignmentX(0.5f);
			content.add(c);
			content.add(Box.createVerticalStrut(c == caption ? 24 : 12));
		}
		center.add(content);
		return center;
	}

	/** Isometric box with a seam and a code mark. */
	record PackageIcon(int size) implements Icon {
		@Override public int getIconWidth() { return size; }
		@Override public int getIconHeight() { return size; }
		@Override public void paintIcon(Component c, Graphics graphics, int x, int y) {
			Graphics2D g = (Graphics2D)graphics.create();
			g.translate(x, y);
			g.scale(size / 64.0, size / 64.0);
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setColor(new Color(0x79efd1));
			g.fillPolygon(new int[]{3,32,61,32}, new int[]{16,2,16,30}, 4);
			g.setColor(new Color(0x289988));
			g.fillPolygon(new int[]{3,31,31,3}, new int[]{18,32,62,47}, 4);
			g.setColor(new Color(0x12665f));
			g.fillPolygon(new int[]{33,61,61,33}, new int[]{32,18,47,62}, 4);
			g.setStroke(new BasicStroke(3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g.drawLine(18, 9, 46, 23);
			g.setColor(Color.WHITE);
			g.drawPolyline(new int[]{43,38,43}, new int[]{33,41,44}, 3);
			g.drawPolyline(new int[]{51,56,51}, new int[]{29,32,40}, 3);
			g.dispose();
		}
	}
}
