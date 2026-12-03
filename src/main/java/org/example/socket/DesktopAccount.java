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

abstract class DesktopAccount extends DesktopNavigation {
    /** [17 후원 내역] 이름이 일치하는 칸을 화면에서만 숨긴다. (모델에는 남아 있어 findColumn으로 값을 읽을 수 있음) */
    private static void hideColumns(JTable table, DefaultTableModel model, String... names) {
        for (String name : names) {
            int modelIndex = model.findColumn(name);
            if (modelIndex < 0) continue;
            int viewIndex = table.convertColumnIndexToView(modelIndex);
            if (viewIndex >= 0) table.removeColumn(table.getColumnModel().getColumn(viewIndex));
        }
    }
    DesktopAccount(int port) { super(port); }

    void openSupporterAddressDialog(Window owner, String[] profileData, Runnable onSaved) {
        if (!"SUPPORTER".equals(role)) {
            JOptionPane.showMessageDialog(owner, "서포터 계정에서만 주소지를 설정할 수 있습니다.");
            return;
        }

        String[] baseProfile = profileData != null ? profileData : new String[]{"", "", name, "SUPPORTER", "", ""};
        String currentName = baseProfile.length > 2 ? cleanCell(baseProfile[2]) : name;
        String currentPhone = baseProfile.length > 4 ? cleanCell(baseProfile[4]) : "";
        String currentBio = baseProfile.length > 5 ? cleanCell(baseProfile[5]) : "";

        JDialog addrDialog = new JDialog(owner, "배송지 설정 및 수정", Dialog.ModalityType.APPLICATION_MODAL);
        addrDialog.setSize(520, 360);
        addrDialog.setLocationRelativeTo(owner);

        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBorder(BorderFactory.createEmptyBorder(20, 22, 20, 22));

        JLabel header = new JLabel("서포터 배송지 설정");
        header.setFont(header.getFont().deriveFont(Font.BOLD, 19f));
        root.add(header, BorderLayout.NORTH);

        JTextField recipientField = new JTextField(baseProfile.length > 6 ? cleanCell(baseProfile[6]) : currentName);
        JTextField recipientPhoneField = new JTextField(baseProfile.length > 7 ? cleanCell(baseProfile[7]) : currentPhone);
        JTextField postalCodeField = new JTextField(baseProfile.length > 8 ? cleanCell(baseProfile[8]) : "");
        JTextField baseAddressField = new JTextField(baseProfile.length > 9 ? cleanCell(baseProfile[9]) : "");
        JTextField detailAddressField = new JTextField(baseProfile.length > 10 ? cleanCell(baseProfile[10]) : "");

        String[] labels = {"수령인", "수령인 연락처", "우편번호 (5자리)", "기본 주소", "상세 주소 (선택)"};
        JTextField[] fieldsArr = {recipientField, recipientPhoneField, postalCodeField, baseAddressField, detailAddressField};

        JPanel grid = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 6, 6, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        for (int i = 0; i < labels.length; i++) {
            gbc.gridx = 0; gbc.gridy = i; gbc.weightx = 0;
            JLabel l = new JLabel(labels[i]);
            l.setPreferredSize(new Dimension(145, 28));
            grid.add(l, gbc);

            gbc.gridx = 1; gbc.gridy = i; gbc.weightx = 1;
            fieldsArr[i].setPreferredSize(new Dimension(280, 32));
            grid.add(fieldsArr[i], gbc);
        }
        root.add(grid, BorderLayout.CENTER);

        JButton saveBtn = new FlatButton("저장");
        JButton cancelBtn = new FlatButton("취소");
        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        btnPanel.add(cancelBtn);
        btnPanel.add(saveBtn);
        root.add(btnPanel, BorderLayout.SOUTH);

        cancelBtn.addActionListener(e -> addrDialog.dispose());
        saveBtn.addActionListener(e -> {
            if (busy) {
                JOptionPane.showMessageDialog(addrDialog, "다른 요청을 처리 중입니다. 잠시 후 다시 시도하세요.");
                return;
            }
            String r = recipientField.getText().strip();
            String p = recipientPhoneField.getText().strip();
            String z = postalCodeField.getText().strip();
            String a1 = baseAddressField.getText().strip();
            String a2 = detailAddressField.getText().strip();

            if (r.isEmpty() || p.isEmpty() || z.isEmpty() || a1.isEmpty()) {
                JOptionPane.showMessageDialog(addrDialog, "수령인, 수령인 연락처, 우편번호, 기본 주소를 모두 입력하세요.");
                return;
            }
            if (!z.matches("[0-9]{5}")) {
                JOptionPane.showMessageDialog(addrDialog, "우편번호는 숫자 5자리로 입력하세요.");
                return;
            }

            String[] payload = new String[]{
                    currentName, currentPhone, currentBio, "", "", "", r, p, z, a1, a2
            };
            for (String v : payload) {
                if (v.contains("\t") || v.contains("\n") || v.contains("\r")) {
                    JOptionPane.showMessageDialog(addrDialog, "입력값에 탭이나 줄바꿈을 사용할 수 없습니다.");
                    return;
                }
            }

            saveBtn.setEnabled(false);
            request(19, String.join("\t", payload), res -> {
                saveBtn.setEnabled(true);
                if (res.code() == Packet.SUCCESS) {
                    JOptionPane.showMessageDialog(addrDialog, "주소지가 저장되었습니다.", "저장 완료", JOptionPane.INFORMATION_MESSAGE);
                    addrDialog.dispose();
                    if (onSaved != null) onSaved.run();
                } else {
                    JOptionPane.showMessageDialog(addrDialog, res.body(), "저장 실패", JOptionPane.WARNING_MESSAGE);
                }
            });
        });

        addrDialog.setContentPane(root);
        addrDialog.setVisible(true);
    }

