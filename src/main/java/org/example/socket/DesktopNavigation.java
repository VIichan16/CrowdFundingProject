package org.example.socket;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;
import java.awt.*;
import java.awt.event.ActionListener;
import java.io.*;
import java.net.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

import static org.example.socket.DesktopWidgets.*;
import static org.example.socket.DesktopPages.*;

abstract class DesktopNavigation extends DesktopAdmin {
    abstract void openDeletionCenter();
    DesktopNavigation(int port) { super(port); }
    void menu() {
        pending.setVisible(false);
        pending.setSelected(false);
        nav.removeAll();

        account.setText(switch (role) {
            case "MAKER" -> "메이커 · " + name;
            case "SUPPORTER" -> "서포터 · " + name;
            case "ADMIN" -> "관리자 · " + name;
            default -> "로그인 전";
        });

        int[] menu = switch (role) {
            case "MAKER" -> new int[]{0, 12, 2, 7, 8, 9, 15};
            case "SUPPORTER" -> new int[]{0, 15};
            case "ADMIN" -> new int[]{0, 15};
            default -> new int[]{0, 1, 11};
        };

        for (int t : menu) button(TITLES[t], () -> {
            if (t == 1) showLoginDialog();
            else if (t == 15) openMyPageDialog();
            else if (t == 14) openAdminFundingDialog("", this);
            else page(t);
        });

        if ("MAKER".equals(role)) button("프로젝트 삭제 관리", this::openDeletionCenter);
        if ("ADMIN".equals(role)) button("관리자 센터", this::openAdminCenter);

        if (!role.isEmpty()) {
            String logoutSubtitle = "MAKER".equals(role) ? "메이커 계정" : null;
            button("로그아웃", logoutSubtitle, () -> {
                if (busy) return;
                disconnect();
                role = "";
                name = "";
                menu();
                page(0);
                refresh();
            });
        }

        nav.revalidate();
        nav.repaint();
    }

    void button(String title, Runnable action) {
        button(title, null, action);
    }

    void button(String title, String subtitle, Runnable action) {
        JButton b = new FlatButton();
        b.setText(title.equals("프로젝트") ? "프로젝트 둘러보기" : title);
        b.setFont(b.getFont().deriveFont(Font.PLAIN, 14f));
        b.setPreferredSize(new Dimension(Math.max(92, b.getFontMetrics(b.getFont()).stringWidth(b.getText()) + 36), 40));
        b.setFocusPainted(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        if (title.equals("로그인") || title.equals("관리자 센터") || title.equals("프로젝트 등록")) primary(b);
        b.addActionListener(e -> {
            if (!busy) action.run();
        });
        nav.add(b);
    }

    void showLoginDialog() {
        if (busy) return;

        JDialog dialog = new JDialog(this, "로그인", Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.setSize(430, 300);
        dialog.setResizable(false);
        dialog.setLocationRelativeTo(this);

        JPanel panel = new JPanel(new BorderLayout(14, 18));
        panel.setBorder(BorderFactory.createEmptyBorder(24, 28, 24, 28));
        JLabel title = new JLabel("로그인", SwingConstants.CENTER);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 25f));
        panel.add(title, BorderLayout.NORTH);

        JPanel fieldsPanel = new JPanel(new GridLayout(2, 2, 12, 14));
        JTextField loginId = new JTextField();
        JPasswordField password = new JPasswordField();
        fieldsPanel.add(new JLabel("아이디"));
        fieldsPanel.add(loginId);
        fieldsPanel.add(new JLabel("비밀번호"));
        fieldsPanel.add(password);
        panel.add(fieldsPanel, BorderLayout.CENTER);

        JPanel buttons = new JPanel(new GridLayout(1, 2, 10, 0));
        JButton login = new FlatButton("로그인");
        JButton cancel = new FlatButton("취소");
        primary(login);
        buttons.add(login);
        buttons.add(cancel);
        panel.add(buttons, BorderLayout.SOUTH);

        login.addActionListener(e -> {
            if (busy) return;
            String id = loginId.getText().strip();
            String pw = new String(password.getPassword());
            if (id.isBlank() || pw.isBlank()) {
                JOptionPane.showMessageDialog(dialog, "아이디와 비밀번호를 입력하세요.");
                return;
            }
            login.setEnabled(false);
            request(1, id + "\t" + pw, result -> {
                login.setEnabled(true);
                if (result.code() != Packet.SUCCESS) {
                    JOptionPane.showMessageDialog(dialog, result.body(), "로그인 실패", JOptionPane.WARNING_MESSAGE);
                    password.setText("");
                    return;
                }
                String[] values = result.body().split("\t", 2);
                role = values.length > 0 ? values[0] : "";
                name = values.length > 1 ? values[1] : "";
                menu();
                page(role.equals("MAKER") ? 12 : 0);
                dialog.dispose();
                refresh();
            });
        });
        cancel.addActionListener(e -> dialog.dispose());
        dialog.getRootPane().setDefaultButton(login);
        dialog.setContentPane(panel);
        dialog.setVisible(true);
    }

    void row(String label, JComponent component) {
        JPanel r = new JPanel(new BorderLayout(10, 0));
        r.setOpaque(false);
        r.setBorder(BorderFactory.createEmptyBorder(5, 8, 5, 8));

        JLabel l = new JLabel(label);
        l.setPreferredSize(new Dimension(role.isEmpty() ? 90 : 155, 26));

        r.add(l, BorderLayout.WEST);
        r.add(component);
        int rowHeight = "projectImagePreview".equals(component.getName()) || component instanceof JLabel && component.getPreferredSize().height >= 100 ? 190 : 48;
        r.setMaximumSize(new Dimension(Integer.MAX_VALUE, rowHeight));
        r.setPreferredSize(new Dimension(760, rowHeight));
        form.add(r);
    }

    void field(String label, JComponent c) {
        fields.add(c);
        row(label, c);
    }

    void reward() {
        form.add(new JSeparator());

        for (String label : new String[]{"리워드명", "설명", "필요 금액", "수량 (무제한은 0)"}) {
            field(label, new JTextField());
        }

        JTextField encoded = new JTextField();
        fields.add(encoded);

        JButton choose = new FlatButton("사진 선택 (JPG/PNG)");

        choose.addActionListener(e -> {
            if (busy) return;

            File selectedImage = ModernUi.chooseImage(this);
            if (selectedImage == null) return;

            try (var input = java.nio.file.Files.newInputStream(selectedImage.toPath())) {
                byte[] bytes = input.readNBytes(2 * 1024 * 1024 + 1);

                if (bytes.length > 2 * 1024 * 1024) {
                    throw new IOException("리워드 사진은 2 MiB 이하로 선택하세요.");
                }

                if (bytes.length == 0 || new ImageIcon(bytes).getIconWidth() <= 0) {
                    throw new IOException("사진을 읽을 수 없습니다.");
                }

                encoded.setText(java.util.Base64.getEncoder().encodeToString(bytes));
                choose.setText(selectedImage.getName());

            } catch (IOException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "사진 선택 실패", JOptionPane.ERROR_MESSAGE);
            }
        });

        JPanel photo = new JPanel(new BorderLayout());
        photo.add(choose);

        JButton clear = new FlatButton("제거");
        clear.addActionListener(e -> {
            if (!busy) {
                encoded.setText("");
                choose.setText("사진 선택 (JPG/PNG)");
            }
        });

        photo.add(clear, BorderLayout.EAST);
        row("리워드 사진 (선택)", photo);
        form.revalidate();
        form.repaint();
    }

}

