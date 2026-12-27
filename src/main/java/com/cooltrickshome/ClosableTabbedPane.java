package com.cooltrickshome;

import com.formdev.flatlaf.FlatClientProperties;
import java.util.function.IntConsumer;
import javax.swing.JTabbedPane;

/** Use FlatLaf's keyboard and DPI aware tab controls. */
public class ClosableTabbedPane extends JTabbedPane {
	private static final long serialVersionUID = 1L;

	public ClosableTabbedPane() {
		setTabLayoutPolicy(SCROLL_TAB_LAYOUT);
		putClientProperty(FlatClientProperties.TABBED_PANE_TAB_CLOSABLE, true);
		putClientProperty(FlatClientProperties.TABBED_PANE_TAB_CLOSE_CALLBACK, (IntConsumer) index -> {
			if (index >= 0 && index < getTabCount() && tabAboutToClose(index)) removeTabAt(index);
		});
	}

	public boolean tabAboutToClose(int index) { return true; }
}
