package com.ee2be.gui.ui;

import com.ee2be.auth.XboxAuthManager;
import net.raphimc.minecraftauth.msa.model.MsaDeviceCode;

import javax.swing.*;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.awt.geom.RoundRectangle2D;
import java.net.URI;

/**
 * Frameless, monochrome modal dialog for Microsoft / Xbox Live Device Code Flow.
 */
public final class XboxLoginDialog extends JDialog {
    private final JLabel statusLabel = new JLabel("コード取得中...", SwingConstants.CENTER);
    private final JLabel codeLabel = new JLabel("--------", SwingConstants.CENTER);
    private final Theme.ModernButton openBrowserBtn = new Theme.ModernButton(
            "ブラウザで開く", Theme.primaryBg(), Theme.primaryHover(), Theme.primaryFg(), null, 9);
    private final Theme.ModernButton copyCodeBtn = new Theme.ModernButton(
            "コピー", Theme.bgCard(), Theme.bgCardHover(), Theme.textPrimary(), Theme.border(), 9);

    private volatile String verificationUrl;
    private volatile String userCode;

    public XboxLoginDialog(JFrame owner, XboxAuthManager xboxAuth, Runnable onSuccess) {
        super(owner, true);
        setUndecorated(true);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setSize(340, 235);
        setLocationRelativeTo(owner);
        setShape(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), 14, 14));

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(Theme.bgCanvas());
        root.setBorder(BorderFactory.createLineBorder(Theme.border(), 1));

        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(Theme.bgBar());
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.border()),
                BorderFactory.createEmptyBorder(8, 14, 8, 8)
        ));
        JLabel title = new JLabel("Xbox Live ログイン");
        title.setFont(Theme.FONT_SECTION);
        title.setForeground(Theme.textPrimary());
        Theme.IconButton closeBtn = new Theme.IconButton(Theme.VectorIconType.CLOSE, true, "閉じる");
        closeBtn.addActionListener(e -> dispose());
        header.add(title, BorderLayout.WEST);
        header.add(closeBtn, BorderLayout.EAST);
        Theme.installWindowDrag(this, header);
        root.add(header, BorderLayout.NORTH);

        JPanel body = new JPanel(new BorderLayout(0, 14));
        body.setBackground(Theme.bgCanvas());
        body.setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));

        Theme.RoundedCard codeCard = new Theme.RoundedCard(12);
        codeCard.setLayout(new BorderLayout(0, 6));
        codeCard.setBorder(BorderFactory.createEmptyBorder(16, 14, 16, 14));

        codeLabel.setFont(new Font("Consolas", Font.BOLD, 25));
        codeLabel.setForeground(Theme.textPrimary());
        statusLabel.setFont(Theme.FONT_SMALL);
        statusLabel.setForeground(Theme.textSecondary());

        codeCard.add(codeLabel, BorderLayout.CENTER);
        codeCard.add(statusLabel, BorderLayout.SOUTH);
        body.add(codeCard, BorderLayout.CENTER);

        JPanel actions = new JPanel(new GridLayout(1, 2, 10, 0));
        actions.setOpaque(false);
        openBrowserBtn.setEnabled(false);
        copyCodeBtn.setEnabled(false);

        openBrowserBtn.addActionListener(e -> {
            if (verificationUrl != null) {
                try {
                    Desktop.getDesktop().browse(URI.create(verificationUrl));
                } catch (Exception ex) {
                    statusLabel.setText(ex.getMessage());
                }
            }
        });

        copyCodeBtn.addActionListener(e -> {
            if (userCode != null) {
                Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(userCode), null);
                copyCodeBtn.setText("コピー済");
                Timer t = new Timer(1400, ev -> copyCodeBtn.setText("コピー"));
                t.setRepeats(false);
                t.start();
            }
        });

        actions.add(openBrowserBtn);
        actions.add(copyCodeBtn);
        body.add(actions, BorderLayout.SOUTH);
        root.add(body, BorderLayout.CENTER);
        setContentPane(root);

        Thread authThread = new Thread(() -> {
            try {
                xboxAuth.loginInteractive(this::onDeviceCode);
                SwingUtilities.invokeLater(() -> {
                    if (onSuccess != null) onSuccess.run();
                    dispose();
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    statusLabel.setForeground(Theme.danger());
                    statusLabel.setText(ex.getMessage());
                });
            }
        }, "ee2be-xbox-login");
        authThread.setDaemon(true);
        authThread.start();
    }

    private void onDeviceCode(MsaDeviceCode dc) {
        this.userCode = dc.getUserCode();
        this.verificationUrl = dc.getDirectVerificationUri();
        SwingUtilities.invokeLater(() -> {
            codeLabel.setText(dc.getUserCode());
            statusLabel.setForeground(Theme.textSecondary());
            statusLabel.setText("ブラウザで認証を完了してください");
            openBrowserBtn.setEnabled(true);
            copyCodeBtn.setEnabled(true);
        });
    }
}
