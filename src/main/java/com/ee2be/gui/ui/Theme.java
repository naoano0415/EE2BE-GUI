package com.ee2be.gui.ui;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Arc2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;

/**
 * Pure monochrome Light / Dark design system (zero purple/indigo).
 * Uses neutral zinc tones with crisp black/white primary accents and emerald status.
 */
public final class Theme {
    private static boolean dark = true;

    private Theme() {}

    public static boolean isDark() {
        return dark;
    }

    public static void setDark(boolean darkMode) {
        dark = darkMode;
    }

    // Dynamic neutral palette
    public static Color bgCanvas()     { return dark ? new Color(0x09090B) : new Color(0xF4F4F5); }
    public static Color bgBar()        { return dark ? new Color(0x111113) : new Color(0xFFFFFF); }
    public static Color bgCard()       { return dark ? new Color(0x18181B) : new Color(0xFFFFFF); }
    public static Color bgCardHover()  { return dark ? new Color(0x222226) : new Color(0xF4F4F5); }
    public static Color bgInput()      { return dark ? new Color(0x0F0F12) : new Color(0xF4F4F5); }
    public static Color bgLog()        { return dark ? new Color(0x0C0C0E) : new Color(0xFAFAFA); }
    public static Color border()       { return dark ? new Color(0x27272A) : new Color(0xE4E4E7); }
    public static Color borderStrong() { return dark ? new Color(0xFAFAFA) : new Color(0x18181B); }

    // Primary neutral accent (white on dark, near-black on light)
    public static Color primaryBg()      { return dark ? new Color(0xFAFAFA) : new Color(0x18181B); }
    public static Color primaryHover()   { return dark ? new Color(0xE4E4E7) : new Color(0x27272A); }
    public static Color primaryFg()      { return dark ? new Color(0x09090B) : new Color(0xFFFFFF); }
    public static Color subtlePillBg()   { return dark ? new Color(0x27272A) : new Color(0xE4E4E7); }

    // Semantic status colors (clean emerald / amber / red — no purple)
    public static Color success()      { return dark ? new Color(0x10B981) : new Color(0x059669); }
    public static Color successSoft()  { return dark ? new Color(0x0F2922) : new Color(0xDCFCE7); }
    public static Color warning()      { return dark ? new Color(0xF59E0B) : new Color(0xD97706); }
    public static Color warningSoft()  { return dark ? new Color(0x2B2110) : new Color(0xFEF3C7); }
    public static Color danger()       { return dark ? new Color(0xEF4444) : new Color(0xDC2626); }
    public static Color dangerSoft()   { return dark ? new Color(0x2E1518) : new Color(0xFEE2E2); }

    // Text
    public static Color textPrimary()   { return dark ? new Color(0xFAFAFA) : new Color(0x09090B); }
    public static Color textSecondary() { return dark ? new Color(0xA1A1AA) : new Color(0x52525B); }
    public static Color textMuted()     { return dark ? new Color(0x71717A) : new Color(0x71717A); }

    // Fonts
    public static final Font FONT_TITLE = uiFont(Font.BOLD, 16);
    public static final Font FONT_SECTION = uiFont(Font.BOLD, 13);
    public static final Font FONT_BODY = uiFont(Font.PLAIN, 12);
    public static final Font FONT_BODY_BOLD = uiFont(Font.BOLD, 12);
    public static final Font FONT_SMALL = uiFont(Font.PLAIN, 11);
    public static final Font FONT_SMALL_BOLD = uiFont(Font.BOLD, 11);
    public static final Font FONT_MONO = new Font("Consolas", Font.PLAIN, 12);
    public static final Font FONT_MONO_BOLD = new Font("Consolas", Font.BOLD, 13);

    public static Font uiFont(int style, int size) {
        return new Font("Meiryo UI", style, size);
    }

