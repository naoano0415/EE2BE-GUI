package com.ee2be.gui;

import com.ee2be.config.GuiConfig;
import com.ee2be.gui.ui.MainWindow;
import com.ee2be.gui.ui.Theme;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;

import javax.swing.*;

/**
 * Entry point for the EE2BE Windows Desktop GUI application.
 * Shows the window immediately and defers heavy proxy/auth/logging initialization
 * to a background thread for near-instant startup.
 */
public final class GuiMain {
    public static void main(String[] args) {
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");
        // Frameless window does not use FlatLaf's Windows titlebar DLL;
        // skipping native DLL extraction avoids %TEMP% writes and Windows Defender delays.
        System.setProperty("flatlaf.useNativeLibrary", "false");

        GuiConfig config = GuiConfig.load();
        Theme.setDark(config.darkMode);

        SwingUtilities.invokeLater(() -> {
            try {
                if (config.darkMode) {
                    FlatDarkLaf.setup();
                } else {
                    FlatLightLaf.setup();
                }
                UIManager.put("Component.arc", 10);
                UIManager.put("Button.arc", 10);
                UIManager.put("TextComponent.arc", 10);
                UIManager.put("ScrollBar.width", 6);
                UIManager.put("ScrollBar.trackArc", 999);
                UIManager.put("ScrollBar.thumbArc", 999);
                UIManager.put("OptionPane.background", Theme.bgCanvas());
                UIManager.put("Panel.background", Theme.bgCanvas());
                UIManager.put("OptionPane.messageForeground", Theme.textPrimary());
            } catch (Exception ignored) {
            }

            MainWindow window = new MainWindow(config);
            window.setVisible(true);
            window.startBackgroundInit();
        });
    }
}
