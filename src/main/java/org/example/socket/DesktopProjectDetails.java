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

abstract class DesktopProjectDetails extends DesktopAdminActions {
    // ▼▼▼ [2번 이미지 다운로드] 요구사항 변경(11/18): "등록된 이미지를 원본과 다른 로컬 디렉토리에 다운로드" ▼▼▼
    /**
     * 버튼을 누를 때마다 서버에서 대표 사진을 다시 받아(TYPE 18) 사용자가 고른 폴더에 저장한다.
     * 기본 폴더는 "내 홈/CrowdFunding-downloads"로, 서버 원본 폴더(project-images/)와 다르다.
     */
    void downloadProjectImage(JDialog dialog, String id, String titleText, JButton button) {
        if (busy) {
            JOptionPane.showMessageDialog(dialog, "다른 요청을 처리하는 중입니다. 잠시 후 다시 눌러 주세요.", "다운로드", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        button.setEnabled(false);
        request(18, id, res -> {
            if (!dialog.isDisplayable()) return;
            button.setEnabled(true);
            if (res.code() != Packet.SUCCESS) {
                JOptionPane.showMessageDialog(dialog, res.body(), "다운로드 실패", JOptionPane.WARNING_MESSAGE);
                return;
            }
            byte[] bytes;
            try {
                bytes = java.util.Base64.getDecoder().decode(res.body());
            } catch (IllegalArgumentException e) {
                JOptionPane.showMessageDialog(dialog, "서버가 보낸 사진 데이터가 올바르지 않습니다.", "다운로드 실패", JOptionPane.WARNING_MESSAGE);
                return;
            }
            String ext = imageExtension(bytes);
            if (ext == null) {
                JOptionPane.showMessageDialog(dialog, "JPG 또는 PNG 사진이 아닙니다.", "다운로드 실패", JOptionPane.WARNING_MESSAGE);
                return;
            }

            // 기본 저장 위치: 내 홈/CrowdFunding-downloads/project-<번호>_<프로젝트명>.<jpg|png>
            File dir = new File(System.getProperty("user.home"), "CrowdFunding-downloads");
            if (!dir.isDirectory() && !dir.mkdirs()) dir = new File(System.getProperty("user.home"));
            String safeTitle = titleText == null ? "" : titleText.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
            if (safeTitle.length() > 40) safeTitle = safeTitle.substring(0, 40).trim();
            String fileName = "project-" + id + (safeTitle.isEmpty() ? "" : "_" + safeTitle) + ext;

            JFileChooser chooser = new JFileChooser(dir);
            chooser.setDialogTitle("대표 사진 저장 위치 선택");
            chooser.setSelectedFile(new File(dir, fileName));
            chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter(ext.equals(".png") ? "PNG 사진" : "JPG 사진", ext.substring(1)));
            if (chooser.showSaveDialog(dialog) != JFileChooser.APPROVE_OPTION) return;

            File target = chooser.getSelectedFile();
            if (!target.getName().toLowerCase(Locale.ROOT).endsWith(ext)) target = new File(target.getParentFile(), target.getName() + ext);
            if (target.exists() && JOptionPane.showConfirmDialog(dialog, target.getName() + " 파일이 이미 있습니다. 덮어쓸까요?", "덮어쓰기 확인", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) return;
            try {
                java.nio.file.Files.write(target.toPath(), bytes);
            } catch (IOException | RuntimeException e) { // 잘못된 경로(InvalidPathException)·권한 문제도 여기서 안내한다.
                JOptionPane.showMessageDialog(dialog, "사진을 저장하지 못했습니다: " + e.getMessage(), "다운로드 실패", JOptionPane.WARNING_MESSAGE);
                return;
            }
            System.out.println("[DOWNLOAD] " + target.getAbsolutePath() + " (" + bytes.length + " bytes)");
            status.setText("대표 사진 저장 완료: " + target.getAbsolutePath());

            boolean canOpen = Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN);
            Object[] options = canOpen ? new Object[]{"폴더 열기", "확인"} : new Object[]{"확인"};
            int choice = JOptionPane.showOptionDialog(dialog,
                    "대표 사진을 저장했습니다.\n" + target.getAbsolutePath() + "\n크기: " + String.format("%,d", bytes.length) + " 바이트",
                    "다운로드 완료", JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE, null, options, options[options.length - 1]);
            if (canOpen && choice == 0) {
                try {
                    Desktop.getDesktop().open(target.getParentFile());
                } catch (IOException | RuntimeException e) {
                    JOptionPane.showMessageDialog(dialog, "폴더를 열지 못했습니다: " + target.getParentFile().getAbsolutePath(), "폴더 열기", JOptionPane.WARNING_MESSAGE);
                }
            }
        });
    }

    /** 앞 바이트로 형식을 판별한다. (서버 저장 검사와 같은 규칙: JPG FF D8 FF, PNG 89 50 4E 47 0D 0A 1A 0A) */
    static String imageExtension(byte[] b) {
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) return ".jpg";
        byte[] png = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        if (b.length >= 8 && java.util.Arrays.equals(java.util.Arrays.copyOf(b, 8), png)) return ".png";
        return null;
    }
    // ▲▲▲ [2번 이미지 다운로드] ▲▲▲

    DesktopProjectDetails(int port) { super(port); }
    String selected() {
        int viewRow = catalog.getSelectedRow();

        if (viewRow < 0) {
            status.setText("목록에서 프로젝트를 선택하세요.");
            return null;
        }

        int modelRow = catalog.convertRowIndexToModel(viewRow);
        return String.valueOf(catalogModel.getValueAt(modelRow, 0));
    }

