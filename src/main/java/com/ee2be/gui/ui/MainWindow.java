package com.ee2be.gui.ui;

import com.ee2be.config.GuiConfig;
import com.ee2be.config.Socks5Support;
import com.ee2be.gui.logging.GuiLogAppender;
import com.ee2be.gui.update.UpdateService;
import com.ee2be.proxy.ProxyManager;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import io.github.sendablemetatype.netty.channel.nethernet.signaling.SignalingState;

import javax.swing.*;
import javax.swing.text.BadLocationException;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Frameless, monochrome (Light / Dark) mobile-style desktop window for EE2BE.
 */
public final class MainWindow extends JFrame {
    private static final String TAB_HOME = "home";
    private static final String TAB_SERVERS = "servers";
    private static final String TAB_PROXY = "proxy";
    private static final String TAB_LOGS = "logs";

    private volatile ProxyManager proxyManager;
    private final GuiConfig config;
    private final AtomicBoolean proxyBusy = new AtomicBoolean(false);

    private String currentTab = TAB_HOME;
    private CardLayout pageLayout;
    private JPanel pagePanel;
    private List<TabButton> tabButtons;

    // Live references rebuilt on theme switch
    private Theme.PillBadge topXboxPill;
    private Theme.PillBadge updatePill;
    private volatile UpdateService.ReleaseInfo availableUpdate;
    private Theme.PowerButton powerBtn;
    private JLabel statusLabel;
    private JLabel activeServerName;
    private JLabel activeServerAddr;
    private Theme.PillBadge activeModePill;
    private JTextField connIdField;
    private Theme.ModernButton copyBtn;
    private Theme.PillBadge homeSocksPill;

    private JPanel serverListContainer;

    private Theme.ToggleSwitch socksToggle;
    private JTextField socksHostField;
    private JTextField socksPortField;
    private JTextField socksUserField;
    private JPasswordField socksPassField;
    private JLabel socksStatusLabel;

    private JTextPane logPane;

