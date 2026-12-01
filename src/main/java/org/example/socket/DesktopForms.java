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

abstract class DesktopForms extends DesktopAccount {
    private JRadioButton signupMaker;
    DesktopForms(int port) { super(port); }
    JPanel infoCard(String title, String description) {
        JPanel card = new JPanel(new BorderLayout(0, 7));
        card.setBackground(new Color(250, 250, 250));
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(236, 236, 236)),
                BorderFactory.createEmptyBorder(9, 13, 9, 13)));
        JLabel heading = new JLabel(title);
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, 14f));
        JTextArea body = new JTextArea(description);
        body.setEditable(false);
        body.setLineWrap(true);
        body.setWrapStyleWord(true);
        body.setColumns(30);
        body.setRows(1);
        body.setFocusable(false);
        body.setOpaque(false);
        body.setForeground(new Color(110, 110, 110));
        body.setFont(body.getFont().deriveFont(12f));
        card.add(heading, BorderLayout.NORTH);
        card.add(body, BorderLayout.CENTER);
        return card;
    }

    void updateHomePreview() {
        if (type != 0 || form.getComponentCount() == 0) return;
        int viewRow = catalog.getSelectedRow();
        if (viewRow < 0) return;
        int modelRow = catalog.convertRowIndexToModel(viewRow);
        String title = String.valueOf(catalogModel.getValueAt(modelRow, 2));
        String category = String.valueOf(catalogModel.getValueAt(modelRow, 3));
        String state = String.valueOf(catalogModel.getValueAt(modelRow, 4));
        for (Component component : ((JPanel) form.getComponent(0)).getComponents()) {
            if (component instanceof JLabel label && "homeSelectedTitle".equals(label.getName())) label.setText(title);
            if (component instanceof JLabel label && "homeSelectedMeta".equals(label.getName())) label.setText(category + "  ·  " + state);
        }
    }

    void loadExistingProjectImage(String projectId, JButton chooseBtn, JLabel preview) {
        if (projectId == null || projectId.isBlank() || busy) return;
        request(18, projectId, res -> {
            if (type != 7 || projectImage != null) return;
            if (res.code() == Packet.SUCCESS && res.body() != null && !res.body().isBlank()) {
                try {
                    ImageIcon icon = new ImageIcon(java.util.Base64.getDecoder().decode(res.body()));
                    if (icon.getIconWidth() > 0 && icon.getIconHeight() > 0) {
                        chooseBtn.setText("새 사진 선택 (기존 사진 유지 중)");
                        preview.setText("");
                        preview.setIcon(scaled(icon, 220, 150));
                        return;
                    }
                } catch (IllegalArgumentException ignored) {}
            }
            chooseBtn.setText("대표 사진 선택/변경 (JPG/PNG)");
            preview.setIcon(null);
            preview.setText("등록된 대표 사진이 없습니다. 새 사진을 선택하세요.");
        });
    }

    void page(int t) {
        type = t;
        projectImage = null;

        entrySwitch.setVisible(t == 11);
        submit.setVisible(t != 0);
        entrySwitch.setText(t == 1 ? "회원가입" : "로그인으로");

        fields.clear();
        form.removeAll();
        output.removeAll();

        heading.setText(t == 0 ? "" : TITLES[t]);

        submit.setText(t == 1 ? "로그인" : t == 2 ? "프로젝트 등록" : t == 15 ? "개인정보 수정" : t == 3 || t == 10 || t == 12 || t == 14 ? "조회" : "실행");
        status.setText(" ");

        JButton editChooseBtnRef = null;
        JLabel editPreviewRef = null;

        if (t == 3) {
            field("조회 방식", new JComboBox<>(new String[]{"전체 목록", "프로젝트 ID", "제목", "카테고리", "상태"}));
            field("검색값 (전체 목록은 생략)", new JTextField());
        } else if (t == 12 || t == 7 || t == 8 || t == 9) {
            JComboBox<MakerProject> choices = new JComboBox<>();
            field("내 프로젝트 선택", choices);
            if (t == 7) {
                for (int i = 1; i < FIELDS[7].length; i++) field(FIELDS[7][i], new JTextField());

                JButton chooseEditImg = new FlatButton("대표 사진 선택/변경 (JPG/PNG)");
                JButton resetEditImg = new FlatButton("변경 취소");
                JPanel editImgControls = new JPanel(new BorderLayout(6, 0));
                editImgControls.add(chooseEditImg, BorderLayout.CENTER);
                editImgControls.add(resetEditImg, BorderLayout.EAST);

                JLabel editImgPreview = new JLabel("프로젝트를 선택하면 대표 사진이 표시됩니다.", SwingConstants.CENTER);
                editImgPreview.setName("projectImagePreview");
                editImgPreview.setPreferredSize(new Dimension(240, 170));
                editImgPreview.setMinimumSize(new Dimension(240, 170));
                editImgPreview.setOpaque(true);
                editImgPreview.setBackground(ModernUi.LIGHT_BACKGROUND);
                editImgPreview.setForeground(new Color(117, 117, 117));
                editImgPreview.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(ModernUi.NEUTRAL_BORDER),
                        BorderFactory.createEmptyBorder(6, 6, 6, 6)
                ));

                editChooseBtnRef = chooseEditImg;
                editPreviewRef = editImgPreview;

                final JButton fChoose = chooseEditImg;
                final JLabel fPreview = editImgPreview;

                chooseEditImg.addActionListener(e -> {
                    if (busy) return;
                    File selectedImage = ModernUi.chooseImage(this);
                if (selectedImage == null) return;
                    try (var input = java.nio.file.Files.newInputStream(selectedImage.toPath())) {
                        byte[] bytes = input.readNBytes(2 * 1024 * 1024 + 1);
                        if (bytes.length > 2 * 1024 * 1024) { // [#4] 서버·패킷 한도와 같은 2 MiB
                            throw new IOException("사진은 2 MiB 이하로 줄여 주세요.");
                        }
                        ImageIcon icon = new ImageIcon(bytes);
                        if (icon.getIconWidth() <= 0 || icon.getIconHeight() <= 0) {
                            throw new IOException("사진 파일을 읽을 수 없습니다.");
                        }
                        projectImage = java.util.Base64.getEncoder().encodeToString(bytes);
                        fChoose.setText(selectedImage.getName() + " (교체 예정)");
                        fPreview.setText("");
                        fPreview.setIcon(scaled(icon, 220, 150));
                        status.setText("새 대표 사진이 선택되었습니다. [수정 저장]을 누르면 반영됩니다.");
                    } catch (IOException ex) {
                        JOptionPane.showMessageDialog(this, ex.getMessage(), "사진 첨부 실패", JOptionPane.ERROR_MESSAGE);
                    }
                });

                resetEditImg.addActionListener(e -> {
                    if (busy) return;
                    projectImage = null;
                    Object sel = choices.getSelectedItem();
                    if (sel instanceof MakerProject mp) {
                        loadExistingProjectImage(mp.id(), fChoose, fPreview);
                    } else {
                        fChoose.setText("대표 사진 선택/변경 (JPG/PNG)");
                        fPreview.setIcon(null);
                        fPreview.setText("프로젝트를 선택하면 대표 사진이 표시됩니다.");
                    }
                    status.setText("대표 사진 변경을 취소했습니다.");
                });

                choices.addActionListener(e -> {
                    if (type != 7 || fields.size() < 7 || fields.get(0) != choices) return;
                    MakerProject selected = (MakerProject) choices.getSelectedItem();
                    for (int i = 1; i <= 6; i++) ((JTextField) fields.get(i)).setText(selected == null ? "" : selected.editFields()[i-1]);
                    projectImage = null;
                    if (selected != null) {
                        loadExistingProjectImage(selected.id(), fChoose, fPreview);
                    } else {
                        fChoose.setText("대표 사진 선택/변경 (JPG/PNG)");
                        fPreview.setIcon(null);
                        fPreview.setText("프로젝트를 선택하면 대표 사진이 표시됩니다.");
                    }
                });

                row("대표 사진 수정", editImgControls);
                row("사진 미리보기", editImgPreview);
            }
            if (t == 9) row("신청 조건", new JLabel("리워드 2개 이상 · 수량 한정 1개 이상"));
            submit.setText(t == 7 ? "수정 저장" : t == 8 ? "리워드 등록" : t == 9 ? "승인 신청" : "조회");
            JButton reload = new FlatButton("프로젝트 목록 새로고침");
            final JButton fChooseForReload = editChooseBtnRef;
            final JLabel fPreviewForReload = editPreviewRef;
            reload.addActionListener(e -> loadMakerProjects(choices, fChooseForReload, fPreviewForReload));
            row("목록 관리", reload);
            javax.swing.Timer loader = new javax.swing.Timer(100, null);
            loader.addActionListener(e -> {
                if (type != t || fields.isEmpty() || fields.get(0) != choices) { loader.stop(); return; }
                if (!busy) { loader.stop(); loadMakerProjects(choices, fChooseForReload, fPreviewForReload); }
            });
            loader.start();
        } else if (t == 15) {
            field("이름", new JTextField());
            field("전화번호 (010-0000-0000)", new JTextField());
            field("자기소개", new JTextField());
            field("현재 비밀번호 (변경 시 입력)", new JPasswordField());
            field("새 비밀번호 (8~72자)", new JPasswordField());
            field("새 비밀번호 확인", new JPasswordField());
        } else {
            for (String s : FIELDS[t]) {
                field(s, s.equals("비밀번호") ? new JPasswordField() : s.equals("처리") ? new JComboBox<>(new String[]{"승인", "거절"}) : new JTextField());
            }
        }

        if (t == 11) {
            JRadioButton supporter = new JRadioButton("서포터 (후원자)", true);
            JRadioButton maker = new JRadioButton("메이커 (창작자)");
            supporter.setOpaque(false);
            maker.setOpaque(false);
            ButtonGroup group = new ButtonGroup();
            group.add(supporter);
            group.add(maker);
            JPanel choices = new JPanel(new GridLayout(1, 2, 8, 0));
            choices.setOpaque(false);
            choices.add(supporter);
            choices.add(maker);
            signupMaker = maker;
            row("회원 유형", choices);
            Component roleRow = form.getComponent(form.getComponentCount() - 1);
            form.setComponentZOrder(roleRow, 0);
            submit.setText("회원가입");
        }

        if (t == 2) {
            JButton choose = new FlatButton("대표 사진 선택 (JPG/PNG)");

            JLabel imagePreview = new JLabel("선택한 대표 사진이 여기에 표시됩니다.", SwingConstants.CENTER);
            imagePreview.setName("projectImagePreview");
            imagePreview.setPreferredSize(new Dimension(240, 170));
            imagePreview.setMinimumSize(new Dimension(240, 170));
            imagePreview.setOpaque(true);
            imagePreview.setBackground(ModernUi.LIGHT_BACKGROUND);
            imagePreview.setForeground(new Color(117, 117, 117));
            imagePreview.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(ModernUi.NEUTRAL_BORDER),
                    BorderFactory.createEmptyBorder(6, 6, 6, 6)
            ));

            choose.addActionListener(e -> {
                if (busy) return;

                File selectedImage = ModernUi.chooseImage(this);
                if (selectedImage == null) return;

                try (var input = java.nio.file.Files.newInputStream(selectedImage.toPath())) {
                    byte[] bytes = input.readNBytes(2 * 1024 * 1024 + 1);

                    if (bytes.length > 2 * 1024 * 1024) { // [#4] 서버·패킷 한도와 같은 2 MiB
                        throw new IOException("사진은 2 MiB 이하로 줄여 주세요.");
                    }

                    ImageIcon icon = new ImageIcon(bytes);

                    if (icon.getIconWidth() <= 0 || icon.getIconHeight() <= 0) {
                        throw new IOException("사진 파일을 읽을 수 없습니다.");
                    }

                    projectImage = java.util.Base64.getEncoder().encodeToString(bytes);
                    choose.setText(selectedImage.getName());
                    imagePreview.setText("");
                    imagePreview.setIcon(scaled(icon, 220, 150));
                    status.setText("대표 사진 선택 완료");

                } catch (IOException ex) {
                    projectImage = null;
                    choose.setText("대표 사진 선택 (JPG/PNG)");
                    imagePreview.setIcon(null);
                    imagePreview.setText("사진 미리보기를 표시할 수 없습니다.");
                    status.setText(ex.getMessage());
                    JOptionPane.showMessageDialog(this, ex.getMessage(), "사진 첨부 실패", JOptionPane.ERROR_MESSAGE);
                }
            });

            row("대표 사진", choose);
            row("사진 미리보기", imagePreview);
        }

        if (t == 8) {
            JButton more = new FlatButton("리워드 행 추가");
            more.addActionListener(e -> {
                if (!busy) reward();
            });

            row("여러 리워드를 한 번에 등록", more);
            reward();
        }

        if (t == 10) {
            row("입력 없이 조회 버튼을 누르세요.", new JLabel());
        }

        centerContent.removeAll();
        centerContent.add(t == 0 ? catalogPanel : work, BorderLayout.CENTER);
        SwingUtilities.invokeLater(() -> workScroll.getVerticalScrollBar().setValue(0));
        for (Component item : nav.getComponents()) {
            if (item instanceof JButton button) {
                boolean active = button.getText().equals(t == 0 ? "프로젝트 둘러보기" : TITLES[t]);
                button.putClientProperty("navActive", active);
                button.setBackground(active ? ModernUi.SELECTED_BACKGROUND : SURFACE);
                button.setForeground(active ? ModernUi.SELECTED_FOREGROUND : INK);
                button.repaint();
            }
        }
        centerContent.revalidate();
        centerContent.repaint();

        form.revalidate();
        form.repaint();
        output.revalidate();
        output.repaint();

        if (t == 15) {
            request(15, "", p -> {
                if (p.code() != Packet.SUCCESS) {
                    status.setText("회원정보 조회 실패: " + p.body());
                    return;
                }
                String[] lines = p.body().split("\n", -1);
                if (lines.length < 2) {
                    status.setText("회원정보를 찾을 수 없습니다.");
                    return;
                }
                String[] data = lines[1].split("\t", -1);
                if (data.length < 6) {
                    status.setText("회원정보 형식이 올바르지 않습니다.");
                    return;
                }
                ((JTextField) fields.get(0)).setText(data[2]);
                ((JTextField) fields.get(1)).setText(data[4]);
                ((JTextField) fields.get(2)).setText(data[5].equals("null") ? "" : data[5]);
                status.setText("회원정보를 불러왔습니다. 비밀번호 변경은 아래 3개 항목을 모두 입력하세요.");
                if (t == 15) {
                    if (role.equals("SUPPORTER")) {
                        request(10, "", history -> {
                            if (history.code() == Packet.SUCCESS) {
                                appendFundingHistory(history.body());
                            } else {
                                status.setText("회원정보는 불러왔지만 후원 내역 조회에 실패했습니다: " + history.body());
                            }
                        });
                    } else {
                        appendFundingHistory("후원 내역은 후원자 계정에서 확인할 수 있습니다.");
                    }
                }
            });
        }
    }

    String value(JComponent c) {
        if (c instanceof JPasswordField p) {
            char[] chars = p.getPassword();
            try {
                return new String(chars);
            } finally {
                java.util.Arrays.fill(chars, '\0');
            }
        }

        if (c instanceof JTextField f) return f.getText().strip();

        return String.valueOf(((JComboBox<?>) c).getSelectedItem());
    }

    void send() {
        if (busy) return;

        int t = type;
        var values = new ArrayList<String>();

        for (var c : fields) values.add(value(c));
        if (t == 11) values.add(signupMaker.isSelected() ? "MAKER" : "SUPPORTER");

        if (t == 3) {
            String mode = values.get(0);
            String term = values.get(1);
            values.clear();

            if (!mode.equals("전체 목록")) {
                if (term.isBlank()) {
                    status.setText("검색값을 입력하세요.");
                    return;
                }

                if (!mode.equals("프로젝트 ID")) values.add(mode);
                values.add(term);
            }
        }

        if (t == 12 || t == 7 || t == 8 || t == 9) {
            Object selected = ((JComboBox<?>) fields.get(0)).getSelectedItem();
            if (!(selected instanceof MakerProject project)) { status.setText("프로젝트를 선택하세요."); return; }
            if (t != 12 && (!"대기".equals(project.state()) || !(project.approval().isBlank() || "거절".equals(project.approval())))) {
                JOptionPane.showMessageDialog(this, "미신청 또는 승인 거절된 대기 프로젝트만 처리할 수 있습니다."); return;
            }
            values.set(0, project.id());
            if (t == 9 && JOptionPane.showConfirmDialog(this, project.title() + " 프로젝트의 승인을 신청하시겠습니까?", "승인 신청", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        }

        if (t == 14 && values.get(0).isBlank()) values.clear();

        for (String s : values) {
            if (s.indexOf('\t') >= 0 || s.indexOf('\n') >= 0 || s.indexOf('\r') >= 0) {
                status.setText("탭과 줄바꿈은 사용할 수 없어요.");
                return;
            }
        }

        if (t == 2 || t == 7) {
            int dateOffset = (t == 7) ? 5 : 4;
            try {
                java.time.LocalDate start = java.time.LocalDate.parse(values.get(dateOffset).trim());
                java.time.LocalDate end = java.time.LocalDate.parse(values.get(dateOffset + 1).trim());
                if (start.isBefore(java.time.LocalDate.now())) {
                    String msg = "시작일은 오늘 이후로 입력하세요.";
                    status.setText(msg);
                    JOptionPane.showMessageDialog(this, msg, "입력 오류", JOptionPane.WARNING_MESSAGE);
                    return;
                }
                if (end.isBefore(start)) {
                    String msg = "종료일은 시작일 이후로 입력하세요.";
                    status.setText(msg);
                    JOptionPane.showMessageDialog(this, msg, "입력 오류", JOptionPane.WARNING_MESSAGE);
                    return;
                }
            } catch (java.time.format.DateTimeParseException ex) {
                String msg = "날짜는 YYYY-MM-DD 형식으로 입력하세요.";
                status.setText(msg);
                JOptionPane.showMessageDialog(this, msg, "형식 오류", JOptionPane.WARNING_MESSAGE);
                return;
            }
        }

        if (t == 2) {
            if (projectImage == null) {
                JOptionPane.showMessageDialog(this, "대표 사진을 먼저 선택하세요. 선택에 성공하면 버튼에 파일명이 표시됩니다.", "사진 첨부 필요", JOptionPane.WARNING_MESSAGE);
                return;
            }

            values.add(projectImage);
        }

        if (t == 7 && projectImage != null) {
            values.add(projectImage);
        }

        if (t == 8) {
            if (values.size() < 6 || (values.size() - 1) % 5 != 0) {
                status.setText("리워드 입력 항목 구성이 올바르지 않습니다. 리워드마다 이름, 설명, 금액, 수량, 사진 항목이 필요합니다.");
                return;
            }

            values.add(0, "images-v1");
        }

        if (t == 15) {
            String currentPassword = values.get(3);
            String newPassword = values.get(4);
            String confirmPassword = values.get(5);
            boolean passwordRequested = !currentPassword.isEmpty() || !newPassword.isEmpty() || !confirmPassword.isEmpty();
            if (passwordRequested) {
                if (currentPassword.isBlank() || newPassword.isBlank() || confirmPassword.isBlank()) {
                    status.setText("비밀번호 변경 시 현재 비밀번호와 새 비밀번호, 확인을 모두 입력하세요.");
                    return;
                }
                if (newPassword.length() < 8 || newPassword.length() > 72) {
                    status.setText("새 비밀번호는 8~72자로 입력하세요.");
                    return;
                }
                if (!newPassword.equals(confirmPassword)) {
                    status.setText("새 비밀번호와 비밀번호 확인이 일치하지 않습니다.");
                    return;
                }
            }
        }

        String body = String.join("\t", values);

        if (body.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > Packet.MAX) {
            status.setText("사진과 입력값을 합친 크기가 전송 한도를 넘었습니다.");
            return;
        }

        for (var c : fields) {
            if (c instanceof JPasswordField p) p.setText("");
        }

        int requestType = t == 15 ? 19 : t;
        request(requestType, body, p -> {
            if (t == 1) {
                String[] login = p.body().split("\t", 2);
                role = p.code() == Packet.SUCCESS ? login[0] : "";
                name = role.isEmpty() || login.length < 2 ? "" : login[1];

                menu();

                if (!role.isEmpty()) {
                    page(role.equals("MAKER") ? 12 : 0);
                }
            }

            if (t == 15 && p.code() == Packet.SUCCESS) {
                name = values.get(0);
                account.setText(switch (role) {
                    case "MAKER" -> "메이커 · " + name;
                    case "SUPPORTER" -> "서포터 · " + name;
                    case "ADMIN" -> "관리자 · " + name;
                    default -> name;
                });
                status.setText(p.body());
                JOptionPane.showMessageDialog(this, p.body(), "수정 완료", JOptionPane.INFORMATION_MESSAGE);
                render(p, requestType);
                return;
            }

            // [S1] 회원가입에 성공하면 로그인 화면으로 이동하고 가입한 아이디를 채워 둔다.
            if (t == 11 && p.code() == Packet.SUCCESS) {
                String signedUpId = values.get(0);
                page(1);
                if (!fields.isEmpty() && fields.get(0) instanceof JTextField idField) idField.setText(signedUpId);
                status.setText("회원가입이 완료되었습니다. 비밀번호를 입력해 로그인하세요.");
                JOptionPane.showMessageDialog(this, "회원가입이 완료되었습니다.\n가입한 아이디로 로그인하세요.", "회원가입 완료", JOptionPane.INFORMATION_MESSAGE);
                return;
            }

            if ((t == 7 || t == 8 || t == 9 || t == 12) && type != t) return;
            if (t == 9 && p.code() == Packet.SUCCESS) {
                render(p, requestType);
                page(9);
                JOptionPane.showMessageDialog(this, p.body());
                return;
            }
            render(p, requestType);

            if (t == 7 && p.code() == Packet.SUCCESS) { page(7); JOptionPane.showMessageDialog(this, p.body()); }
            // [P] 수정이 거절되면 이유(사진 크기·형식 등)를 팝업으로도 보여 준다.
            if (t == 7 && p.code() != Packet.SUCCESS) JOptionPane.showMessageDialog(this, p.body(), "프로젝트 수정 실패", JOptionPane.WARNING_MESSAGE);
            if (t == 1 || (p.code() == Packet.SUCCESS && (t == 2 || t == 7 || t == 13))) {
                refresh();
            }
        });
    }

}