    void openMyPageDialog() {
        if (role.isEmpty()) {
            JOptionPane.showMessageDialog(this, "로그인 후 이용할 수 있습니다.", "마이페이지", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        JDialog dialog = new JDialog(this, "마이페이지", Dialog.ModalityType.MODELESS);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.setSize(1020, 700);
        dialog.setMinimumSize(new Dimension(840, 580));
        dialog.setLocationRelativeTo(this);

        JPanel root = new JPanel(new BorderLayout(16, 16));
        root.setBorder(BorderFactory.createEmptyBorder(22, 24, 22, 24));
        dialog.setContentPane(root);

        JPanel header = new JPanel(new BorderLayout());
        JPanel headingBox = new JPanel();
        headingBox.setLayout(new BoxLayout(headingBox, BoxLayout.Y_AXIS));
        JLabel title = new JLabel("마이페이지");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 26f));
        JLabel subtitle = new JLabel(name + "님 (" + roleName(role) + "), 회원 정보를 확인하고 관리할 수 있습니다.");
        subtitle.setForeground(new Color(105, 105, 105));
        JLabel headerIdBadge = new JLabel("아이디: 확인 중...");
        headerIdBadge.setForeground(ACCENT);
        headerIdBadge.setFont(headerIdBadge.getFont().deriveFont(Font.BOLD, 13f));
        headingBox.add(title);
        headingBox.add(Box.createVerticalStrut(4));
        headingBox.add(headerIdBadge);
        headingBox.add(Box.createVerticalStrut(4));
        headingBox.add(subtitle);
        header.add(headingBox, BorderLayout.WEST);
        JButton exit = new FlatButton("나가기");
        exit.addActionListener(e -> dialog.dispose());
        header.add(exit, BorderLayout.EAST);
        root.add(header, BorderLayout.NORTH);

        CardLayout infoCards = new CardLayout();
        JPanel infoPanel = new JPanel(infoCards);

        boolean supporterPage = "SUPPORTER".equals(role);
        String[] infoLabels = supporterPage
                ? new String[]{"아이디", "이름", "역할", "전화번호", "자기소개", "배송지"}
                : new String[]{"아이디", "이름", "역할", "전화번호", "자기소개"};
        JLabel[] infoValues = new JLabel[infoLabels.length];
        JPanel infoView = new JPanel(new BorderLayout(10, 10));
        infoView.setBorder(BorderFactory.createEmptyBorder(6, 12, 12, 12));
        infoView.add(myPageSectionTitle("내 정보 (개인정보)"), BorderLayout.NORTH);
        JPanel infoGrid = new JPanel(new GridBagLayout());
        GridBagConstraints ig = new GridBagConstraints();
        ig.insets = new Insets(8, 8, 8, 8);
        ig.anchor = GridBagConstraints.WEST;
        ig.fill = GridBagConstraints.HORIZONTAL;
        for (int i = 0; i < infoLabels.length; i++) {
            ig.gridx = 0; ig.gridy = i; ig.weightx = 0;
            JLabel label = new JLabel(infoLabels[i]);
            label.setForeground(new Color(105, 105, 105));
            label.setPreferredSize(new Dimension(145, 32));
            infoGrid.add(label, ig);
            ig.gridx = 1; ig.weightx = 1;
            infoValues[i] = new JLabel("-");
            infoValues[i].setFont(infoValues[i].getFont().deriveFont(
                    i == 0 ? Font.BOLD : Font.PLAIN, 15f));
            infoGrid.add(infoValues[i], ig);
        }
        ig.gridx = 0; ig.gridy = infoLabels.length; ig.gridwidth = 2; ig.weighty = 1;
        infoGrid.add(Box.createGlue(), ig);
        infoView.add(ModernUi.scroll(infoGrid), BorderLayout.CENTER);
        JLabel infoStatus = new JLabel(" ");
        JButton editInfo = new FlatButton("개인 정보 수정");
        editInfo.setPreferredSize(new Dimension(150, 40));
        editInfo.setEnabled(false);
        JPanel infoBottom = new JPanel(new BorderLayout(8, 8));
        infoBottom.add(infoStatus, BorderLayout.CENTER);
        infoBottom.add(editInfo, BorderLayout.EAST);
        infoView.add(infoBottom, BorderLayout.SOUTH);

        JPanel editView = new JPanel(new BorderLayout(10, 10));
        editView.setBorder(BorderFactory.createEmptyBorder(6, 12, 12, 12));
        editView.add(myPageSectionTitle("개인 정보 수정"), BorderLayout.NORTH);
        JPanel profileForm = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(8, 8, 8, 8);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 0;
        JTextField userId = new JTextField(); userId.setEditable(false);
        JTextField userName = new JTextField();
        JTextField phone = new JTextField();
        JTextField bio = new JTextField();
        JPasswordField currentPw = new JPasswordField();
        JPasswordField newPw = new JPasswordField();
        JPasswordField confirmPw = new JPasswordField();
        JTextField recipient = new JTextField();
        JTextField recipientPhone = new JTextField();
        JTextField postalCode = new JTextField();
        JTextField baseAddress = new JTextField();
        JTextField detailAddress = new JTextField();
        JComponent[] inputs = supporterPage
                ? new JComponent[]{userId, userName, phone, bio, recipient, recipientPhone, postalCode, baseAddress, detailAddress, currentPw, newPw, confirmPw}
                : new JComponent[]{userId, userName, phone, bio, currentPw, newPw, confirmPw};
        String[] labels = supporterPage
                ? new String[]{"아이디", "이름", "전화번호", "자기소개", "배송지 수령인", "수령인 연락처", "우편번호 (5자리)", "기본 주소", "상세 주소 (선택)", "현재 비밀번호", "새 비밀번호", "새 비밀번호 확인"}
                : new String[]{"아이디", "이름", "전화번호", "자기소개", "현재 비밀번호", "새 비밀번호", "새 비밀번호 확인"};
        for (int i = 0; i < labels.length; i++) {
            gbc.gridx = 0; gbc.gridy = i; gbc.weightx = 0;
            JLabel label = new JLabel(labels[i]);
            label.setPreferredSize(new Dimension(145, 32));
            profileForm.add(label, gbc);
            gbc.gridx = 1; gbc.weightx = 1;
            inputs[i].setPreferredSize(new Dimension(300, 36));
            profileForm.add(inputs[i], gbc);
        }
        editView.add(ModernUi.scroll(profileForm), BorderLayout.CENTER);
        JLabel passwordHint = new JLabel("비밀번호를 변경하지 않으려면 비밀번호 입력란을 비워 두세요.");
        passwordHint.setForeground(new Color(110, 110, 110));
        JButton cancelEdit = new FlatButton("취소");
        cancelEdit.setPreferredSize(new Dimension(100, 40));
        JButton confirmEdit = new FlatButton("확인");
        confirmEdit.setPreferredSize(new Dimension(100, 40));
        JPanel editButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        editButtons.add(cancelEdit);
        editButtons.add(confirmEdit);
        JPanel editBottom = new JPanel(new BorderLayout(8, 8));
        editBottom.add(passwordHint, BorderLayout.CENTER);
        editBottom.add(editButtons, BorderLayout.EAST);
        editView.add(editBottom, BorderLayout.SOUTH);

        infoPanel.add(infoView, "view");
        infoPanel.add(editView, "edit");

        String[][] profile = {null};
        Runnable clearPasswords = () -> { currentPw.setText(""); newPw.setText(""); confirmPw.setText(""); };
        Runnable loadInfo = () -> {
            infoStatus.setText("회원 정보를 불러오는 중입니다...");
            whenIdle(() -> request(15, "", result -> {
                if (result.code() != Packet.SUCCESS) {
                    infoStatus.setText("회원정보 조회 실패: " + result.body());
                    return;
                }
                String[] lines = result.body().split("\n", -1);
                String[] data = lines.length >= 2 ? lines[1].split("\t", -1) : new String[0];
                if (data.length < 6) {
                    infoStatus.setText("회원정보를 찾을 수 없습니다.");
                    return;
                }
                for (int i = 0; i < data.length; i++) data[i] = unescapeCell(data[i]);
                if (data[5].equals("null")) data[5] = "";
                profile[0] = data;
                headerIdBadge.setText("아이디: " + data[1]);
                infoValues[0].setText(data[1]);
                infoValues[1].setText(data[2]);
                infoValues[2].setText(roleName(data[3]));
                infoValues[3].setText(data[4]);
                infoValues[4].setText(data[5].isEmpty() ? "-" : data[5]);
                if (supporterPage) {
                    String summary = formatAddressSummary(data);
                    infoValues[5].setText(!summary.isEmpty()
                            ? summary
                            : "미등록 (후원하려면 [개인 정보 수정]에서 등록하세요)");
                }
                infoStatus.setText(" ");
                editInfo.setEnabled(true);
            }), () -> infoStatus.setText("다른 요청을 처리 중입니다. 잠시 후 [내 정보]를 다시 눌러 주세요."));
        };

        editInfo.addActionListener(e -> {
            String[] data = profile[0];
            if (data == null) return;
            userId.setText(data[1]);
            userName.setText(data[2]);
            phone.setText(data[4]);
            bio.setText(data[5]);
            JTextField[] addressFields = {recipient, recipientPhone, postalCode, baseAddress, detailAddress};
            for (int i = 0; i < addressFields.length; i++) {
                String v = data.length > 6 + i ? data[6 + i] : "";
                addressFields[i].setText(v.equals("null") ? "" : v);
            }
            clearPasswords.run();
            infoCards.show(infoPanel, "edit");
        });
        cancelEdit.addActionListener(e -> {
            clearPasswords.run();
            infoCards.show(infoPanel, "view");
        });
        confirmEdit.addActionListener(e -> {
            if (busy) {
                JOptionPane.showMessageDialog(dialog, "다른 요청을 처리 중입니다. 잠시 후 다시 눌러 주세요.");
                return;
            }
            String current = new String(currentPw.getPassword());
            String next = new String(newPw.getPassword());
            String confirm = new String(confirmPw.getPassword());
            if ((!current.isEmpty() || !next.isEmpty() || !confirm.isEmpty()) &&
                    (current.isBlank() || next.isBlank() || confirm.isBlank())) {
                JOptionPane.showMessageDialog(dialog, "비밀번호 변경 시 현재 비밀번호와 새 비밀번호, 확인을 모두 입력하세요.");
                return;
            }
            if (!next.isEmpty() && (next.length() < 8 || next.length() > 72)) {
                JOptionPane.showMessageDialog(dialog, "새 비밀번호는 8~72자로 입력하세요.");
                return;
            }
            if (!next.equals(confirm)) {
                JOptionPane.showMessageDialog(dialog, "새 비밀번호와 비밀번호 확인이 일치하지 않습니다.");
                return;
            }
            String[] vals = supporterPage
                    ? new String[]{userName.getText().strip(), phone.getText().strip(), bio.getText().strip(), current, next, confirm,
                    recipient.getText().strip(), recipientPhone.getText().strip(), postalCode.getText().strip(), baseAddress.getText().strip(), detailAddress.getText().strip()}
                    : new String[]{userName.getText().strip(), phone.getText().strip(), bio.getText().strip(), current, next, confirm};
            if (supporterPage) {
                boolean anyAddress = !(vals[6] + vals[7] + vals[8] + vals[9] + vals[10]).isEmpty();
                if (anyAddress && (vals[6].isEmpty() || vals[7].isEmpty() || vals[8].isEmpty() || vals[9].isEmpty())) {
                    JOptionPane.showMessageDialog(dialog, "배송지는 수령인, 수령인 연락처, 우편번호, 기본 주소를 모두 입력하세요. (상세 주소는 선택)");
                    return;
                }
                if (anyAddress && !vals[8].matches("[0-9]{5}")) {
                    JOptionPane.showMessageDialog(dialog, "우편번호는 숫자 5자리로 입력하세요.");
                    return;
                }
            }
            for (String v : vals) {
                if (v.contains("\t") || v.contains("\n") || v.contains("\r")) {
                    JOptionPane.showMessageDialog(dialog, "입력값에 탭이나 줄바꿈을 사용할 수 없습니다.");
                    return;
                }
            }
            request(19, String.join("\t", vals), result -> {
                if (result.code() == Packet.SUCCESS) {
                    name = vals[0];
                    account.setText(switch (role) {
                        case "MAKER" -> "메이커 · " + name;
                        case "SUPPORTER" -> "서포터 · " + name;
                        case "ADMIN" -> "관리자 · " + name;
                        default -> name;
                    });
                    subtitle.setText(name + "님 (" + roleName(role) + "), 회원 정보를 확인하고 관리할 수 있습니다.");
                    clearPasswords.run();
                    infoCards.show(infoPanel, "view");
                    JOptionPane.showMessageDialog(dialog, "개인정보가 수정되었습니다.", "저장 완료", JOptionPane.INFORMATION_MESSAGE);
                    loadInfo.run();
                } else {
                    JOptionPane.showMessageDialog(dialog, result.body(), "수정 실패", JOptionPane.ERROR_MESSAGE);
                }
            });
        });

        JPanel usagePanel = new JPanel(new BorderLayout(10, 10));
        usagePanel.setBorder(BorderFactory.createEmptyBorder(6, 12, 12, 12));

        JPanel usageTop = new JPanel(new BorderLayout(8, 0));
        usageTop.add(myPageSectionTitle("이용내역"), BorderLayout.WEST);
        JComboBox<String> usageFilter = new JComboBox<>(new String[]{"전체 이용내역", "후원 내역", "좋아요 내역"});
        JButton usageRefresh = new FlatButton("새로고침");
        JPanel usageFilterBox = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        usageFilterBox.add(usageFilter);
        usageFilterBox.add(usageRefresh);
        usageTop.add(usageFilterBox, BorderLayout.EAST);
        usagePanel.add(usageTop, BorderLayout.NORTH);

        DefaultTableModel usageModel = new DefaultTableModel(
                new Object[]{"구분", "프로젝트명", "세부 내용", "금액/상태", "일시/비고", "PROJECT_ID", "FUNDING_ID", "REVIEW_ALLOWED", "FUNDING_STATE", "MY_RATING", "MY_REVIEW"}, 0
        ) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        };
        JTable usageTable = myPageTable(usageModel);
        usageTable.removeColumn(usageTable.getColumnModel().getColumn(10));
        usageTable.removeColumn(usageTable.getColumnModel().getColumn(9));
        usageTable.removeColumn(usageTable.getColumnModel().getColumn(8)); // [#10] FUNDING_STATE (숨김)
        usageTable.removeColumn(usageTable.getColumnModel().getColumn(7));
        usageTable.removeColumn(usageTable.getColumnModel().getColumn(6));
        usageTable.removeColumn(usageTable.getColumnModel().getColumn(5));
        int[] usageWidths = {105, 250, 190, 145, 150};
        for (int i = 0; i < usageWidths.length; i++) {
            usageTable.getColumnModel().getColumn(i).setPreferredWidth(usageWidths[i]);
        }
        TableRowSorter<DefaultTableModel> usageSorter = new TableRowSorter<>(usageModel);
        usageTable.setRowSorter(usageSorter);