    void openProject() {
        if (busy) return;

        int viewRow = catalog.getSelectedRow();
        String id = selected();
        if (id == null || viewRow < 0) return;

        int modelRow = catalog.convertRowIndexToModel(viewRow);
        String titleText = String.valueOf(catalogModel.getValueAt(modelRow, 2));
        openProject(id, titleText, null);
    }

    void openProject(String id, String titleText, Component failureOwner) {
        if (busy) return;

        request(3, id, p -> {
            if (p.code() != Packet.SUCCESS) {
                if (failureOwner == null) render(p, 3);
                else JOptionPane.showMessageDialog(failureOwner, p.body(), "프로젝트 상세", JOptionPane.INFORMATION_MESSAGE);
                return;
            }

            String[] blocks = p.body().split("\n\n", 2);
            String[] project = blocks[0].split("\n", 2);
            String[] data = project.length == 2 ? project[1].split("\t", -1) : new String[0];

            Color ink = INK;
            Color muted = new Color(119, 119, 119);
            Color line = LINE;
            Color soft = SURFACE;
            Color accent = ACCENT;

            Window owner = failureOwner instanceof Window w ? w : this;
            JDialog dialog = new JDialog(owner, "프로젝트 상세", Dialog.ModalityType.MODELESS);
            dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
            dialog.setSize(1120, 740);
            dialog.setMinimumSize(new Dimension(900, 620));
            dialog.setLocationRelativeTo(owner);

            java.util.Set<String> backedRewardIds = new java.util.HashSet<>();
            java.util.Set<String> backedProjectIds = new java.util.HashSet<>();
            List<Runnable> refreshFundButtons = new ArrayList<>();
            final Runnable[] reloadDetailRef = new Runnable[1];
            final String[][] currentProject = {data};

            final String[][] supporterProfile = {null};
            final boolean[] hasAddress = {false};

            JPanel root = new JPanel(new BorderLayout(28, 0));
            root.setBackground(Color.WHITE);
            root.setBorder(BorderFactory.createEmptyBorder(26, 28, 26, 28));

            JPanel left = new JPanel(new BorderLayout(0, 12));
            left.setBackground(Color.WHITE);
            left.setPreferredSize(new Dimension(450, 0));

            JLabel hero = new JLabel("대표 이미지를 불러오는 중", SwingConstants.CENTER);
            hero.setOpaque(true);
            hero.setBackground(soft);
            hero.setForeground(muted);
            hero.setBorder(BorderFactory.createLineBorder(line));
            hero.setPreferredSize(new Dimension(450, 450));
            left.add(hero, BorderLayout.CENTER);

            JLabel imageLabel = new JLabel("PROJECT IMAGE");
            imageLabel.setForeground(muted);
            imageLabel.setFont(imageLabel.getFont().deriveFont(Font.BOLD, 11f));
            left.add(imageLabel, BorderLayout.SOUTH);

            JPanel right = new JPanel(new BorderLayout(0, 18));
            right.setBackground(Color.WHITE);

            JPanel summary = new JPanel();
            summary.setBackground(Color.WHITE);
            summary.setLayout(new BoxLayout(summary, BoxLayout.Y_AXIS));

            JLabel eyebrow = new JLabel("PROJECT DETAIL");
            eyebrow.setForeground(accent);
            eyebrow.setFont(eyebrow.getFont().deriveFont(Font.BOLD, 12f));
            summary.add(eyebrow);
            summary.add(Box.createVerticalStrut(8));

            JLabel title = new JLabel("<html><div style='width:570px'>" + escapeHtml(titleText) + "</div></html>");
            title.setForeground(ink);
            title.setFont(title.getFont().deriveFont(Font.BOLD, 32f));
            summary.add(title);
            summary.add(Box.createVerticalStrut(12));

            boolean supporter = "SUPPORTER".equals(role);
            boolean likeStateAvailable = data.length > 10 && ("1".equals(data[10]) || "0".equals(data[10]));
            JButton likeButton = new FlatButton("♡ 좋아요");
            final boolean[] liked = {likeStateAvailable && "1".equals(data[10])};
            likeButton.setAlignmentX(Component.LEFT_ALIGNMENT);
            likeButton.setForeground(Color.BLACK);
            likeButton.setText(liked[0] ? "♥ 좋아요 취소" : "♡ 좋아요");
            likeButton.setEnabled(supporter && likeStateAvailable);

            final int[] likeCount = {0};
            if (data.length > 11) {
                try { likeCount[0] = Integer.parseInt(data[11].trim()); } catch (NumberFormatException ignored) {}
            }
            JLabel likeCountLabel = new JLabel("♥ " + likeCount[0] + "명");
            likeCountLabel.setForeground(new Color(65, 65, 65));
            likeCountLabel.setFont(likeCountLabel.getFont().deriveFont(Font.BOLD, 15f));
            likeCountLabel.setToolTipText("이 프로젝트가 받은 좋아요 수");

            JLabel ratingLabel = new JLabel("★ 리뷰 불러오는 중");
            ratingLabel.setForeground(new Color(232, 160, 0));
            ratingLabel.setFont(ratingLabel.getFont().deriveFont(Font.BOLD, 15f));

            Socket detailSession = connection.session();
            likeButton.addActionListener(likeEvent -> {
                likeButton.setEnabled(false);
                Timer timer = new Timer(100, null);
                timer.addActionListener(event -> {
                    if (!dialog.isDisplayable() || connection.session() != detailSession || !"SUPPORTER".equals(role)) {
                        timer.stop();
                        return;
                    }
                    if (busy) return;
                    timer.stop();
                    boolean cancel = liked[0];
                    request(cancel ? 21 : 5, id, result -> {
                        if (!dialog.isDisplayable()) return;
                        likeButton.setEnabled(true);
                        if (result.code() == Packet.SUCCESS) {
                            liked[0] = !cancel;
                            likeButton.setText(liked[0] ? "♥ 좋아요 취소" : "♡ 좋아요");
                            likeCount[0] = Math.max(0, likeCount[0] + (cancel ? -1 : 1));
                            likeCountLabel.setText("♥ " + likeCount[0] + "명");
                        } else {
                            JOptionPane.showMessageDialog(dialog, result.body(), "좋아요 처리", JOptionPane.INFORMATION_MESSAGE);
                        }
                    });
                });
                timer.start();
            });

            JPanel likeRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
            likeRow.setBackground(Color.WHITE);
            likeRow.setAlignmentX(Component.LEFT_ALIGNMENT);
            likeRow.add(likeButton);
            likeRow.add(Box.createHorizontalStrut(14));
            likeRow.add(likeCountLabel);
            likeRow.add(Box.createHorizontalStrut(18));
            likeRow.add(ratingLabel);
            likeRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, likeRow.getPreferredSize().height));
            summary.add(likeRow);
            summary.add(Box.createVerticalStrut(10));

            // [2번 이미지 다운로드] 대표 사진을 내 PC 폴더에 파일로 저장한다. 사진을 불러오면 켜진다. (아래 TYPE 18 처리)
            JButton downloadButton = new FlatButton("⤓ 대표 사진 다운로드");
            downloadButton.setForeground(Color.BLACK);
            downloadButton.setEnabled(false);
            downloadButton.setToolTipText("대표 사진을 불러오는 중입니다.");
            downloadButton.addActionListener(e -> downloadProjectImage(dialog, id, titleText, downloadButton));
            JPanel downloadRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
            downloadRow.setBackground(Color.WHITE);
            downloadRow.setAlignmentX(Component.LEFT_ALIGNMENT);
            downloadRow.add(downloadButton);
            downloadRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, downloadRow.getPreferredSize().height));
            summary.add(downloadRow);
            summary.add(Box.createVerticalStrut(16));

            JLabel[] fundingAmountRef = new JLabel[1];
            JProgressBar[] progressRef = new JProgressBar[1];
            JLabel[] percentLabelRef = new JLabel[1];
            JLabel[] successBadgeRef = new JLabel[1];

            if (data.length >= 8) {
                JPanel tags = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
                tags.setBackground(Color.WHITE);
                tags.setAlignmentX(Component.LEFT_ALIGNMENT);
                tags.add(infoChip(data[2], soft, ink));
                tags.add(infoChip(data[7], new Color(245, 245, 245), accent));
                summary.add(tags);
                summary.add(Box.createVerticalStrut(15));

                JPanel metrics = new JPanel(new GridLayout(1, 2, 10, 0));
                metrics.setBackground(Color.WHITE);
                metrics.setAlignmentX(Component.LEFT_ALIGNMENT);
                metrics.add(metricBox("목표 금액", formatMoney(data[4]) + "원", soft, ink, muted));
                metrics.add(metricBox("펀딩 기간", data[5] + " ~ " + data[6], soft, ink, muted));
                summary.add(metrics);
                summary.add(Box.createVerticalStrut(13));

                JPanel fundingBox = new JPanel();
                fundingBox.setBackground(Color.WHITE);
                fundingBox.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(line),
                        BorderFactory.createEmptyBorder(13, 15, 13, 15)
                ));
                fundingBox.setLayout(new BoxLayout(fundingBox, BoxLayout.Y_AXIS));

                JLabel fundingCaption = new JLabel("실시간 모금 현황");
                fundingCaption.setForeground(muted);
                fundingCaption.setFont(fundingCaption.getFont().deriveFont(Font.BOLD, 12f));
                fundingBox.add(fundingCaption);
                fundingBox.add(Box.createVerticalStrut(7));

                String pledged = data.length > 8 ? data[8] : "0";
                String achievement = data.length > 9 ? data[9] : "0";
                JLabel fundingAmount = new JLabel(formatMoney(pledged) + "원 모금");
                fundingAmount.setForeground(ink);
                fundingAmount.setFont(fundingAmount.getFont().deriveFont(Font.BOLD, 29f));
                fundingBox.add(fundingAmount);
                fundingBox.add(Box.createVerticalStrut(8));

                double pct = 0;
                try {
                    pct = Double.parseDouble(achievement);
                } catch (Exception ignored) {}
                pct = Math.max(0.0, pct);

                int scaled = (int) Math.round(pct * 10);
                JProgressBar progress = new JProgressBar(0, Math.max(1000, scaled));
                progress.setValue(scaled);
                progress.setStringPainted(false);
                progress.setForeground(accent);
                progress.setBackground(ModernUi.PALE_GRAY);
                progress.setBorderPainted(false);
                progress.setPreferredSize(new Dimension(600, 13));
                progress.setMaximumSize(new Dimension(Integer.MAX_VALUE, 13));
                fundingBox.add(progress);
                fundingBox.add(Box.createVerticalStrut(6));

                JPanel percentRow = new JPanel();
                percentRow.setOpaque(false);
                percentRow.setLayout(new BoxLayout(percentRow, BoxLayout.X_AXIS));
                percentRow.setAlignmentX(Component.LEFT_ALIGNMENT);

                JLabel percentLabel = new JLabel(String.format(Locale.KOREA, "목표 달성률 %.2f%%", pct));
                percentLabel.setForeground(accent);
                percentLabel.setFont(percentLabel.getFont().deriveFont(Font.BOLD, 15f));
                percentRow.add(percentLabel);

                JLabel successBadge = new JLabel("펀딩 성공!");
                successBadge.setForeground(new Color(22, 163, 74));
                successBadge.setFont(successBadge.getFont().deriveFont(Font.BOLD, 15f));
                successBadge.setVisible(pct >= 100.0);
                percentRow.add(Box.createHorizontalStrut(8));
                percentRow.add(successBadge);

                fundingAmountRef[0] = fundingAmount;
                progressRef[0] = progress;
                percentLabelRef[0] = percentLabel;
                successBadgeRef[0] = successBadge;

                fundingBox.add(percentRow);
                fundingBox.add(Box.createVerticalStrut(6));

                summary.add(fundingBox);
                summary.add(Box.createVerticalStrut(13));

                JTextArea description = new JTextArea(data[3].replace("\\n", "\n"));
                description.setEditable(false);
                description.setLineWrap(true);
                description.setWrapStyleWord(true);
                description.setFont(description.getFont().deriveFont(15f));
                description.setForeground(new Color(91, 91, 91));
                description.setBackground(Color.WHITE);
                description.setBorder(BorderFactory.createEmptyBorder(2, 0, 2, 0));
                description.setRows(3);
                description.setAlignmentX(Component.LEFT_ALIGNMENT);
                summary.add(description);
            }

            JPanel shippingBanner = new JPanel(new BorderLayout(10, 0));
            shippingBanner.setBackground(soft);
            shippingBanner.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(line),
                    BorderFactory.createEmptyBorder(10, 12, 10, 12)
            ));
            shippingBanner.setAlignmentX(Component.LEFT_ALIGNMENT);
            shippingBanner.setMaximumSize(new Dimension(Integer.MAX_VALUE, 64));
            shippingBanner.setVisible(supporter);

            JLabel shippingLabel = new JLabel(supporter ? "현재 주소지: 불러오는 중..." : "");
            shippingLabel.setForeground(ink);
            shippingLabel.setFont(shippingLabel.getFont().deriveFont(13f));

            JButton editAddressBtn = new FlatButton("주소지 설정/수정");
            shippingBanner.add(shippingLabel, BorderLayout.CENTER);
            shippingBanner.add(editAddressBtn, BorderLayout.EAST);

            Runnable refreshSupporterProfile = () -> {
                if (!supporter || !dialog.isDisplayable()) return;
                whenIdle(() -> request(15, "", profRes -> {
                    if (!dialog.isDisplayable()) return;
                    if (profRes.code() == Packet.SUCCESS) {
                        String[] lines = profRes.body().split("\n", -1);
                        if (lines.length >= 2) {
                            String[] prof = lines[1].split("\t", -1);
                            for (int i = 0; i < prof.length; i++) prof[i] = unescapeCell(prof[i]);
                            supporterProfile[0] = prof;
                            String addrSummary = formatAddressSummary(prof);
                            hasAddress[0] = !addrSummary.isEmpty();
                            shippingLabel.setText(hasAddress[0]
                                    ? "현재 주소지: " + addrSummary
                                    : "현재 주소지: 미등록 (후원 전 주소지를 설정하세요)");
                            shippingLabel.setForeground(hasAddress[0] ? ink : new Color(185, 74, 28));
                        }
                    }
                }), () -> {});
            };

            editAddressBtn.addActionListener(e -> openSupporterAddressDialog(dialog, supporterProfile[0], refreshSupporterProfile));

            JPanel rewards = new JPanel();
            rewards.setBackground(Color.WHITE);
            rewards.setLayout(new BoxLayout(rewards, BoxLayout.Y_AXIS));

            JPanel rewardHeader = new JPanel(new BorderLayout());
            rewardHeader.setBackground(Color.WHITE);
            JLabel rewardTitle = new JLabel("리워드 구성");
            rewardTitle.setForeground(ink);
            rewardTitle.setFont(rewardTitle.getFont().deriveFont(Font.BOLD, 21f));
            rewardHeader.add(rewardTitle, BorderLayout.WEST);

            ArrayList<String> rewardIds = new ArrayList<>();
            ArrayList<JLabel> rewardPhotos = new ArrayList<>();

            if (blocks.length == 2) {
                String[] lines = blocks[1].split("\n");
                for (int i = 1; i < lines.length; i++) {
                    String[] r = lines[i].split("\t", -1);
                    if (r.length >= 5) rewardIds.add(r[0]);
                }
            }

            JLabel rewardCount = new JLabel(rewardIds.size() + "개");
            rewardCount.setForeground(muted);
            rewardCount.setFont(rewardCount.getFont().deriveFont(12f));
            rewardHeader.add(rewardCount, BorderLayout.EAST);
            rewards.add(rewardHeader);
            rewards.add(Box.createVerticalStrut(10));
            if (supporter) {
                rewards.add(shippingBanner);
                rewards.add(Box.createVerticalStrut(12));
            }

            java.util.function.Consumer<String> rebuildRewardCards = rewardBlockText -> {
                rewards.removeAll();
                rewardIds.clear();
                rewardPhotos.clear();

                if (rewardBlockText != null && !rewardBlockText.isBlank()) {
                    String[] lines = rewardBlockText.split("\n");
                    for (int i = 1; i < lines.length; i++) {
                        String[] r = lines[i].split("\t", -1);
                        if (r.length >= 5) rewardIds.add(r[0]);
                    }
                }

                rewardCount.setText(rewardIds.size() + "개");
                rewards.add(rewardHeader);
                rewards.add(Box.createVerticalStrut(10));
                if (supporter) {
                    rewards.add(shippingBanner);
                    rewards.add(Box.createVerticalStrut(12));
                }

                if (rewardBlockText != null && !rewardBlockText.isBlank()) {
                    String[] lines = rewardBlockText.split("\n");
                    for (int i = 1; i < lines.length; i++) {
                        String[] r = lines[i].split("\t", -1);
                        if (r.length < 5) continue;

                        JPanel card = new JPanel(new BorderLayout(14, 0));
                        card.setBackground(Color.WHITE);
                        card.setBorder(BorderFactory.createCompoundBorder(
                                BorderFactory.createLineBorder(line),
                                BorderFactory.createEmptyBorder(12, 14, 12, 14)
                        ));
                        card.setPreferredSize(new Dimension(680, 166));
                        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 166));
                        card.setAlignmentX(Component.LEFT_ALIGNMENT);

                        JPanel details = new JPanel();
                        details.setBackground(Color.WHITE);
                        details.setLayout(new BoxLayout(details, BoxLayout.Y_AXIS));

                        JLabel rewardName = new JLabel(escapeHtml(r[1]));
                        rewardName.setForeground(ink);
                        rewardName.setFont(rewardName.getFont().deriveFont(Font.BOLD, 17f));
                        details.add(rewardName);
                        details.add(Box.createVerticalStrut(7));

                        JLabel price = new JLabel(formatMoney(r[3]) + "원  ·  " + (r[4].isBlank() ? "수량 제한 없음" : "잔여 " + r[4] + "개"));
                        price.setForeground(accent);
                        price.setFont(price.getFont().deriveFont(Font.BOLD, 15f));
                        details.add(price);

                        if (!r[2].isBlank()) {
                            details.add(Box.createVerticalStrut(5));
                            JLabel desc = new JLabel("<html><div style='width:390px;color:#777777'>" + escapeHtml(r[2]) + "</div></html>");
                            desc.setFont(desc.getFont().deriveFont(14f));
                            details.add(desc);
                        }

                        JPanel rewardActions = new JPanel();
                        rewardActions.setOpaque(false);
                        rewardActions.setLayout(new BoxLayout(rewardActions, BoxLayout.Y_AXIS));

                        String rewardId = r[0].trim();
                        JButton fundButton = new FlatButton("이 리워드 후원하기");
                        primary(fundButton);

                        // [14' 한 프로젝트 = 후원 1건] 버튼 상태
                        //  이 프로젝트를 후원 안 함 → 「이 리워드 후원하기」
                        //  후원함 + 내가 고른 리워드 → 「추가 후원하기」 (서버가 기존 후원의 수량을 늘림)
                        //  후원함 + 다른 리워드     → 「신청 불가」 비활성
                        Runnable applyFundState = () -> {
                            boolean projectBacked = backedProjectIds.contains(id.trim());
                            boolean mine = projectBacked && backedRewardIds.contains(rewardId);
                            boolean blocked = projectBacked && !mine;
                            fundButton.setText(mine ? "추가 후원하기" : blocked ? "신청 불가" : "이 리워드 후원하기");
                            fundButton.setEnabled("SUPPORTER".equals(role) && fundingOpen(currentProject[0]) && !blocked);
                            fundButton.setToolTipText(
                                    role.isEmpty() ? "후원하려면 먼저 로그인하세요."
                                            : !"SUPPORTER".equals(role) ? "후원자 계정으로만 후원할 수 있습니다."
                                            : blocked ? "이 프로젝트의 다른 리워드를 이미 신청했습니다. 바꾸려면 후원 취소 후 다시 신청하세요."
                                            : mine ? "신청한 리워드의 수량을 늘립니다." : "선택한 리워드를 후원합니다."
                            );
                        };
                        applyFundState.run();
                        refreshFundButtons.add(applyFundState);

                        fundButton.addActionListener(ev -> {
                            if (!fundingOpen(currentProject[0])) { fundButton.setEnabled(false); return; }
                            if (!"SUPPORTER".equals(role)) {
                                JOptionPane.showMessageDialog(dialog,
                                        role.isEmpty() ? "리워드 후원은 로그인 후 이용할 수 있습니다." : "후원자 계정으로 로그인해야 합니다.",
                                        "로그인 필요", JOptionPane.INFORMATION_MESSAGE);
                                return;
                            }

                            if (!hasAddress[0]) {
                                int choice = JOptionPane.showConfirmDialog(dialog,
                                        "등록된 배송지가 없습니다. 지금 주소지를 설정하시겠습니까?",
                                        "주소지 설정 필요", JOptionPane.YES_NO_OPTION);
                                if (choice == JOptionPane.YES_OPTION) {
                                    openSupporterAddressDialog(dialog, supporterProfile[0], refreshSupporterProfile);
                                }
                                if (!hasAddress[0]) return;
                            }

                            String currentAddrText = formatAddressSummary(supporterProfile[0]);
                            boolean isAdditional = backedProjectIds.contains(id.trim()) && backedRewardIds.contains(rewardId);
                            String prompt = (currentAddrText.isEmpty() ? "" : "배송지: " + currentAddrText + "\n\n")
                                    + (isAdditional
                                    ? "이미 후원하신 리워드입니다. 늘릴 수량을 입력하세요. (기존 후원의 수량이 늘어납니다)"
                                    : "후원 수량을 입력하세요.");

                            String quantityText = JOptionPane.showInputDialog(dialog, prompt, "1");
                            if (quantityText == null) return;

                            int quantity;
                            try {
                                quantity = Integer.parseInt(quantityText.trim());
                            } catch (NumberFormatException ex) {
                                JOptionPane.showMessageDialog(dialog, "수량은 숫자로 입력하세요.");
                                return;
                            }

                            if (quantity <= 0) {
                                JOptionPane.showMessageDialog(dialog, "수량은 1개 이상이어야 합니다.");
                                return;
                            }

                            fundButton.setEnabled(false);
                            request(4, id + "\t" + rewardId + "\t" + quantity, result -> {
                                if (result.code() == Packet.SUCCESS) {
                                    backedRewardIds.add(rewardId);
                                    backedProjectIds.add(id.trim());
                                }
                                for (Runnable refreshButton : refreshFundButtons) refreshButton.run(); // 다른 리워드 버튼도 「신청 불가」로 바꿈
                                if (result.code() == Packet.SUCCESS) {

                                    JOptionPane.showMessageDialog(dialog,
                                            (isAdditional ? "추가 후원이 완료되었습니다." : "후원이 완료되었습니다.")
                                                    + "\n결제 금액: " + formatMoney(result.body()) + "원",
                                            "후원 완료", JOptionPane.INFORMATION_MESSAGE);

                                    refresh();
                                    if (dialog.isDisplayable() && reloadDetailRef[0] != null) {
                                        reloadDetailRef[0].run();
                                    }
                                } else {
                                    JOptionPane.showMessageDialog(dialog, result.body(),
                                            "후원 실패", JOptionPane.WARNING_MESSAGE);
                                    if (dialog.isDisplayable() && reloadDetailRef[0] != null) reloadDetailRef[0].run();
                                }
                            });
                        });

                        rewardActions.add(fundButton);
                        card.add(details, BorderLayout.CENTER);
                        card.add(rewardActions, BorderLayout.SOUTH);

                        JLabel photo = new JLabel("사진 없음", SwingConstants.CENTER);
                        photo.setOpaque(true);
                        photo.setBackground(soft);
                        photo.setForeground(muted);
                        photo.setBorder(BorderFactory.createLineBorder(line));
                        photo.setPreferredSize(new Dimension(140, 140));
                        card.add(photo, BorderLayout.EAST);
                        rewardPhotos.add(photo);

                        rewards.add(card);
                        rewards.add(Box.createVerticalStrut(9));
                    }
                }

                rewards.revalidate();
                rewards.repaint();
            };

            rebuildRewardCards.accept(blocks.length == 2 ? blocks[1] : "");

            JPanel reviews = new JPanel();
            reviews.setBackground(Color.WHITE);
            reviews.setLayout(new BoxLayout(reviews, BoxLayout.Y_AXIS));
            reviews.setAlignmentX(Component.LEFT_ALIGNMENT);

            java.util.function.Consumer<Packet> showReviews = res -> {
                reviews.removeAll();

                JPanel reviewHeader = new JPanel(new BorderLayout());
                reviewHeader.setBackground(Color.WHITE);
                reviewHeader.setAlignmentX(Component.LEFT_ALIGNMENT);
                reviewHeader.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
                JLabel reviewTitle = new JLabel("리뷰");
                reviewTitle.setForeground(ink);
                reviewTitle.setFont(reviewTitle.getFont().deriveFont(Font.BOLD, 21f));
                reviewHeader.add(reviewTitle, BorderLayout.WEST);
                reviews.add(reviewHeader);
                reviews.add(Box.createVerticalStrut(12));

                if (res == null || res.code() != Packet.SUCCESS) {
                    ratingLabel.setText("★ 리뷰 정보 없음");
                    reviews.add(reviewMessage(res == null ? "리뷰를 불러오지 못했습니다." : res.body(), muted));
                } else {
                    String[] rBlocks = res.body().split("\n\n", 2);
                    String[] head = rBlocks[0].split("\n", 2);
                    String[] stat = head.length == 2 ? head[1].split("\t", -1) : new String[0];
                    String avg = stat.length > 0 ? stat[0].trim() : "";
                    int count = 0;
                    try { count = stat.length > 1 ? Integer.parseInt(stat[1].trim()) : 0; } catch (NumberFormatException ignored) {}

                    if (count == 0 || avg.isEmpty()) {
                        ratingLabel.setText("☆ 리뷰 없음");
                    } else {
                        double avgValue = 0;
                        try { avgValue = Double.parseDouble(avg); } catch (NumberFormatException ignored) {}
                        ratingLabel.setText(stars(avgValue) + "  " + String.format(Locale.KOREA, "%.1f", avgValue) + "  (리뷰 " + count + "개)");
                    }
                    reviewTitle.setText("리뷰 " + count + "개");

                    int shown = 0;
                    if (rBlocks.length == 2) {
                        String[] lines = rBlocks[1].split("\n");
                        for (int i = 1; i < lines.length; i++) {
                            String[] r = lines[i].split("\t", -1);
                            if (r.length < 3) continue;
                            int rating = 0;
                            try { rating = Integer.parseInt(r[1].trim()); } catch (NumberFormatException ignored) {}
                            reviews.add(reviewCard(unescapeCell(r[0]), rating, unescapeCell(r[2]), r.length > 3 ? r[3] : "", ink, muted, line));
                            reviews.add(Box.createVerticalStrut(8));
                            shown++;
                        }
                    }
                    if (shown == 0) reviews.add(reviewMessage("아직 작성된 리뷰가 없습니다.", muted));
                }

                reviews.revalidate();
                reviews.repaint();
            };
            showReviews.accept(new Packet(23, Packet.SUCCESS, "avg_rating\treview_count\n\t0"));
            ratingLabel.setText("★ 리뷰 불러오는 중");

            rewards.setAlignmentX(Component.LEFT_ALIGNMENT);
            JPanel rewardAndReviews = new JPanel();
            rewardAndReviews.setBackground(Color.WHITE);
            rewardAndReviews.setLayout(new BoxLayout(rewardAndReviews, BoxLayout.Y_AXIS));
            rewardAndReviews.add(rewards);
            rewardAndReviews.add(Box.createVerticalStrut(22));
            rewardAndReviews.add(reviews);

            JScrollPane rewardScroll = ModernUi.scroll(rewardAndReviews);
            rewardScroll.setBorder(BorderFactory.createEmptyBorder());
            rewardScroll.getViewport().setBackground(Color.WHITE);
            rewardScroll.getVerticalScrollBar().setUnitIncrement(16);

            JPanel rightContent = new JPanel(new BorderLayout(0, 18));
            rightContent.setBackground(Color.WHITE);
            rightContent.add(summary, BorderLayout.NORTH);
            rightContent.add(rewardScroll, BorderLayout.CENTER);

            root.add(left, BorderLayout.WEST);
            root.add(rightContent, BorderLayout.CENTER);

            if ("ADMIN".equals(role)) {
                JPanel adminActions = new JPanel(new FlowLayout(FlowLayout.RIGHT));
                JButton funding = new FlatButton("펀딩 현황");
                funding.addActionListener(e -> openAdminFundingDialog(id, dialog));
                adminActions.add(funding);
                if (data.length > 7 && "대기".equals(data[7])) {
                    JButton approveButton = new FlatButton("승인");
                    JButton rejectButton = new FlatButton("거절");
                    approveButton.addActionListener(e -> submitAdminReview(dialog, id, "승인"));
                    rejectButton.addActionListener(e -> submitAdminReview(dialog, id, "거절"));
                    adminActions.add(approveButton);
                    adminActions.add(rejectButton);
                }
                root.add(adminActions, BorderLayout.SOUTH);
            }
            dialog.setContentPane(root);
            dialog.setVisible(true);

            Runnable loadImagesAndHistory = () -> {
                if ("SUPPORTER".equals(role)) {
                    refreshSupporterProfile.run();

                    Timer historyTimer = new Timer(100, null);
                    historyTimer.addActionListener(event -> {
                        if (!dialog.isDisplayable() || connection.session() != detailSession || !"SUPPORTER".equals(role)) {
                            historyTimer.stop();
                            return;
                        }
                        if (busy) return;
                        historyTimer.stop();

                        request(10, "", historyRes -> {
                            if (!dialog.isDisplayable()) return;
                            if (historyRes.code() == Packet.SUCCESS && historyRes.body() != null && !historyRes.body().isBlank()) {
                                String[] hLines = historyRes.body().split("\n", -1);
                                // [14'] 내가 고른 리워드는 머리글 이름 "reward_id"로 칸을 찾아 읽는다.
                                int rewardCol = java.util.Arrays.asList(hLines[0].split("\t", -1)).indexOf("reward_id");
                                for (int idx = 1; idx < hLines.length; idx++) {
                                    if (hLines[idx].isBlank()) continue;
                                    String[] cols = hLines[idx].split("\t", -1);
                                    if (cols.length >= 7) backedProjectIds.add(cols[6].trim()); // project_id 열만 사용 (N1)
                                    if (rewardCol >= 0 && cols.length > rewardCol) backedRewardIds.add(cols[rewardCol].trim());
                                }
                                for (Runnable r : refreshFundButtons) {
                                    r.run();
                                }
                            }
                        });
                    });
                    historyTimer.setInitialDelay(0);
                    historyTimer.start();
                }

                whenIdle(() -> {
                    if (!dialog.isDisplayable() || connection.session() != detailSession) return;

                    request(23, id, reviewRes -> {
                        if (!dialog.isDisplayable()) return;
                        showReviews.accept(reviewRes);

                        request(18, id, res -> {
                            if (!dialog.isDisplayable()) return;

                            if (res.code() != Packet.SUCCESS) {
                                hero.setText("대표 이미지를 불러오지 못했습니다.");
                                downloadButton.setToolTipText(res.body()); // [2번] 사진이 없으면 버튼은 꺼진 채로 둔다.
                            } else {
                                try {
                                    ImageIcon icon = new ImageIcon(java.util.Base64.getDecoder().decode(res.body()));
                                    if (icon.getIconWidth() > 0 && icon.getIconHeight() > 0) {
                                        hero.setText("");
                                        hero.setIcon(scaled(icon, 440, 440));
                                        downloadButton.setEnabled(true); // [2번] 사진이 있을 때만 다운로드 가능
                                        downloadButton.setToolTipText("서버에 등록된 대표 사진을 내 PC 폴더에 저장합니다.");
                                    } else {
                                        hero.setText("대표 이미지가 없습니다.");
                                    }
                                } catch (IllegalArgumentException ex) {
                                    hero.setText("대표 이미지 데이터 오류");
                                }
                            }

                            loadRewardImages(dialog, id, rewardIds, rewardPhotos, 0);
                        });
                    });
                }, () -> {
                    if (!dialog.isDisplayable() || connection.session() != detailSession) return;
                    ratingLabel.setText("★ 리뷰 조회 실패");
                    hero.setText("대표 이미지 조회 실패");
                });
            };

            reloadDetailRef[0] = () -> {
                if (!dialog.isDisplayable()) return;
                Timer detailTimer = new Timer(100, null);
                detailTimer.addActionListener(event -> {
                    if (!dialog.isDisplayable() || connection.session() != detailSession) {
                        detailTimer.stop();
                        return;
                    }
                    if (busy) return;
                    detailTimer.stop();

                    request(3, id, updated -> {
                        if (!dialog.isDisplayable() || updated.code() != Packet.SUCCESS) return;
                        String[] uBlocks = updated.body().split("\n\n", 2);
                        String[] uProject = uBlocks[0].split("\n", 2);
                        String[] uData = uProject.length == 2 ? uProject[1].split("\t", -1) : new String[0];

                        if (uData.length >= 8 && fundingAmountRef[0] != null) {
                            String uPledged = uData.length > 8 ? uData[8] : "0";
                            String uAch = uData.length > 9 ? uData[9] : "0";
                            double uPct = 0;
                            try {
                                uPct = Double.parseDouble(uAch);
                            } catch (Exception ignored) {}
                            uPct = Math.max(0.0, uPct);
                            int uScaled = (int) Math.round(uPct * 10);

                            fundingAmountRef[0].setText(formatMoney(uPledged) + "원 모금");
                            progressRef[0].setMaximum(Math.max(1000, uScaled));
                            progressRef[0].setValue(uScaled);
                            percentLabelRef[0].setText(String.format(Locale.KOREA, "목표 달성률 %.2f%%", uPct));
                            if (successBadgeRef[0] != null) {
                                successBadgeRef[0].setVisible(uPct >= 100.0);
                            }
                        }

                        if (uData.length > 11) {
                            try {
                                likeCount[0] = Integer.parseInt(uData[11].trim());
                                likeCountLabel.setText("♥ " + likeCount[0] + "명");
                            } catch (NumberFormatException ignored) {}
                        }

                        currentProject[0] = uData;
                        refreshFundButtons.clear();
                        rebuildRewardCards.accept(uBlocks.length == 2 ? uBlocks[1] : "");
                        loadImagesAndHistory.run();
                    });
                });
                detailTimer.setInitialDelay(0);
                detailTimer.start();
            };

            loadImagesAndHistory.run();
        });
    }

    String stars(double rating) {
        int full = (int) Math.round(Math.max(0, Math.min(5, rating)));
        return "★".repeat(full) + "☆".repeat(5 - full);
    }

    JPanel reviewCard(String writer, int rating, String content, String date, Color ink, Color muted, Color line) {
        JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(line),
                BorderFactory.createEmptyBorder(10, 14, 10, 14)
        ));
        card.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel head = new JLabel("<html><span style='color:#E8A000'>" + stars(rating) + "</span>&nbsp;&nbsp;<b>"
                + escapeHtml(writer) + "</b>"
                + (date.isBlank() ? "" : "&nbsp;<span style='color:#70777D'>· " + escapeHtml(date) + "</span>") + "</html>");
        head.setForeground(ink);
        head.setFont(head.getFont().deriveFont(14f));
        head.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.add(head);
        card.add(Box.createVerticalStrut(5));

        JLabel body = new JLabel("<html><div style='width:560px'>" + escapeHtml(content) + "</div></html>");
        body.setForeground(new Color(91, 91, 91));
        body.setFont(body.getFont().deriveFont(14f));
        body.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.add(body);

        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, card.getPreferredSize().height));
        return card;
    }

    JLabel reviewMessage(String text, Color muted) {
        JLabel label = new JLabel(text);
        label.setForeground(muted);
        label.setFont(label.getFont().deriveFont(14f));
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        label.setBorder(BorderFactory.createEmptyBorder(4, 2, 4, 2));
        return label;
    }

    JPanel infoChip(String value, Color background, Color foreground) {
        JPanel chip = new JPanel(new FlowLayout(FlowLayout.LEFT, 9, 5));
        chip.setBackground(background);
        JLabel label = new JLabel(escapeHtml(value));
        label.setForeground(foreground);
        label.setFont(label.getFont().deriveFont(Font.BOLD, 12f));
        chip.add(label);
        return chip;
    }

    JPanel metricBox(String label, String value, Color background, Color foreground, Color muted) {
        JPanel box = new JPanel();
        box.setBackground(background);
        box.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));

        JLabel caption = new JLabel(label);
        caption.setForeground(muted);
        caption.setFont(caption.getFont().deriveFont(11f));

        JLabel content = new JLabel("<html><div style='width:220px'>" + escapeHtml(value) + "</div></html>");
        content.setForeground(foreground);
        content.setFont(content.getFont().deriveFont(Font.BOLD, 13f));

        box.add(caption);
        box.add(Box.createVerticalStrut(5));
        box.add(content);
        return box;
    }

    String escapeHtml(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("\n", "<br>");
    }

    String formatMoney(String value) {
        try {
            java.text.DecimalFormat formatter = new java.text.DecimalFormat("#,##0.##");
            return formatter.format(new java.math.BigDecimal(value));
        } catch (Exception e) {
            return value;
        }
    }

    void loadRewardImages(JDialog dialog, String project, ArrayList<String> ids, ArrayList<JLabel> photos, int index) {
        if (!dialog.isDisplayable() || index >= ids.size()) return;

        request(17, project + "\t" + ids.get(index), p -> {
            if (!dialog.isDisplayable()) return;

            if (p.code() == Packet.SUCCESS) {
                try {
                    ImageIcon icon = new ImageIcon(java.util.Base64.getDecoder().decode(p.body()));
                    if (icon.getIconWidth() > 0 && icon.getIconHeight() > 0) {
                        JLabel photo = photos.get(index);
                        photo.setText("");
                        photo.setIcon(scaled(icon, 134, 134));
                        photo.setToolTipText("리워드 사진");
                        photo.revalidate();
                        photo.repaint();
                    }
                } catch (IllegalArgumentException ignored) {}
            }

            loadRewardImages(dialog, project, ids, photos, index + 1);
        });
    }

    ImageIcon scaled(ImageIcon source, int width, int height) {
        double ratio = Math.min((double) width / source.getIconWidth(), (double) height / source.getIconHeight());
        return new ImageIcon(source.getImage().getScaledInstance(
                Math.max(1, (int) (source.getIconWidth() * ratio)),
                Math.max(1, (int) (source.getIconHeight() * ratio)),
                Image.SCALE_SMOOTH
        ));
    }

}

