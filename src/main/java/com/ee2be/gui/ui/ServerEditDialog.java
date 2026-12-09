package com.ee2be.gui.ui;

import com.ee2be.config.GuiConfig;

import javax.swing.*;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import java.util.function.Consumer;

/**
 * Frameless, monochrome modal dialog for adding or editing a Bedrock server.
 */
public final class ServerEditDialog extends JDialog {
    public ServerEditDialog(JFrame owner, GuiConfig.ServerPreset existing, Consumer<GuiConfig.ServerPreset> onSave) {
        super(owner, true);
        setUndecorated(true);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setSize(340, 365);
        setLocationRelativeTo(owner);
        setShape(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), 14, 14));

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(Theme.bgCanvas());
        root.setBorder(BorderFactory.createLineBorder(Theme.border(), 1));

        // Frameless header
        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(Theme.bgBar());
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.border()),
                BorderFactory.createEmptyBorder(8, 14, 8, 8)
        ));
        JLabel title = new JLabel(existing == null ? "サーバーを追加" : "サーバーを編集");
        title.setFont(Theme.FONT_SECTION);
        title.setForeground(Theme.textPrimary());
        Theme.IconButton closeBtn = new Theme.IconButton(Theme.VectorIconType.CLOSE, true, "閉じる");
        closeBtn.addActionListener(e -> dispose());
        header.add(title, BorderLayout.WEST);
        header.add(closeBtn, BorderLayout.EAST);
        Theme.installWindowDrag(this, header);
        root.add(header, BorderLayout.NORTH);

        JPanel body = new JPanel();
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.setBackground(Theme.bgCanvas());
        body.setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));

        JTextField nameField = Theme.createTextField(existing != null ? existing.name : "", "例: The Hive");
        JTextField hostField = Theme.createTextField(existing != null ? existing.host : "", "例: geo.hivebedrock.network");
        JTextField portField = Theme.createTextField(existing != null ? String.valueOf(existing.port) : "19132", "19132");
        Theme.ToggleSwitch onlineSwitch = new Theme.ToggleSwitch(existing == null || existing.onlineMode);

        String[] protoLabels = {"自動（推奨）", "26.30 (1001)", "26.40 (2168)", "26.63 (2225)"};
        int[] protoValues = {0, 1001, 2168, 2225};
        JComboBox<String> protoBox = new JComboBox<>(protoLabels);
        protoBox.setFont(Theme.FONT_BODY);
        protoBox.setBackground(Theme.bgInput());
        protoBox.setForeground(Theme.textPrimary());
        int currentProto = existing != null ? existing.protocolVersion : 0;
        for (int i = 0; i < protoValues.length; i++) {
            if (protoValues[i] == currentProto) {
                protoBox.setSelectedIndex(i);
                break;
            }
        }

        body.add(fieldBlock("サーバー名", nameField));
        body.add(Box.createVerticalStrut(10));

        JPanel addrRow = new JPanel(new GridBagLayout());
        addrRow.setOpaque(false);
        addrRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        addrRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 56));
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 0.7;
        c.insets = new Insets(0, 0, 0, 8);
        addrRow.add(fieldBlock("アドレス", hostField), c);
        c.gridx = 1;
        c.weightx = 0.3;
        c.insets = new Insets(0, 0, 0, 0);
        addrRow.add(fieldBlock("ポート", portField), c);
        body.add(addrRow);
        body.add(Box.createVerticalStrut(12));

        JPanel onlineRow = new JPanel(new BorderLayout());
        onlineRow.setOpaque(false);
        onlineRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        onlineRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
        JLabel ol = new JLabel("オンライン認証 (Xbox)");
        ol.setFont(Theme.FONT_BODY_BOLD);
        ol.setForeground(Theme.textPrimary());
        onlineRow.add(ol, BorderLayout.WEST);
        onlineRow.add(onlineSwitch, BorderLayout.EAST);
        body.add(onlineRow);
        body.add(Box.createVerticalStrut(10));
        body.add(fieldBlock("接続プロトコル", protoBox));

        JLabel errLbl = new JLabel(" ");
        errLbl.setFont(Theme.FONT_SMALL);
        errLbl.setForeground(Theme.danger());
        errLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        body.add(Box.createVerticalStrut(6));
        body.add(errLbl);
        body.add(Box.createVerticalGlue());

        JPanel btns = new JPanel(new GridLayout(1, 2, 10, 0));
        btns.setOpaque(false);
        btns.setAlignmentX(Component.LEFT_ALIGNMENT);
        btns.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));

        Theme.ModernButton cancelBtn = new Theme.ModernButton(
                "キャンセル", Theme.bgCard(), Theme.bgCardHover(), Theme.textSecondary(), Theme.border(), 9);
        cancelBtn.addActionListener(e -> dispose());

        Theme.ModernButton saveBtn = new Theme.ModernButton(
                "保存", Theme.primaryBg(), Theme.primaryHover(), Theme.primaryFg(), null, 9);
        saveBtn.addActionListener(e -> {
            String host = hostField.getText().trim();
            if (host.isBlank()) {
                errLbl.setText("アドレスを入力してください");
                return;
            }
            int port;
            try {
                port = Integer.parseInt(portField.getText().trim());
                if (port < 1 || port > 65535) throw new NumberFormatException();
            } catch (NumberFormatException ex) {
                errLbl.setText("ポート番号が不正です");
                return;
            }
            String name = nameField.getText().trim();
            if (name.isBlank()) name = host;
            int selectedProto = protoValues[Math.max(0, protoBox.getSelectedIndex())];
            onSave.accept(new GuiConfig.ServerPreset(name, host, port, onlineSwitch.isSelected(), selectedProto));
            dispose();
        });

        btns.add(cancelBtn);
        btns.add(saveBtn);
        body.add(btns);
        root.add(body, BorderLayout.CENTER);
        setContentPane(root);
    }

    private static JPanel fieldBlock(String label, JComponent field) {
        JPanel p = new JPanel(new BorderLayout(0, 4));
        p.setOpaque(false);
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, 56));
        JLabel l = new JLabel(label);
        l.setFont(Theme.FONT_SMALL_BOLD);
        l.setForeground(Theme.textSecondary());
        p.add(l, BorderLayout.NORTH);
        p.add(field, BorderLayout.CENTER);
        return p;
    }
}
