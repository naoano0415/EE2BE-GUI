package com.ee2be.gui.ui;

import com.ee2be.gui.update.UpdateService;

import javax.swing.*;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import java.net.URI;
import java.nio.file.Path;

/**
 * Frameless monochrome update dialog that checks GitHub Releases,
 * downloads the ZIP with live progress, and hands off to the standalone updater.
 */
public final class UpdateDialog extends JDialog {
    private final JLabel versionLabel = new JLabel("確認中...", SwingConstants.CENTER);
    private final JLabel statusLabel = new JLabel(" ", SwingConstants.CENTER);
    private final JTextArea notesArea = new JTextArea();
    private final JProgressBar progressBar = new JProgressBar(0, 100);
    private final Theme.ModernButton actionBtn = new Theme.ModernButton(
            "アップデート", Theme.primaryBg(), Theme.primaryHover(), Theme.primaryFg(), null, 9);
    private final Theme.ModernButton webBtn = new Theme.ModernButton(
            "GitHub", Theme.bgCard(), Theme.bgCardHover(), Theme.textPrimary(), Theme.border(), 9);

    private volatile UpdateService.ReleaseInfo release;
    private final Runnable onBeforeExit;

    public UpdateDialog(JFrame owner, UpdateService.ReleaseInfo preloaded, Runnable onBeforeExit) {
        super(owner, true);
        this.release = preloaded;
        this.onBeforeExit = onBeforeExit;

        setUndecorated(true);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setSize(360, 310);
        setLocationRelativeTo(owner);
        setShape(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), 14, 14));

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(Theme.bgCanvas());
        root.setBorder(BorderFactory.createLineBorder(Theme.border(), 1));

        // Header
        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(Theme.bgBar());
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.border()),
                BorderFactory.createEmptyBorder(8, 14, 8, 8)
        ));
        JLabel title = new JLabel("アップデート");
        title.setFont(Theme.FONT_SECTION);
        title.setForeground(Theme.textPrimary());
        Theme.IconButton closeBtn = new Theme.IconButton(Theme.VectorIconType.CLOSE, true, "閉じる");
        closeBtn.addActionListener(e -> dispose());
        header.add(title, BorderLayout.WEST);
        header.add(closeBtn, BorderLayout.EAST);
        Theme.installWindowDrag(this, header);
        root.add(header, BorderLayout.NORTH);

        // Body
        JPanel body = new JPanel(new BorderLayout(0, 10));
        body.setBackground(Theme.bgCanvas());
        body.setBorder(BorderFactory.createEmptyBorder(14, 16, 16, 16));

        JPanel topInfo = new JPanel();
        topInfo.setLayout(new BoxLayout(topInfo, BoxLayout.Y_AXIS));
        topInfo.setOpaque(false);
        versionLabel.setFont(Theme.FONT_TITLE);
        versionLabel.setForeground(Theme.textPrimary());
        versionLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        statusLabel.setFont(Theme.FONT_SMALL);
        statusLabel.setForeground(Theme.textSecondary());
        statusLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        topInfo.add(versionLabel);
        topInfo.add(Box.createVerticalStrut(4));
        topInfo.add(statusLabel);
        body.add(topInfo, BorderLayout.NORTH);

        notesArea.setEditable(false);
        notesArea.setLineWrap(true);
        notesArea.setWrapStyleWord(true);
        notesArea.setFont(Theme.FONT_SMALL);
        notesArea.setBackground(Theme.bgCard());
        notesArea.setForeground(Theme.textSecondary());
        notesArea.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
        JScrollPane scroll = new JScrollPane(notesArea);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.border(), 1, true));
        scroll.getViewport().setBackground(Theme.bgCard());
        body.add(scroll, BorderLayout.CENTER);

        JPanel bottom = new JPanel();
        bottom.setLayout(new BoxLayout(bottom, BoxLayout.Y_AXIS));
        bottom.setOpaque(false);

        progressBar.setVisible(false);
        progressBar.setStringPainted(true);
        progressBar.setFont(Theme.FONT_SMALL);
        progressBar.setForeground(Theme.success());
        progressBar.setBackground(Theme.bgCard());
        bottom.add(progressBar);
        bottom.add(Box.createVerticalStrut(10));

        JPanel btns = new JPanel(new GridLayout(1, 2, 10, 0));
        btns.setOpaque(false);
        actionBtn.setEnabled(false);
        actionBtn.addActionListener(e -> startDownloadAndUpdate());
        webBtn.addActionListener(e -> openReleasesPage());
        btns.add(webBtn);
        btns.add(actionBtn);
        bottom.add(btns);
        body.add(bottom, BorderLayout.SOUTH);

        root.add(body, BorderLayout.CENTER);
        setContentPane(root);

        if (preloaded != null) {
            showRelease(preloaded);
        } else {
            checkNowAsync();
        }
    }

    private void checkNowAsync() {
        versionLabel.setText("v" + UpdateService.currentVersion());
        statusLabel.setText("GitHub を確認中...");
        Thread t = new Thread(() -> {
            try {
                UpdateService.ReleaseInfo latest = UpdateService.fetchLatestRelease();
                SwingUtilities.invokeLater(() -> {
                    if (latest != null && UpdateService.isNewer(latest.version(), UpdateService.currentVersion())) {
                        this.release = latest;
                        showRelease(latest);
                    } else {
                        versionLabel.setText("v" + UpdateService.currentVersion());
                        statusLabel.setForeground(Theme.success());
                        statusLabel.setText("最新バージョンです");
                        notesArea.setText("現在ご利用のバージョンは最新です。");
                        actionBtn.setEnabled(false);
                    }
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    statusLabel.setForeground(Theme.danger());
                    statusLabel.setText("確認失敗: " + ex.getMessage());
                });
            }
        }, "ee2be-update-check");
        t.setDaemon(true);
        t.start();
    }

    private void showRelease(UpdateService.ReleaseInfo info) {
        versionLabel.setText("v" + UpdateService.currentVersion() + "  →  v" + info.version());
        statusLabel.setForeground(Theme.success());
        statusLabel.setText("新しいバージョンが利用可能です");
        notesArea.setText(info.notes().isBlank() ? info.tagName() : info.notes());
        notesArea.setCaretPosition(0);
        actionBtn.setEnabled(info.downloadUrl() != null && !info.downloadUrl().isBlank());
    }

    private void startDownloadAndUpdate() {
        UpdateService.ReleaseInfo info = this.release;
        if (info == null) return;

        Path appDir = UpdateService.detectAppDir();
        if (appDir == null) {
            statusLabel.setForeground(Theme.warning());
            statusLabel.setText("自動更新は EXE 版から起動時のみ利用できます");
            return;
        }

        actionBtn.setEnabled(false);
        webBtn.setEnabled(false);
        progressBar.setVisible(true);
        progressBar.setValue(0);
        statusLabel.setForeground(Theme.textSecondary());
        statusLabel.setText("ダウンロード中...");

        Thread t = new Thread(() -> {
            try {
                Path zip = UpdateService.downloadReleaseZip(info, pct -> SwingUtilities.invokeLater(() -> {
                    progressBar.setValue(pct);
                    statusLabel.setText("ダウンロード中... " + pct + "%");
                }));
                SwingUtilities.invokeLater(() -> statusLabel.setText("アップデータを起動しています..."));
                UpdateService.launchExternalUpdater(appDir, zip);
                if (onBeforeExit != null) {
                    onBeforeExit.run();
                }
                System.exit(0);
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    statusLabel.setForeground(Theme.danger());
                    statusLabel.setText("エラー: " + ex.getMessage());
                    actionBtn.setEnabled(true);
                    webBtn.setEnabled(true);
                });
            }
        }, "ee2be-update-download");
        t.setDaemon(true);
        t.start();
    }

    private void openReleasesPage() {
        try {
            String url = (release != null && release.htmlUrl() != null)
                    ? release.htmlUrl()
                    : UpdateService.releasesPageUrl();
            Desktop.getDesktop().browse(URI.create(url));
        } catch (Exception ignored) {
        }
    }
}