        ActionListener applyUsageFilter = e -> {
            String picked = String.valueOf(usageFilter.getSelectedItem());
            if ("전체 이용내역".equals(picked)) {
                usageSorter.setRowFilter(null);
            } else if ("후원 내역".equals(picked)) {
                usageSorter.setRowFilter(RowFilter.regexFilter("^후원$", 0));
            } else {
                usageSorter.setRowFilter(RowFilter.regexFilter("^좋아요$", 0));
            }
        };
        usageFilter.addActionListener(applyUsageFilter);

        usagePanel.add(ModernUi.scroll(usageTable), BorderLayout.CENTER);

        JLabel usageStatus = new JLabel(" ");
        JButton usageOpenProject = new FlatButton("프로젝트 상세");
        JButton usageCancelAction = new FlatButton("선택 취소");
        JButton usageReviewAction = new FlatButton("리뷰 작성");
        usageOpenProject.setEnabled(false);
        usageCancelAction.setEnabled(false);
        usageReviewAction.setEnabled(false);

        Runnable syncUsageButtons = () -> {
            int viewRow = usageTable.getSelectedRow();
            if (viewRow < 0) {
                usageOpenProject.setEnabled(false);
                usageCancelAction.setEnabled(false);
                usageReviewAction.setEnabled(false);
                return;
            }
            int modelRow = usageTable.convertRowIndexToModel(viewRow);
            String kind = String.valueOf(usageModel.getValueAt(modelRow, 0));
            String projectId = String.valueOf(usageModel.getValueAt(modelRow, 5));
            String fundingId = String.valueOf(usageModel.getValueAt(modelRow, 6));
            String amountOrState = String.valueOf(usageModel.getValueAt(modelRow, 3));

            usageOpenProject.setEnabled(!projectId.isBlank());
            if ("후원".equals(kind)) {
                usageCancelAction.setText("후원 취소");
                String fundingState = String.valueOf(usageModel.getValueAt(modelRow, 8));
                // [#10] 진행 중인 프로젝트의 후원만 취소 가능 (펀딩상태를 모르는 예전 서버 응답이면 기존처럼)
                usageCancelAction.setEnabled(!fundingId.isBlank() && amountOrState.contains("후원완료")
                        && (fundingState.isBlank() || "null".equals(fundingState) || "진행중".equals(fundingState)));
                usageReviewAction.setText(hasReview(usageModel.getValueAt(modelRow,9)) ? "리뷰 수정하기" : "리뷰 작성하기");
                usageReviewAction.setEnabled(!projectId.isBlank() && "1".equals(String.valueOf(usageModel.getValueAt(modelRow, 7))));
            } else if ("좋아요".equals(kind)) {
                usageCancelAction.setText("좋아요 취소");
                usageCancelAction.setEnabled(!projectId.isBlank());
                usageReviewAction.setEnabled(false);
            } else {
                usageCancelAction.setEnabled(false);
                usageReviewAction.setEnabled(false);
            }
        };
        usageTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) syncUsageButtons.run();
        });

        Runnable loadUsage = () -> {
            usageStatus.setText("이용내역을 불러오는 중입니다...");
            usageModel.setRowCount(0);
            syncUsageButtons.run();
            whenIdle(() -> request(10, "", historyRes -> {
                if (!dialog.isDisplayable()) return;
                if (historyRes.code() == Packet.SUCCESS && historyRes.body() != null && !historyRes.body().isBlank()
                        && !historyRes.body().startsWith("후원 내역은 후원자 계정")) {
                    String[] rows = historyRes.body().split("\n", -1);
                    for (int i = 1; i < rows.length; i++) {
                        if (rows[i].isBlank()) continue;
                        String[] cells = rows[i].split("\t", -1);
                        for (int c = 0; c < cells.length; c++) cells[c] = unescapeCell(cells[c]);
                        String projName = cells.length > 0 ? cells[0] : "-";
                        String rewardName = cells.length > 1 ? cells[1] : "-";
                        String qty = cells.length > 2 ? cells[2] + "개" : "";
                        String amt = cells.length > 3 ? formatMoney(cells[3]) + "원" : "";
                        String date = cells.length > 4 ? cells[4] : "";
                        String st = cells.length > 5 ? cells[5] : "";
                        String projId = cells.length > 6 ? cells[6] : "";
                        String fundId = cells.length > 7 ? cells[7] : "";
                        usageModel.addRow(new Object[]{
                                "후원",
                                projName,
                                rewardName + (qty.isEmpty() ? "" : " (" + qty + ")"),
                                amt + (st.isEmpty() ? "" : " · " + st),
                                date,
                                projId,
                                fundId, cells.length > 8 ? cells[8] : "0",
                                cells.length > 9 ? cells[9] : "", cells.length > 12 ? cells[12] : "", cells.length > 13 ? cells[13] : "" // [#10] 펀딩상태 (진행중 / 마감…)
                        });
                    }
                }

                request(20, "", likeRes -> {
                    if (!dialog.isDisplayable()) return;
                    if (likeRes.code() == Packet.SUCCESS && likeRes.body() != null && !likeRes.body().isBlank()) {
                        String[] rows = likeRes.body().split("\n", -1);
                        for (int i = 1; i < rows.length; i++) {
                            if (rows[i].isBlank()) continue;
                            String[] cells = rows[i].split("\t", -1);
                            if (cells.length < 6) continue;
                            for (int c = 0; c < cells.length; c++) cells[c] = unescapeCell(cells[c]);
                            usageModel.addRow(new Object[]{
                                    "좋아요",
                                    cells[0],
                                    cells[1] + " · " + cells[2],
                                    cells[3].isEmpty() ? "-" : cells[3] + "%",
                                    cells[4],
                                    cells[5],
                                    "", "0"
                            });
                        }
                    }
                    applyUsageFilter.actionPerformed(null);
                    syncUsageButtons.run();
                    usageStatus.setText("총 " + usageTable.getRowCount() + "건의 이용내역");
                });
            }), () -> usageStatus.setText("다른 요청을 처리 중입니다. 잠시 후 다시 시도하세요."));
        };

        usageRefresh.addActionListener(e -> loadUsage.run());
        usageOpenProject.addActionListener(e -> {
            int viewRow = usageTable.getSelectedRow();
            if (viewRow < 0) return;
            int modelRow = usageTable.convertRowIndexToModel(viewRow);
            String projId = String.valueOf(usageModel.getValueAt(modelRow, 5));
            String projTitle = String.valueOf(usageModel.getValueAt(modelRow, 1));
            if (!projId.isBlank()) openProject(projId, projTitle, dialog);
        });
        usageReviewAction.addActionListener(e -> {
            int viewRow = usageTable.getSelectedRow();
            if (viewRow < 0) return;
            int modelRow = usageTable.convertRowIndexToModel(viewRow);
            String projId = String.valueOf(usageModel.getValueAt(modelRow, 5));
            if (!projId.isBlank()) openReviewDialog(dialog, projId, usageModel.getValueAt(modelRow,9), usageModel.getValueAt(modelRow,10), () -> loadUsage.run());
        });
        usageCancelAction.addActionListener(e -> {
            if (busy) {
                JOptionPane.showMessageDialog(dialog, "다른 요청 처리 중입니다. 잠시 후 다시 시도하세요.");
                return;
            }
            int viewRow = usageTable.getSelectedRow();
            if (viewRow < 0) return;
            int modelRow = usageTable.convertRowIndexToModel(viewRow);
            String kind = String.valueOf(usageModel.getValueAt(modelRow, 0));
            String projTitle = String.valueOf(usageModel.getValueAt(modelRow, 1));
            String projId = String.valueOf(usageModel.getValueAt(modelRow, 5));
            String fundId = String.valueOf(usageModel.getValueAt(modelRow, 6));

            if ("후원".equals(kind) && !fundId.isBlank()) {
                if (JOptionPane.showConfirmDialog(dialog, "「" + projTitle + "」 후원을 취소하시겠습니까?", "후원 취소",
                        JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
                request(22, fundId, res -> {
                    JOptionPane.showMessageDialog(dialog, res.body(), "후원 취소",
                            res.code() == Packet.SUCCESS ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE);
                    if (dialog.isDisplayable()) loadUsage.run();
                });
            } else if ("좋아요".equals(kind) && !projId.isBlank()) {
                if (JOptionPane.showConfirmDialog(dialog, "「" + projTitle + "」 좋아요를 취소할까요?", "좋아요 취소",
                        JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
                request(21, projId, res -> {
                    if (res.code() == Packet.SUCCESS) loadUsage.run();
                    else JOptionPane.showMessageDialog(dialog, res.body(), "좋아요 취소", JOptionPane.INFORMATION_MESSAGE);
                });
            }
        });

        JPanel usageActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        usageActions.add(usageOpenProject);
        usageActions.add(usageCancelAction);
        usageActions.add(usageReviewAction);
        JPanel usageBottom = new JPanel(new BorderLayout(8, 8));
        usageBottom.add(usageStatus, BorderLayout.CENTER);
        usageBottom.add(usageActions, BorderLayout.EAST);
        usagePanel.add(usageBottom, BorderLayout.SOUTH);

        JPanel historyPanel = new JPanel(new BorderLayout(10, 10));
        historyPanel.setBorder(BorderFactory.createEmptyBorder(6, 12, 12, 12));
        historyPanel.add(myPageSectionTitle("내가 후원한 프로젝트"), BorderLayout.NORTH);
        DefaultTableModel historyModel = new DefaultTableModel(new Object[]{"후원 내역"}, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        };
        JTable historyTable = myPageTable(historyModel);
        historyPanel.add(ModernUi.scroll(historyTable), BorderLayout.CENTER);
        Runnable[] historyReload = {()->{}};
        JButton writeReview = new FlatButton("선택한 프로젝트 리뷰 작성");
        writeReview.setEnabled(false);
        historyTable.getSelectionModel().addListSelectionListener(e ->
        {
            int row = historyTable.getSelectedRow();
            int col = historyModel.findColumn("review_allowed");
            int rc = historyModel.findColumn("my_rating");
            writeReview.setText(row >= 0 && rc >= 0 && hasReview(historyModel.getValueAt(historyTable.convertRowIndexToModel(row),rc)) ? "리뷰 수정하기" : "리뷰 작성하기");
            writeReview.setEnabled(!e.getValueIsAdjusting() && row >= 0 && col >= 0 && "1".equals(String.valueOf(historyModel.getValueAt(historyTable.convertRowIndexToModel(row), col))));
        });
        writeReview.addActionListener(e -> {
            int selectedViewRow = historyTable.getSelectedRow();
            if (selectedViewRow < 0) return;
            int selectedModelRow = historyTable.convertRowIndexToModel(selectedViewRow);
            int idColumn = historyModel.findColumn("project_id");
            if (idColumn < 0) return;
            String projectId = String.valueOf(historyModel.getValueAt(selectedModelRow, idColumn));
            openReviewDialog(dialog, projectId, reviewCell(historyModel,selectedModelRow,"my_rating"), reviewCell(historyModel,selectedModelRow,"my_review"), () -> historyReload[0].run());
        });
        JPanel historyBottom = new JPanel(new BorderLayout(8, 8));
        JLabel historyStatus = new JLabel(" ");
        historyBottom.add(historyStatus, BorderLayout.CENTER);
        JButton cancelFunding = new FlatButton("후원 취소");
        cancelFunding.setEnabled(false);
        historyTable.getSelectionModel().addListSelectionListener(e -> {
            int row = historyTable.getSelectedRow();
            int stateCol = historyModel.findColumn("펀딩상태");
            // [#10] 취소는 진행 중인 프로젝트의 후원만 가능하므로, 마감된 후원은 버튼을 끈다. (펀딩상태 칸이 없는 예전 서버면 기존처럼)
            cancelFunding.setEnabled(row >= 0 && historyModel.findColumn("funding_id") >= 0
                    && "후원완료".equals(String.valueOf(historyModel.getValueAt(historyTable.convertRowIndexToModel(row), 5)))
                    && (stateCol < 0 || "진행중".equals(String.valueOf(historyModel.getValueAt(historyTable.convertRowIndexToModel(row), stateCol)))));
        });
        JPanel historyActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        historyActions.add(cancelFunding);
        historyActions.add(writeReview);
        historyBottom.add(historyActions, BorderLayout.EAST);
        historyPanel.add(historyBottom, BorderLayout.SOUTH);

        Runnable loadHistory = () -> {
            historyStatus.setText("후원 내역을 불러오는 중입니다...");
            whenIdle(() -> request(10, "", history -> {
                historyModel.setRowCount(0);
                writeReview.setEnabled(false);
                cancelFunding.setEnabled(false);
                if (history.code() != Packet.SUCCESS) {
                    historyStatus.setText("후원 내역 조회 실패: " + history.body());
                    return;
                }
                String body = history.body();
                if (body == null || body.isBlank() || body.startsWith("후원 내역은 후원자 계정")) {
                    historyStatus.setText(body == null || body.isBlank() ? "후원 내역이 없습니다." : body);
                    return;
                }
                String[] rows = body.split("\n", -1);
                historyModel.setColumnIdentifiers(rows[0].split("\t", -1));
                for (int i = 1; i < rows.length; i++) {
                    if (rows[i].isBlank()) continue;
                    String[] cells = rows[i].split("\t", -1);
                    for (int c = 0; c < cells.length; c++) cells[c] = unescapeCell(cells[c]);
                    if (cells.length > 3) {
                        try {
                            java.math.BigDecimal amount = new java.math.BigDecimal(cells[3]);
                            cells[3] = String.format(Locale.KOREA, "%,.0f원", amount);
                        } catch (NumberFormatException ignored) { }
                    }
                    historyModel.addRow(cells);
                }
                // [17 후원 내역] 숨길 칸을 칸 개수가 아니라 이름으로 찾는다. (서버가 칸을 뒤에 추가해도 안 깨짐)
                hideColumns(historyTable, historyModel, "project_id", "funding_id", "review_allowed", "reward_id", "my_rating", "my_review");
                int[] widths = {240, 180, 75, 120, 160, 85, 100, 90};
                for (int i = 0; i < Math.min(widths.length, historyTable.getColumnModel().getColumnCount()); i++)
                    historyTable.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
                historyStatus.setText(historyModel.getRowCount() == 0 ? "후원 내역이 없습니다." : "총 " + historyModel.getRowCount() + "건의 후원 내역");
            }), () -> historyStatus.setText("다른 요청을 처리 중입니다. 잠시 후 [내 후원 내역]을 다시 눌러 주세요."));
        };

        historyReload[0] = loadHistory;
        cancelFunding.addActionListener(e -> {
            if (busy) {
                JOptionPane.showMessageDialog(dialog, "다른 요청 처리 중입니다. 잠시 후 다시 시도하세요.");
                return;
            }
            int row = historyTable.getSelectedRow();
            int idColumn = historyModel.findColumn("funding_id");
            if (row < 0 || idColumn < 0) return;
            String fundingId = String.valueOf(historyModel.getValueAt(historyTable.convertRowIndexToModel(row), idColumn));
            if (JOptionPane.showConfirmDialog(dialog, "선택한 후원을 취소하시겠습니까?", "후원 취소",
                    JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
            if (busy || !dialog.isDisplayable() || !"SUPPORTER".equals(role)) return;
            cancelFunding.setEnabled(false);
            request(22, fundingId, result -> {
                JOptionPane.showMessageDialog(dialog, result.body(), "후원 취소",
                        result.code() == Packet.SUCCESS ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE);
                if (dialog.isDisplayable()) loadHistory.run();
            });
        });

        JPanel likePanel = new JPanel(new BorderLayout(10, 10));
        likePanel.setBorder(BorderFactory.createEmptyBorder(6, 12, 12, 12));
        likePanel.add(myPageSectionTitle("♥ 좋아요한 프로젝트"), BorderLayout.NORTH);
        DefaultTableModel likeModel = new DefaultTableModel(new Object[]{"프로젝트명", "카테고리", "상태", "달성률", "좋아요 날짜", "ID"}, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        };
        JTable likeTable = myPageTable(likeModel);
        likeTable.removeColumn(likeTable.getColumnModel().getColumn(5));
        int[] likeWidths = {300, 140, 100, 110, 140};
        for (int i = 0; i < likeWidths.length; i++)
            likeTable.getColumnModel().getColumn(i).setPreferredWidth(likeWidths[i]);
        likePanel.add(ModernUi.scroll(likeTable), BorderLayout.CENTER);
        JLabel likeStatus = new JLabel(" ");
        JButton likeDetail = new FlatButton("상세 보기");
        JButton likeCancel = new FlatButton("♡ 좋아요 취소");
        likeDetail.setEnabled(false);
        likeCancel.setEnabled(false);
        likeTable.getSelectionModel().addListSelectionListener(e -> {
            boolean picked = likeTable.getSelectedRow() >= 0;
            likeDetail.setEnabled(picked);
            likeCancel.setEnabled(picked);
        });
        JPanel likeButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        likeButtons.add(likeDetail);
        likeButtons.add(likeCancel);
        JPanel likeBottom = new JPanel(new BorderLayout(8, 8));
        likeBottom.add(likeStatus, BorderLayout.CENTER);
        likeBottom.add(likeButtons, BorderLayout.EAST);
        likePanel.add(likeBottom, BorderLayout.SOUTH);

        Runnable loadLikes = () -> {
            likeStatus.setText("좋아요한 프로젝트를 불러오는 중입니다...");
            whenIdle(() -> request(20, "", result -> {
                likeModel.setRowCount(0);
                if (result.code() != Packet.SUCCESS) {
                    likeStatus.setText("좋아요 목록 조회 실패: " + result.body());
                    return;
                }
                String[] rows = result.body().split("\n", -1);
                for (int i = 1; i < rows.length; i++) {
                    if (rows[i].isBlank()) continue;
                    String[] cells = rows[i].split("\t", -1);
                    if (cells.length < 6) continue;
                    for (int c = 0; c < cells.length; c++) cells[c] = unescapeCell(cells[c]);
                    if (!cells[3].isEmpty()) cells[3] = cells[3] + "%";
                    likeModel.addRow(new Object[]{cells[0], cells[1], cells[2], cells[3], cells[4], cells[5]});
                }
                likeStatus.setText(likeModel.getRowCount() == 0 ? "좋아요한 프로젝트가 없습니다." : "총 " + likeModel.getRowCount() + "개의 좋아요한 프로젝트");
            }), () -> likeStatus.setText("다른 요청을 처리 중입니다. 잠시 후 [좋아요한 프로젝트]를 다시 눌러 주세요."));
        };

        java.util.function.Supplier<String[]> selectedLike = () -> {
            int viewRow = likeTable.getSelectedRow();
            if (viewRow < 0) return null;
            int modelRow = likeTable.convertRowIndexToModel(viewRow);
            return new String[]{String.valueOf(likeModel.getValueAt(modelRow, 5)), String.valueOf(likeModel.getValueAt(modelRow, 0))};
        };
        Runnable openLikedProject = () -> {
            String[] picked = selectedLike.get();
            if (picked == null) return;
            if (busy) { likeStatus.setText("다른 요청을 처리 중입니다. 잠시 후 다시 눌러 주세요."); return; }
            openProject(picked[0], picked[1], dialog);
        };
        likeDetail.addActionListener(e -> openLikedProject.run());
        likeTable.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2) openLikedProject.run();
            }
        });
        likeCancel.addActionListener(e -> {
            String[] picked = selectedLike.get();
            if (picked == null) return;
            int answer = JOptionPane.showConfirmDialog(dialog, "「" + picked[1] + "」 좋아요를 취소할까요?", "좋아요 취소", JOptionPane.YES_NO_OPTION);
            if (answer != JOptionPane.YES_OPTION) return;
            if (busy) { likeStatus.setText("다른 요청을 처리 중입니다. 잠시 후 다시 눌러 주세요."); return; }
            request(21, picked[0], result -> {
                if (result.code() == Packet.SUCCESS) loadLikes.run();
                else JOptionPane.showMessageDialog(dialog, result.body(), "좋아요 취소", JOptionPane.INFORMATION_MESSAGE);
            });
        });

        List<MyPageMenu> menus = new ArrayList<>();
        menus.add(new MyPageMenu("내 정보", infoPanel, () -> { infoCards.show(infoPanel, "view"); clearPasswords.run(); loadInfo.run(); }));
        if (role.equals("SUPPORTER")) {
            menus.add(new MyPageMenu("이용내역", usagePanel, loadUsage));
            menus.add(new MyPageMenu("내 후원 내역", historyPanel, loadHistory));
            menus.add(new MyPageMenu("좋아요한 프로젝트", likePanel, loadLikes));
        }

        CardLayout contentCards = new CardLayout();
        JPanel content = new JPanel(contentCards);
        content.setBorder(BorderFactory.createLineBorder(new Color(215, 215, 215)));
        JPanel side = new JPanel();
        side.setLayout(new BoxLayout(side, BoxLayout.Y_AXIS));
        ButtonGroup sideGroup = new ButtonGroup();
        List<JToggleButton> sideButtons = new ArrayList<>();
        for (MyPageMenu menu : menus) {
            content.add(menu.view(), menu.title());
            JToggleButton button = new FlatToggle(menu.title());
            button.setFont(button.getFont().deriveFont(Font.PLAIN, 15f));
            button.setFocusPainted(false);
            button.setAlignmentX(Component.LEFT_ALIGNMENT);
            button.setPreferredSize(new Dimension(170, 48));
            button.setMaximumSize(new Dimension(170, 48));
            button.addActionListener(e -> {
                contentCards.show(content, menu.title());
                menu.onShow().run();
            });
            sideGroup.add(button);
            sideButtons.add(button);
            side.add(button);
            side.add(Box.createVerticalStrut(10));
        }
        JPanel sideWrap = new JPanel(new BorderLayout());
        sideWrap.add(side, BorderLayout.NORTH);

        JPanel body = new JPanel(new BorderLayout(16, 0));
        body.add(sideWrap, BorderLayout.WEST);
        body.add(content, BorderLayout.CENTER);
        root.add(body, BorderLayout.CENTER);

        dialog.setVisible(true);

        sideButtons.get(0).setSelected(true);
        contentCards.show(content, menus.get(0).title());
        menus.get(0).onShow().run();
    }

    void whenIdle(Runnable action, Runnable gaveUp) {
        whenIdle(action, gaveUp, 25);
    }

    void whenIdle(Runnable action, Runnable gaveUp, int triesLeft) {
        if (!busy) { action.run(); return; }
        if (triesLeft <= 0) { gaveUp.run(); return; }
        Timer retry = new Timer(200, e -> whenIdle(action, gaveUp, triesLeft - 1));
        retry.setRepeats(false);
        retry.start();
    }

    JLabel myPageSectionTitle(String text) {
        JLabel label = new JLabel(text);
        label.setFont(label.getFont().deriveFont(Font.BOLD, 19f));
        return label;
    }

    JTable myPageTable(DefaultTableModel model) {
        JTable table = new JTable(model);
        table.setRowHeight(42);
        table.setFont(table.getFont().deriveFont(Font.PLAIN, 15f));
        table.getTableHeader().setFont(table.getTableHeader().getFont().deriveFont(Font.BOLD, 15f));
        table.getTableHeader().setReorderingAllowed(false);
        table.setAutoCreateRowSorter(true);
        table.setFillsViewportHeight(true);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setGridColor(new Color(229, 231, 235));
        table.setShowVerticalLines(false);
        table.setIntercellSpacing(new Dimension(0, 1));
        return table;
    }

    static boolean hasReview(Object rating) { return rating != null && rating.toString().matches("[1-5]"); }
    static Object reviewCell(DefaultTableModel model,int row,String key) { int c=model.findColumn(key); return c<0?null:model.getValueAt(row,c); }
    void openReviewDialog(JDialog owner, String projectId) { openReviewDialog(owner,projectId,null,null,()->{}); }
    void openReviewDialog(JDialog owner, String projectId, Object oldRating, Object oldContent, Runnable refreshReviews) {
        boolean editing=hasReview(oldRating);
        if (!"SUPPORTER".equals(role)) {
            JOptionPane.showMessageDialog(owner, "서포터 계정에서만 리뷰를 작성할 수 있습니다.");
            return;
        }
        JDialog reviewDialog = new JDialog(owner, editing ? "리뷰 수정하기" : "프로젝트 리뷰 작성", Dialog.ModalityType.APPLICATION_MODAL);
        reviewDialog.setSize(480, 330);
        reviewDialog.setLocationRelativeTo(owner);
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBorder(BorderFactory.createEmptyBorder(18, 18, 18, 18));
        JPanel top = new JPanel(new GridLayout(2, 2, 8, 8));
        top.add(new JLabel("프로젝트 번호"));
        top.add(new JLabel(projectId));
        top.add(new JLabel("별점"));
        JComboBox<Integer> rating = new JComboBox<>(new Integer[]{5, 4, 3, 2, 1});
        if(editing) rating.setSelectedItem(Integer.valueOf(oldRating.toString()));
        top.add(rating);
        JTextArea content = new JTextArea(6, 30);
        if(editing && oldContent!=null) content.setText(oldContent.toString());
        content.setLineWrap(true);
        content.setWrapStyleWord(true);
        JScrollPane contentScroll = ModernUi.scroll(content);
        contentScroll.setBorder(BorderFactory.createTitledBorder("리뷰 내용"));
        JButton save = new FlatButton(editing ? "수정 저장" : "리뷰 등록");
        JButton cancel = new FlatButton("취소");
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(cancel); buttons.add(save);
        cancel.addActionListener(e -> reviewDialog.dispose());
        save.addActionListener(e -> {
            String reviewText = content.getText().strip();
            if (reviewText.isEmpty()) {
                JOptionPane.showMessageDialog(reviewDialog, "리뷰 내용을 입력하세요.");
                return;
            }
            if (reviewText.contains("\t") || reviewText.contains("\n") || reviewText.contains("\r")) {
                reviewText = reviewText.replace("\r", " ").replace("\n", " ").replace("\t", " ");
            }
            save.setEnabled(false);
            request(6, projectId + "\t" + rating.getSelectedItem() + "\t" + reviewText, result -> {
                save.setEnabled(true);
                if (result.code() == Packet.SUCCESS) {
                    JOptionPane.showMessageDialog(reviewDialog, editing ? "리뷰가 수정되었습니다." : "리뷰가 등록되었습니다.");
                    reviewDialog.dispose();
                    SwingUtilities.invokeLater(refreshReviews);
                } else {
                    JOptionPane.showMessageDialog(reviewDialog, result.body(), "리뷰 등록 실패", JOptionPane.WARNING_MESSAGE);
                }
            });
        });
        panel.add(top, BorderLayout.NORTH);
        panel.add(contentScroll, BorderLayout.CENTER);
        panel.add(buttons, BorderLayout.SOUTH);
        reviewDialog.setContentPane(panel);
        reviewDialog.setVisible(true);
    }

}