    /**
     * Minimalist monochrome app icon.
     */
    public static Image createAppIcon(int size) {
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        int pad = Math.max(1, size / 16);
        int w = size - pad * 2;
        int arc = (int) (w * 0.28);

        g.setColor(new Color(0x18181B));
        g.fill(new RoundRectangle2D.Double(pad, pad, w, w, arc, arc));
        g.setColor(new Color(0x3F3F46));
        g.setStroke(new BasicStroke(Math.max(1f, size / 32f)));
        g.draw(new RoundRectangle2D.Double(pad + 0.5, pad + 0.5, w - 1, w - 1, arc, arc));

        g.setColor(Color.WHITE);
        Font f = new Font("Segoe UI", Font.BOLD, (int) (size * 0.40));
        g.setFont(f);
        FontMetrics fm = g.getFontMetrics();
        String text = "EE";
        int tx = (size - fm.stringWidth(text)) / 2;
        int ty = (size - fm.getHeight()) / 2 + fm.getAscent();
        g.drawString(text, tx, ty);
        g.dispose();
        return img;
    }

    /**
     * Makes any undecorated Window draggable via the given header component.
     */
    public static void installWindowDrag(Window window, Component dragHandle) {
        final Point[] dragOffset = {null};
        dragHandle.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                if (SwingUtilities.isLeftMouseButton(e)) {
                    dragOffset[0] = e.getPoint();
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                dragOffset[0] = null;
            }
        });
        dragHandle.addMouseMotionListener(new MouseAdapter() {
            @Override
            public void mouseDragged(MouseEvent e) {
                if (dragOffset[0] != null) {
                    Point screen = e.getLocationOnScreen();
                    window.setLocation(screen.x - dragOffset[0].x, screen.y - dragOffset[0].y);
                }
            }
        });
    }

    public static class RoundedCard extends JPanel {
        private final int radius;
        private Color fillColor;
        private Color borderColor;
        private int borderThickness = 1;

        public RoundedCard() {
            this(14);
        }

        public RoundedCard(int radius) {
            this.radius = radius;
            this.fillColor = bgCard();
            this.borderColor = border();
            setOpaque(false);
        }

        public void setFillColor(Color c) {
            this.fillColor = c;
            repaint();
        }

        public void setBorderStyle(Color c, int thickness) {
            this.borderColor = c;
            this.borderThickness = thickness;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Shape shape = new RoundRectangle2D.Double(0.5, 0.5, getWidth() - 1, getHeight() - 1, radius, radius);
            g2.setColor(fillColor);
            g2.fill(shape);
            if (borderColor != null && borderThickness > 0) {
                g2.setColor(borderColor);
                g2.setStroke(new BasicStroke(borderThickness));
                g2.draw(shape);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /**
     * Minimalist circular power button (monochrome when idle, emerald when connected).
     */
    public static final class PowerButton extends JButton {
        public enum State { STOPPED, CONNECTING, CONNECTED }

        private State state = State.STOPPED;
        private boolean hovered = false;

        public PowerButton() {
            setPreferredSize(new Dimension(128, 128));
            setMinimumSize(new Dimension(128, 128));
            setMaximumSize(new Dimension(128, 128));
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hovered = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hovered = false;
                    repaint();
                }
            });
        }

        public void setState(State s) {
            this.state = s;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int cx = getWidth() / 2;
            int cy = getHeight() / 2;

            Color ringColor = switch (state) {
                case CONNECTED -> success();
                case CONNECTING -> warning();
                case STOPPED -> hovered ? textPrimary() : border();
            };

            if (state != State.STOPPED) {
                g2.setColor(new Color(ringColor.getRed(), ringColor.getGreen(), ringColor.getBlue(), dark ? 34 : 28));
                g2.fillOval(cx - 58, cy - 58, 116, 116);
            }

            Color coreFill = switch (state) {
                case CONNECTED -> successSoft();
                case CONNECTING -> warningSoft();
                case STOPPED -> hovered ? bgCardHover() : bgCard();
            };
            g2.setColor(coreFill);
            g2.fillOval(cx - 44, cy - 44, 88, 88);

            g2.setColor(ringColor);
            g2.setStroke(new BasicStroke(state == State.STOPPED ? 1.8f : 2.4f));
            g2.drawOval(cx - 44, cy - 44, 88, 88);

            Color glyphColor = switch (state) {
                case CONNECTED -> success();
                case CONNECTING -> warning();
                case STOPPED -> textPrimary();
            };
            g2.setColor(glyphColor);
            g2.setStroke(new BasicStroke(2.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.draw(new Arc2D.Double(cx - 14, cy - 14, 28, 28, 128, 284, Arc2D.OPEN));
            g2.drawLine(cx, cy - 18, cx, cy - 4);
            g2.dispose();
        }
    }

    public static final class PillBadge extends JLabel {
        private Color bg;

        public PillBadge(String text, Color bg, Color fg) {
            super(text, SwingConstants.CENTER);
            this.bg = bg;
            setFont(FONT_SMALL_BOLD);
            setForeground(fg);
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(3, 9, 3, 9));
        }

        public void update(String text, Color bg, Color fg) {
            setText(text);
            this.bg = bg;
            setForeground(fg);
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(bg);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), getHeight(), getHeight());
            g2.dispose();
            super.paintComponent(g);
        }
    }

    public static final class ModernButton extends JButton {
        private Color normalBg;
        private Color hoverBg;
        private final Color borderCol;
        private boolean hovered = false;
        private final int radius;

        public ModernButton(String text, Color normalBg, Color hoverBg, Color fg) {
            this(text, normalBg, hoverBg, fg, null, 10);
        }

        public ModernButton(String text, Color normalBg, Color hoverBg, Color fg, Color borderCol, int radius) {
            super(text);
            this.normalBg = normalBg;
            this.hoverBg = hoverBg;
            this.borderCol = borderCol;
            this.radius = radius;
            setForeground(fg);
            setFont(FONT_BODY_BOLD);
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));

            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hovered = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hovered = false;
                    repaint();
                }
            });
        }

        public void setColors(Color normalBg, Color hoverBg, Color fg) {
            this.normalBg = normalBg;
            this.hoverBg = hoverBg;
            setForeground(fg);
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Color fill = !isEnabled() ? bgCardHover() : (hovered ? hoverBg : normalBg);
            g2.setColor(fill);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), radius, radius);
            if (borderCol != null) {
                g2.setColor(borderCol);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /**
     * Compact icon button for the frameless title bar (theme toggle, minimize, close).
     */
    public static final class IconButton extends JButton {
        private final VectorIconType type;
        private final boolean dangerHover;
        private boolean hovered = false;

        public IconButton(VectorIconType type, boolean dangerHover, String tooltip) {
            this.type = type;
            this.dangerHover = dangerHover;
            setToolTipText(tooltip);
            setPreferredSize(new Dimension(28, 28));
            setMinimumSize(new Dimension(28, 28));
            setMaximumSize(new Dimension(28, 28));
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hovered = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hovered = false;
                    repaint();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            if (hovered) {
                g2.setColor(dangerHover ? dangerSoft() : bgCardHover());
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 8, 8);
            }
            Color fg = hovered && dangerHover ? danger() : (hovered ? textPrimary() : textSecondary());
            new VectorIcon(type, fg, 14).paintIcon(this, g2, (getWidth() - 14) / 2, (getHeight() - 14) / 2);
            g2.dispose();
        }
    }

    public static final class ToggleSwitch extends JToggleButton {
        public ToggleSwitch(boolean selected) {
            super("", selected);
            setPreferredSize(new Dimension(44, 24));
            setMinimumSize(new Dimension(44, 24));
            setMaximumSize(new Dimension(44, 24));
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            Color track = isSelected() ? success() : (dark ? new Color(0x3F3F46) : new Color(0xD4D4D8));
            g2.setColor(track);
            g2.fillRoundRect(0, 0, w, h, h, h);

            int knob = h - 6;
            int kx = isSelected() ? (w - knob - 3) : 3;
            g2.setColor(Color.WHITE);
            g2.fillOval(kx, 3, knob, knob);
            g2.dispose();
        }
    }

    public enum VectorIconType { HOME, SERVERS, PROXY, LOGS, SUN, MOON, MINIMIZE, CLOSE }

    public static final class VectorIcon implements Icon {
        private final VectorIconType type;
        private final Color color;
        private final int size;

        public VectorIcon(VectorIconType type, Color color, int size) {
            this.type = type;
            this.color = color;
            this.size = size;
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.translate(x, y);
            g2.setColor(color);
            g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            int s = size;
            switch (type) {
                case HOME -> {
                    g2.drawPolyline(new int[]{2, s / 2, s - 2}, new int[]{s / 2, 2, s / 2}, 3);
                    g2.drawRoundRect(4, s / 2, s - 8, s / 2 - 2, 3, 3);
                }
                case SERVERS -> {
                    g2.drawRoundRect(2, 2, s - 4, 6, 3, 3);
                    g2.drawRoundRect(2, s - 8, s - 4, 6, 3, 3);
                    g2.fillOval(5, 4, 2, 2);
                    g2.fillOval(5, s - 6, 2, 2);
                }
                case PROXY -> {
                    g2.drawOval(2, 2, s - 4, s - 4);
                    g2.drawLine(2, s / 2, s - 2, s / 2);
                    g2.drawOval(s / 3, 2, s / 3, s - 4);
                }
                case LOGS -> {
                    g2.drawRoundRect(2, 2, s - 4, s - 4, 3, 3);
                    g2.drawLine(5, 7, 9, 10);
                    g2.drawLine(5, 13, 9, 10);
                    g2.drawLine(11, 13, s - 5, 13);
                }
                case SUN -> {
                    int m = s / 2;
                    g2.drawOval(m - 3, m - 3, 6, 6);
                    g2.drawLine(m, 1, m, 2);
                    g2.drawLine(m, s - 2, m, s - 1);
                    g2.drawLine(1, m, 2, m);
                    g2.drawLine(s - 2, m, s - 1, m);
                    g2.drawLine(3, 3, 4, 4);
                    g2.drawLine(s - 4, s - 4, s - 3, s - 3);
                    g2.drawLine(s - 3, 3, s - 4, 4);
                    g2.drawLine(4, s - 4, 3, s - 3);
                }
                case MOON -> {
                    g2.draw(new Arc2D.Double(2, 2, s - 4, s - 4, 50, 235, Arc2D.OPEN));
                    g2.draw(new Arc2D.Double(5, 1, s - 6, s - 6, 130, 155, Arc2D.OPEN));
                }
                case MINIMIZE -> g2.drawLine(3, s / 2, s - 3, s / 2);
                case CLOSE -> {
                    g2.drawLine(3, 3, s - 3, s - 3);
                    g2.drawLine(s - 3, 3, 3, s - 3);
                }
            }
            g2.dispose();
        }

        @Override
        public int getIconWidth() { return size; }

        @Override
        public int getIconHeight() { return size; }
    }

    public static JTextField createTextField(String initial, String placeholder) {
        JTextField tf = new JTextField(initial);
        tf.setFont(FONT_BODY);
        tf.setBackground(bgInput());
        tf.setForeground(textPrimary());
        tf.setCaretColor(textPrimary());
        tf.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(border(), 1, true),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)
        ));
        if (placeholder != null) {
            tf.putClientProperty("JTextField.placeholderText", placeholder);
        }
        return tf;
    }

    public static JPasswordField createPasswordField(String initial, String placeholder) {
        JPasswordField pf = new JPasswordField(initial);
        pf.setFont(FONT_BODY);
        pf.setBackground(bgInput());
        pf.setForeground(textPrimary());
        pf.setCaretColor(textPrimary());
        pf.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(border(), 1, true),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)
        ));
        if (placeholder != null) {
            pf.putClientProperty("JTextField.placeholderText", placeholder);
        }
        return pf;
    }
}