    public MainWindow(GuiConfig config) {
        super("EE2BE");
        this.config = config;

        setUndecorated(true);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setSize(396, 650);
        setResizable(false);
        setLocationRelativeTo(null);
        setShape(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), 16, 16));
        setIconImage(Theme.createAppIcon(64));

        buildUi();
    }

    /**
     * Initializes ProxyManager, Logback appender, and cached Xbox session off the EDT
     * after the window is already visible.
     */
    public void startBackgroundInit() {
        Thread init = new Thread(() -> {
            GuiLogAppender.addListener(entry -> SwingUtilities.invokeLater(() -> appendLog(entry)));
            ProxyManager manager = new ProxyManager(config);
            manager.setStatusChangeCallback(() -> SwingUtilities.invokeLater(this::refreshState));
            this.proxyManager = manager;
            SwingUtilities.invokeLater(this::refreshState);

            manager.getXboxAuth().loadCached();
            SwingUtilities.invokeLater(this::refreshState);

            // Silent background check for GitHub Releases updates
            try {
                UpdateService.ReleaseInfo latest = UpdateService.checkForUpdate();
                if (latest != null) {
                    this.availableUpdate = latest;
                    SwingUtilities.invokeLater(this::refreshState);
                }
            } catch (Exception ignored) {
            }
        }, "ee2be-init");
        init.setDaemon(true);
        init.start();
    }

    private void buildUi() {
        pageLayout = new CardLayout();
        pagePanel = new JPanel(pageLayout);
        tabButtons = new ArrayList<>();

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(Theme.bgCanvas());
        root.setBorder(BorderFactory.createLineBorder(Theme.border(), 1));

        root.add(buildTopBar(), BorderLayout.NORTH);

        pagePanel.setBackground(Theme.bgCanvas());
        pagePanel.add(buildHomePage(), TAB_HOME);
        pagePanel.add(buildServersPage(), TAB_SERVERS);
        pagePanel.add(buildProxyPage(), TAB_PROXY);
        pagePanel.add(buildLogsPage(), TAB_LOGS);
        root.add(pagePanel, BorderLayout.CENTER);
        root.add(buildBottomTabBar(), BorderLayout.SOUTH);

        setContentPane(root);
        selectTab(currentTab);
        loadSocksFields();
        rebuildServerList();
        refreshState();
        revalidate();
        repaint();
    }

    private void toggleTheme() {
        config.darkMode = !config.darkMode;
        config.save();
        Theme.setDark(config.darkMode);
        try {
            if (config.darkMode) {
                FlatDarkLaf.setup();
            } else {
                FlatLightLaf.setup();
            }
            UIManager.put("OptionPane.background", Theme.bgCanvas());
            UIManager.put("Panel.background", Theme.bgCanvas());
            UIManager.put("OptionPane.messageForeground", Theme.textPrimary());
            SwingUtilities.updateComponentTreeUI(this);
        } catch (Exception ignored) {
        }
        buildUi();
    }

    private void closeApp() {
        ProxyManager pm = this.proxyManager;
        if (pm != null && pm.isRunning()) {
            new Thread(() -> {
                pm.stop();
                System.exit(0);
            }, "ee2be-shutdown").start();
        } else {
            System.exit(0);
        }
    }

    // =========================================================================
    // Custom Frameless Top Bar (Draggable + Theme / Minimize / Close)
    // =========================================================================

    private JPanel buildTopBar() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBackground(Theme.bgBar());
        bar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.border()),
                BorderFactory.createEmptyBorder(9, 14, 9, 10)
        ));

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        left.setOpaque(false);
        JLabel title = new JLabel("EE2BE");
        title.setFont(Theme.uiFont(Font.BOLD, 14));
        title.setForeground(Theme.textPrimary());
        left.add(title);

        topXboxPill = new Theme.PillBadge("Xbox", Theme.subtlePillBg(), Theme.textPrimary());
        topXboxPill.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        topXboxPill.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                handleXboxAuth();
            }
        });
        left.add(topXboxPill);

        updatePill = new Theme.PillBadge("v" + UpdateService.currentVersion(), Theme.bgCard(), Theme.textMuted());
        updatePill.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        updatePill.setToolTipText("アップデート確認");
        updatePill.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                new UpdateDialog(MainWindow.this, availableUpdate, () -> {
                    ProxyManager pm = MainWindow.this.proxyManager;
                    if (pm != null && pm.isRunning()) {
                        pm.stop();
                    }
                }).setVisible(true);
            }
        });
        left.add(updatePill);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 2, 0));
        right.setOpaque(false);

        Theme.IconButton themeBtn = new Theme.IconButton(
                Theme.isDark() ? Theme.VectorIconType.SUN : Theme.VectorIconType.MOON,
                false,
                Theme.isDark() ? "ライトモード" : "ダークモード"
        );
        themeBtn.addActionListener(e -> toggleTheme());

        Theme.IconButton minBtn = new Theme.IconButton(Theme.VectorIconType.MINIMIZE, false, "最小化");
        minBtn.addActionListener(e -> setState(Frame.ICONIFIED));

        Theme.IconButton closeBtn = new Theme.IconButton(Theme.VectorIconType.CLOSE, true, "閉じる");
        closeBtn.addActionListener(e -> closeApp());

        right.add(themeBtn);
        right.add(minBtn);
        right.add(closeBtn);

        bar.add(left, BorderLayout.WEST);
        bar.add(right, BorderLayout.EAST);
        Theme.installWindowDrag(this, bar);
        return bar;
    }

    private JPanel buildBottomTabBar() {
        JPanel bar = new JPanel(new GridLayout(1, 4, 0, 0));
        bar.setBackground(Theme.bgBar());
        bar.setPreferredSize(new Dimension(0, 56));
        bar.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, Theme.border()));

        addTab(bar, TAB_HOME, "ホーム", Theme.VectorIconType.HOME);
        addTab(bar, TAB_SERVERS, "サーバー", Theme.VectorIconType.SERVERS);
        addTab(bar, TAB_PROXY, "プロキシ", Theme.VectorIconType.PROXY);
        addTab(bar, TAB_LOGS, "ログ", Theme.VectorIconType.LOGS);
        return bar;
    }

    private void addTab(JPanel bar, String key, String label, Theme.VectorIconType iconType) {
        TabButton btn = new TabButton(key, label, iconType, () -> selectTab(key));
        tabButtons.add(btn);
        bar.add(btn);
    }

    private void selectTab(String key) {
        currentTab = key;
        pageLayout.show(pagePanel, key);
        for (TabButton b : tabButtons) {
            b.setActive(b.key.equals(key));
        }
    }

    // =========================================================================
    // Tab 1: Home
    // =========================================================================

    private JPanel buildHomePage() {
        JPanel page = new JPanel();
        page.setLayout(new BoxLayout(page, BoxLayout.Y_AXIS));
        page.setBackground(Theme.bgCanvas());
        page.setBorder(BorderFactory.createEmptyBorder(28, 18, 18, 18));

        powerBtn = new Theme.PowerButton();
        powerBtn.addActionListener(e -> toggleProxy());
        JPanel powerWrap = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        powerWrap.setOpaque(false);
        powerWrap.setAlignmentX(Component.CENTER_ALIGNMENT);
        powerWrap.add(powerBtn);
        page.add(powerWrap);

        page.add(Box.createVerticalStrut(12));
        statusLabel = new JLabel("停止中", SwingConstants.CENTER);
        statusLabel.setFont(Theme.FONT_TITLE);
        statusLabel.setForeground(Theme.textPrimary());
        statusLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        page.add(statusLabel);

        page.add(Box.createVerticalStrut(8));
        homeSocksPill = new Theme.PillBadge("SOCKS5: OFF", Theme.bgCard(), Theme.textMuted());
        homeSocksPill.setAlignmentX(Component.CENTER_ALIGNMENT);
        homeSocksPill.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        homeSocksPill.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                selectTab(TAB_PROXY);
            }
        });
        page.add(homeSocksPill);
        page.add(Box.createVerticalStrut(24));

        // Active server card
        Theme.RoundedCard serverCard = new Theme.RoundedCard(12);
        serverCard.setLayout(new BorderLayout(10, 0));
        serverCard.setBorder(BorderFactory.createEmptyBorder(13, 15, 13, 15));
        serverCard.setMaximumSize(new Dimension(Integer.MAX_VALUE, 68));
        serverCard.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        serverCard.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) { selectTab(TAB_SERVERS); }
            @Override
            public void mouseEntered(MouseEvent e) { serverCard.setFillColor(Theme.bgCardHover()); }
            @Override
            public void mouseExited(MouseEvent e) { serverCard.setFillColor(Theme.bgCard()); }
        });

        JPanel sText = new JPanel();
        sText.setLayout(new BoxLayout(sText, BoxLayout.Y_AXIS));
        sText.setOpaque(false);
        activeServerName = new JLabel("-");
        activeServerName.setFont(Theme.FONT_SECTION);
        activeServerName.setForeground(Theme.textPrimary());
        activeServerAddr = new JLabel("-");
        activeServerAddr.setFont(Theme.FONT_MONO);
        activeServerAddr.setForeground(Theme.textMuted());
        sText.add(activeServerName);
        sText.add(Box.createVerticalStrut(2));
        sText.add(activeServerAddr);

        JPanel sRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        sRight.setOpaque(false);
        activeModePill = new Theme.PillBadge("Online", Theme.successSoft(), Theme.success());
        JLabel chevron = new JLabel("›");
        chevron.setFont(Theme.uiFont(Font.BOLD, 17));
        chevron.setForeground(Theme.textMuted());
        sRight.add(activeModePill);
        sRight.add(chevron);

        serverCard.add(sText, BorderLayout.CENTER);
        serverCard.add(sRight, BorderLayout.EAST);
        page.add(serverCard);
        page.add(Box.createVerticalStrut(12));

        // Connection ID card
        Theme.RoundedCard idCard = new Theme.RoundedCard(12);
        idCard.setLayout(new BorderLayout(0, 8));
        idCard.setBorder(BorderFactory.createEmptyBorder(12, 15, 13, 15));
        idCard.setMaximumSize(new Dimension(Integer.MAX_VALUE, 86));

        JLabel idLbl = new JLabel("CONNECTION ID");
        idLbl.setFont(Theme.FONT_SMALL_BOLD);
        idLbl.setForeground(Theme.textMuted());

        JPanel idRow = new JPanel(new BorderLayout(8, 0));
        idRow.setOpaque(false);
        connIdField = new JTextField("---");
        connIdField.setEditable(false);
        connIdField.setFont(Theme.FONT_MONO_BOLD);
        connIdField.setBackground(Theme.bgInput());
        connIdField.setForeground(Theme.textPrimary());
        connIdField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.border(), 1, true),
                BorderFactory.createEmptyBorder(7, 10, 7, 10)
        ));

        copyBtn = new Theme.ModernButton("コピー", Theme.primaryBg(), Theme.primaryHover(), Theme.primaryFg(), null, 8);
        copyBtn.setFont(Theme.FONT_SMALL_BOLD);
        copyBtn.setBorder(BorderFactory.createEmptyBorder(7, 12, 7, 12));
        copyBtn.addActionListener(e -> copyConnectionId());

        idRow.add(connIdField, BorderLayout.CENTER);
        idRow.add(copyBtn, BorderLayout.EAST);
        idCard.add(idLbl, BorderLayout.NORTH);
        idCard.add(idRow, BorderLayout.CENTER);
        page.add(idCard);

        page.add(Box.createVerticalGlue());
        return page;
    }

    // =========================================================================
    // Tab 2: Minecraft-style Server List
    // =========================================================================

    private JPanel buildServersPage() {
        JPanel page = new JPanel(new BorderLayout(0, 12));
        page.setBackground(Theme.bgCanvas());
        page.setBorder(BorderFactory.createEmptyBorder(16, 16, 12, 16));

        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        JLabel title = new JLabel("サーバー");
        title.setFont(Theme.FONT_TITLE);
        title.setForeground(Theme.textPrimary());

        Theme.ModernButton addBtn = new Theme.ModernButton(
                "＋ 追加", Theme.primaryBg(), Theme.primaryHover(), Theme.primaryFg(), null, 8);
        addBtn.setFont(Theme.FONT_SMALL_BOLD);
        addBtn.setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));
        addBtn.addActionListener(e -> new ServerEditDialog(this, null, created -> {
            config.servers.add(created);
            selectServer(created);
            rebuildServerList();
        }).setVisible(true));

        top.add(title, BorderLayout.WEST);
        top.add(addBtn, BorderLayout.EAST);
        page.add(top, BorderLayout.NORTH);

        serverListContainer = new JPanel();
        serverListContainer.setLayout(new BoxLayout(serverListContainer, BoxLayout.Y_AXIS));
        serverListContainer.setBackground(Theme.bgCanvas());

        JScrollPane scroll = new JScrollPane(serverListContainer);
        scroll.setBorder(null);
        scroll.getViewport().setBackground(Theme.bgCanvas());
        scroll.getVerticalScrollBar().setUnitIncrement(14);
        page.add(scroll, BorderLayout.CENTER);
        return page;
    }

    private void rebuildServerList() {
        serverListContainer.removeAll();
        for (int i = 0; i < config.servers.size(); i++) {
            final int idx = i;
            GuiConfig.ServerPreset srv = config.servers.get(i);
            boolean active = srv.host.equalsIgnoreCase(config.upstreamHost) && srv.port == config.upstreamPort;

            Theme.RoundedCard row = new Theme.RoundedCard(12);
            row.setLayout(new BorderLayout(8, 0));
            row.setBorder(BorderFactory.createEmptyBorder(11, 13, 11, 9));
            row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 62));
            row.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            if (active) {
                row.setFillColor(Theme.bgCard());
                row.setBorderStyle(Theme.borderStrong(), 2);
            } else {
                row.setFillColor(Theme.bgCard());
                row.setBorderStyle(Theme.border(), 1);
            }

            JPanel info = new JPanel();
            info.setLayout(new BoxLayout(info, BoxLayout.Y_AXIS));
            info.setOpaque(false);

            JPanel nameRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
            nameRow.setOpaque(false);
            JLabel nameLbl = new JLabel(srv.name != null && !srv.name.isBlank() ? srv.name : srv.host);
            nameLbl.setFont(Theme.FONT_SECTION);
            nameLbl.setForeground(Theme.textPrimary());
            nameRow.add(nameLbl);
            if (!srv.onlineMode) {
                nameRow.add(new Theme.PillBadge("Offline", Theme.warningSoft(), Theme.warning()));
            }

            JLabel addrLbl = new JLabel(srv.host + ":" + srv.port);
            addrLbl.setFont(Theme.FONT_MONO);
            addrLbl.setForeground(Theme.textMuted());
            addrLbl.setBorder(BorderFactory.createEmptyBorder(2, 6, 0, 0));

            info.add(nameRow);
            info.add(addrLbl);

            JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
            actions.setOpaque(false);

            Theme.ModernButton editBtn = new Theme.ModernButton(
                    "編集", Theme.bgCardHover(), Theme.subtlePillBg(), Theme.textSecondary(), null, 7);
            editBtn.setFont(Theme.FONT_SMALL);
            editBtn.setBorder(BorderFactory.createEmptyBorder(5, 8, 5, 8));
            editBtn.addActionListener(e -> new ServerEditDialog(this, srv, updated -> {
                config.servers.set(idx, updated);
                if (active) {
                    selectServer(updated);
                } else {
                    config.save();
                }
                rebuildServerList();
            }).setVisible(true));

            Theme.ModernButton delBtn = new Theme.ModernButton(
                    "×", Theme.bgCardHover(), Theme.dangerSoft(), Theme.textMuted(), null, 7);
            delBtn.setFont(Theme.FONT_BODY_BOLD);
            delBtn.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
            delBtn.addActionListener(e -> {
                if (config.servers.size() <= 1) return;
                config.servers.remove(idx);
                if (active) {
                    selectServer(config.servers.get(0));
                } else {
                    config.save();
                }
                rebuildServerList();
            });

            actions.add(editBtn);
            actions.add(delBtn);

            row.add(info, BorderLayout.CENTER);
            row.add(actions, BorderLayout.EAST);

            row.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    selectServer(srv);
                    rebuildServerList();
                }
                @Override
                public void mouseEntered(MouseEvent e) {
                    if (!active) row.setFillColor(Theme.bgCardHover());
                }
                @Override
                public void mouseExited(MouseEvent e) {
                    if (!active) row.setFillColor(Theme.bgCard());
                }
            });

            serverListContainer.add(row);
            serverListContainer.add(Box.createVerticalStrut(8));
        }
        serverListContainer.add(Box.createVerticalGlue());
        serverListContainer.revalidate();
        serverListContainer.repaint();
    }

    private void selectServer(GuiConfig.ServerPreset srv) {
        config.upstreamHost = srv.host;
        config.upstreamPort = srv.port;
        config.onlineMode = srv.onlineMode;
        config.upstreamProtocol = srv.protocolVersion;
        config.save();
        refreshState();
    }

    // =========================================================================
    // Tab 3: SOCKS5 Proxy
    // =========================================================================

    private JPanel buildProxyPage() {
        JPanel page = new JPanel();
        page.setLayout(new BoxLayout(page, BoxLayout.Y_AXIS));
        page.setBackground(Theme.bgCanvas());
        page.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        JLabel title = new JLabel("SOCKS5");
        title.setFont(Theme.FONT_TITLE);
        title.setForeground(Theme.textPrimary());
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        page.add(title);
        page.add(Box.createVerticalStrut(14));

        Theme.RoundedCard card = new Theme.RoundedCard(12);
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        card.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 310));

        socksToggle = new Theme.ToggleSwitch(false);
        socksHostField = Theme.createTextField("127.0.0.1", "127.0.0.1");
        socksPortField = Theme.createTextField("1080", "1080");
        socksUserField = Theme.createTextField("", "任意");
        socksPassField = Theme.createPasswordField("", "任意");
        socksStatusLabel = new JLabel(" ");

        JPanel tRow = new JPanel(new BorderLayout());
        tRow.setOpaque(false);
        tRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        tRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        JLabel tl = new JLabel("有効");
        tl.setFont(Theme.FONT_SECTION);
        tl.setForeground(Theme.textPrimary());
        tRow.add(tl, BorderLayout.WEST);
        tRow.add(socksToggle, BorderLayout.EAST);
        card.add(tRow);
        card.add(Box.createVerticalStrut(14));

        JPanel r1 = new JPanel(new GridBagLayout());
        r1.setOpaque(false);
        r1.setAlignmentX(Component.LEFT_ALIGNMENT);
        r1.setMaximumSize(new Dimension(Integer.MAX_VALUE, 58));
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 0.68;
        c.insets = new Insets(0, 0, 0, 8);
        r1.add(labeled("ホスト", socksHostField), c);
        c.gridx = 1;
        c.weightx = 0.32;
        c.insets = new Insets(0, 0, 0, 0);
        r1.add(labeled("ポート", socksPortField), c);
        card.add(r1);
        card.add(Box.createVerticalStrut(12));

        JPanel r2 = new JPanel(new GridBagLayout());
        r2.setOpaque(false);
        r2.setAlignmentX(Component.LEFT_ALIGNMENT);
        r2.setMaximumSize(new Dimension(Integer.MAX_VALUE, 58));
        GridBagConstraints c2 = new GridBagConstraints();
        c2.fill = GridBagConstraints.HORIZONTAL;
        c2.weightx = 0.5;
        c2.insets = new Insets(0, 0, 0, 8);
        r2.add(labeled("ユーザー名", socksUserField), c2);
        c2.gridx = 1;
        c2.insets = new Insets(0, 0, 0, 0);
        r2.add(labeled("パスワード", socksPassField), c2);
        card.add(r2);
        card.add(Box.createVerticalStrut(14));

        JPanel btns = new JPanel(new GridLayout(1, 2, 10, 0));
        btns.setOpaque(false);
        btns.setAlignmentX(Component.LEFT_ALIGNMENT);
        btns.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        Theme.ModernButton testBtn = new Theme.ModernButton(
                "テスト", Theme.bgCardHover(), Theme.subtlePillBg(), Theme.textPrimary(), Theme.border(), 9);
        testBtn.addActionListener(e -> testSocks5());
        Theme.ModernButton saveBtn = new Theme.ModernButton(
                "保存", Theme.primaryBg(), Theme.primaryHover(), Theme.primaryFg(), null, 9);
        saveBtn.addActionListener(e -> saveSocks5());
        btns.add(testBtn);
        btns.add(saveBtn);
        card.add(btns);

        card.add(Box.createVerticalStrut(10));
        socksStatusLabel.setFont(Theme.FONT_SMALL);
        socksStatusLabel.setForeground(Theme.textSecondary());
        socksStatusLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.add(socksStatusLabel);

        page.add(card);
        page.add(Box.createVerticalStrut(10));

        JLabel foot = new JLabel("※ サーバー接続(UDP)は常に直接通信");
        foot.setFont(Theme.FONT_SMALL);
        foot.setForeground(Theme.textMuted());
        foot.setAlignmentX(Component.LEFT_ALIGNMENT);
        page.add(foot);
        page.add(Box.createVerticalGlue());
        return page;
    }

    // =========================================================================
    // Tab 4: Logs
    // =========================================================================

    private JPanel buildLogsPage() {
        JPanel page = new JPanel(new BorderLayout(0, 10));
        page.setBackground(Theme.bgCanvas());
        page.setBorder(BorderFactory.createEmptyBorder(16, 16, 12, 16));

        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        JLabel title = new JLabel("ログ");
        title.setFont(Theme.FONT_TITLE);
        title.setForeground(Theme.textPrimary());

        Theme.ModernButton clearBtn = new Theme.ModernButton(
                "クリア", Theme.bgCard(), Theme.bgCardHover(), Theme.textSecondary(), Theme.border(), 8);
        clearBtn.setFont(Theme.FONT_SMALL);
        clearBtn.setBorder(BorderFactory.createEmptyBorder(5, 10, 5, 10));
        clearBtn.addActionListener(e -> {
            logPane.setText("");
            GuiLogAppender.clearBuffer();
        });
        top.add(title, BorderLayout.WEST);
        top.add(clearBtn, BorderLayout.EAST);
        page.add(top, BorderLayout.NORTH);

        logPane = new JTextPane();
        logPane.setEditable(false);
        logPane.setBackground(Theme.bgLog());
        logPane.setForeground(Theme.textPrimary());
        logPane.setFont(new Font("Consolas", Font.PLAIN, 11));
        logPane.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        JScrollPane scroll = new JScrollPane(logPane);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.border(), 1, true));
        scroll.getViewport().setBackground(Theme.bgLog());
        page.add(scroll, BorderLayout.CENTER);
        return page;
    }

    // =========================================================================
    // Actions & State Sync
    // =========================================================================

    private void toggleProxy() {
        ProxyManager pm = this.proxyManager;
        if (pm == null || !proxyBusy.compareAndSet(false, true)) return;
        boolean running = pm.isRunning();
        powerBtn.setEnabled(false);
        powerBtn.setState(Theme.PowerButton.State.CONNECTING);
        statusLabel.setText(running ? "停止中..." : "起動中...");

        Thread t = new Thread(() -> {
            try {
                if (running) {
                    pm.stop();
                } else {
                    pm.start();
                }
            } catch (Throwable ex) {
                org.slf4j.LoggerFactory.getLogger(MainWindow.class).error("[GUI] Failed to toggle proxy: {}", ex.toString(), ex);
                SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(
                        this, ex.toString(), "エラー", JOptionPane.ERROR_MESSAGE));
            } finally {
                proxyBusy.set(false);
                SwingUtilities.invokeLater(() -> {
                    powerBtn.setEnabled(true);
                    refreshState();
                });
            }
        }, "ee2be-toggle");
        t.setDaemon(true);
        t.start();
    }

    private void handleXboxAuth() {
        ProxyManager pm = this.proxyManager;
        if (pm == null) return;
        if (pm.getXboxAuth().isAuthenticated()) {
            int res = JOptionPane.showConfirmDialog(
                    this,
                    pm.getXboxAuth().getDisplayName() + " からログアウトしますか？",
                    "Xbox Live",
                    JOptionPane.YES_NO_OPTION
            );
            if (res == JOptionPane.YES_OPTION) {
                pm.getXboxAuth().logout();
                refreshState();
            }
        } else {
            new XboxLoginDialog(this, pm.getXboxAuth(), this::refreshState).setVisible(true);
        }
    }

    private void copyConnectionId() {
        ProxyManager pm = this.proxyManager;
        if (pm == null) return;
        String id = pm.getConnectionId();
        if (id == null || id.isBlank()) return;
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(id), null);
        copyBtn.setText("コピー済");
        copyBtn.setColors(Theme.successSoft(), Theme.successSoft(), Theme.success());
        Timer t = new Timer(1500, e -> {
            copyBtn.setText("コピー");
            copyBtn.setColors(Theme.primaryBg(), Theme.primaryHover(), Theme.primaryFg());
        });
        t.setRepeats(false);
        t.start();
    }

    private void loadSocksFields() {
        socksToggle.setSelected(config.socks5.enabled);
        socksHostField.setText(config.socks5.host);
        socksPortField.setText(String.valueOf(config.socks5.port));
        socksUserField.setText(config.socks5.username);
        socksPassField.setText(config.socks5.password);
    }

    private GuiConfig.Socks5Settings readSocksFields() {
        GuiConfig.Socks5Settings s = new GuiConfig.Socks5Settings();
        s.enabled = socksToggle.isSelected();
        s.host = socksHostField.getText().trim();
        try {
            s.port = Integer.parseInt(socksPortField.getText().trim());
        } catch (NumberFormatException e) {
            s.port = -1;
        }
        s.username = socksUserField.getText().trim();
        s.password = new String(socksPassField.getPassword());
        return s;
    }

    private void testSocks5() {
        GuiConfig.Socks5Settings cand = readSocksFields();
        cand.enabled = true;
        if (cand.host.isBlank() || cand.port < 1 || cand.port > 65535) {
            socksStatusLabel.setForeground(Theme.danger());
            socksStatusLabel.setText("ホスト・ポートを確認してください");
            return;
        }
        socksStatusLabel.setForeground(Theme.textSecondary());
        socksStatusLabel.setText("テスト中...");
        Thread t = new Thread(() -> {
            try {
                long ms = Socks5Support.testConnection(cand);
                SwingUtilities.invokeLater(() -> {
                    socksStatusLabel.setForeground(Theme.success());
                    socksStatusLabel.setText("接続OK (" + ms + " ms)");
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    socksStatusLabel.setForeground(Theme.danger());
                    socksStatusLabel.setText("失敗: " + ex.getMessage());
                });
            }
        }, "ee2be-socks-test");
        t.setDaemon(true);
        t.start();
    }

    private void saveSocks5() {
        GuiConfig.Socks5Settings s = readSocksFields();
        if (s.enabled && (s.host.isBlank() || s.port < 1 || s.port > 65535)) {
            socksStatusLabel.setForeground(Theme.danger());
            socksStatusLabel.setText("ホスト・ポートを確認してください");
            return;
        }
        config.socks5 = s;
        config.save();
        ProxyManager pm = this.proxyManager;
        if (pm != null) {
            pm.refreshProxySettings();
        }
        refreshState();
        socksStatusLabel.setForeground(Theme.success());
        socksStatusLabel.setText(pm != null && pm.isRunning() ? "保存済（反映には再起動）" : "保存しました");
    }

    private void refreshState() {
        if (powerBtn == null) return;
        ProxyManager pm = this.proxyManager;
        boolean running = pm != null && pm.isRunning();
        SignalingState sig = pm != null ? pm.getSignalingState() : SignalingState.CLOSED;
        String id = pm != null ? pm.getConnectionId() : null;

        if (!running) {
            powerBtn.setState(Theme.PowerButton.State.STOPPED);
            statusLabel.setText("停止中");
            statusLabel.setForeground(Theme.textSecondary());
            connIdField.setText("---");
            connIdField.setForeground(Theme.textMuted());
            copyBtn.setEnabled(false);
        } else if (sig == SignalingState.CONNECTED) {
            powerBtn.setState(Theme.PowerButton.State.CONNECTED);
            int players = proxyManager.getActiveSessionCount();
            statusLabel.setText(players > 0 ? "接続中 (" + players + ")" : "待機中");
            statusLabel.setForeground(Theme.success());
            connIdField.setText(id != null ? id : "...");
            connIdField.setForeground(Theme.textPrimary());
            copyBtn.setEnabled(id != null && !id.isBlank());
        } else {
            powerBtn.setState(Theme.PowerButton.State.CONNECTING);
            statusLabel.setText("接続中...");
            statusLabel.setForeground(Theme.warning());
            connIdField.setText(id != null ? id : "取得中...");
            connIdField.setForeground(Theme.warning());
            copyBtn.setEnabled(id != null && !id.isBlank());
        }

        String activeName = config.upstreamHost;
        for (GuiConfig.ServerPreset p : config.servers) {
            if (p.host.equalsIgnoreCase(config.upstreamHost) && p.port == config.upstreamPort) {
                activeName = p.name;
                break;
            }
        }
        activeServerName.setText(activeName);
        activeServerAddr.setText(config.upstreamHost + ":" + config.upstreamPort);
        if (config.onlineMode) {
            activeModePill.update("Online", Theme.successSoft(), Theme.success());
        } else {
            activeModePill.update("Offline", Theme.warningSoft(), Theme.warning());
        }

        if (pm != null && pm.getXboxAuth().isAuthenticated()) {
            String name = pm.getXboxAuth().getDisplayName();
            topXboxPill.update("● " + (name != null ? name : "Xbox"), Theme.successSoft(), Theme.success());
        } else {
            topXboxPill.update("Xbox ログイン", Theme.subtlePillBg(), Theme.textPrimary());
        }

        if (updatePill != null) {
            UpdateService.ReleaseInfo upd = this.availableUpdate;
            if (upd != null) {
                updatePill.update("↑ v" + upd.version(), Theme.successSoft(), Theme.success());
            } else {
                updatePill.update("v" + UpdateService.currentVersion(), Theme.bgCard(), Theme.textMuted());
            }
        }

        if (config.socks5.isActive()) {
            homeSocksPill.update("SOCKS5: " + config.socks5.host + ":" + config.socks5.port,
                    Theme.subtlePillBg(), Theme.textPrimary());
        } else {
            homeSocksPill.update("SOCKS5: OFF", Theme.bgCard(), Theme.textMuted());
        }
    }

    private void appendLog(GuiLogAppender.LogEntry entry) {
        if (logPane == null) return;
        StyledDocument doc = logPane.getStyledDocument();
        try {
            SimpleAttributeSet tAttr = new SimpleAttributeSet();
            StyleConstants.setForeground(tAttr, Theme.textMuted());

            SimpleAttributeSet lAttr = new SimpleAttributeSet();
            Color lc = switch (entry.level()) {
                case "ERROR" -> Theme.danger();
                case "WARN" -> Theme.warning();
                default -> Theme.success();
            };
            StyleConstants.setForeground(lAttr, lc);

            SimpleAttributeSet mAttr = new SimpleAttributeSet();
            StyleConstants.setForeground(mAttr, Theme.textPrimary());

            doc.insertString(doc.getLength(), entry.time() + " ", tAttr);
            doc.insertString(doc.getLength(), entry.level() + " ", lAttr);
            doc.insertString(doc.getLength(), entry.message() + "\n", mAttr);
            if (doc.getLength() > 80_000) {
                doc.remove(0, 20_000);
            }
            logPane.setCaretPosition(doc.getLength());
        } catch (BadLocationException ignored) {
        }
    }

    private static JPanel labeled(String label, JComponent field) {
        JPanel p = new JPanel(new BorderLayout(0, 4));
        p.setOpaque(false);
        JLabel l = new JLabel(label);
        l.setFont(Theme.FONT_SMALL_BOLD);
        l.setForeground(Theme.textSecondary());
        p.add(l, BorderLayout.NORTH);
        p.add(field, BorderLayout.CENTER);
        return p;
    }

    private static final class TabButton extends JPanel {
        final String key;
        private final Theme.VectorIconType iconType;
        private final JLabel iconLbl = new JLabel("", SwingConstants.CENTER);
        private final JLabel textLbl;

        TabButton(String key, String text, Theme.VectorIconType iconType, Runnable onClick) {
            this.key = key;
            this.iconType = iconType;
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(BorderFactory.createEmptyBorder(8, 4, 6, 4));

            iconLbl.setAlignmentX(Component.CENTER_ALIGNMENT);
            textLbl = new JLabel(text, SwingConstants.CENTER);
            textLbl.setFont(Theme.FONT_SMALL_BOLD);
            textLbl.setAlignmentX(Component.CENTER_ALIGNMENT);

            add(iconLbl);
            add(Box.createVerticalStrut(3));
            add(textLbl);

            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    onClick.run();
                }
            });
            setActive(false);
        }

        void setActive(boolean active) {
            Color c = active ? Theme.textPrimary() : Theme.textMuted();
            iconLbl.setIcon(new Theme.VectorIcon(iconType, c, 17));
            textLbl.setForeground(c);
            repaint();
        }
    }
}
