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

abstract class DesktopFrame extends JFrame {
    final JPanel nav = new JPanel(), form = new JPanel(), output = new JPanel();
    final JLabel account = new JLabel("로그인 전"), heading = new JLabel(), status = new JLabel("서버를 먼저 실행하세요.");
    final JButton submit = new FlatButton("실행");
    final ArrayList<JComponent> fields = new ArrayList<>();
    final DefaultTableModel catalogModel = new DefaultTableModel(
            new String[]{"ID", "사진", "프로젝트", "카테고리", "상태", "목표금액", "마감일", "좋아요 수", "모금액"}, 0
    ) {
        @Override
        public boolean isCellEditable(int r, int c) {
            return false;
        }
    };
    final JTable catalog = new JTable(catalogModel);
    final TableRowSorter<DefaultTableModel> catalogSorter = new TableRowSorter<>(catalogModel);
    final DefaultComboBoxModel<String> categoryModel = new DefaultComboBoxModel<>(new String[]{"전체 카테고리"});
    final JComboBox<String> categoryFilter = new JComboBox<>(categoryModel);
    final JComboBox<String> statusFilter = new JComboBox<>(
            new String[]{"전체 상태", "진행중", "마감(성공·실패)", "성공", "실패", "대기", "종료"}
    );
    final JTextField keywordFilter = new JTextField();
    final JComboBox<String> sortOption = new JComboBox<>(
            new String[]{"기본순(번호순)", "번호 내림차순", "프로젝트명 가나다순", "카테고리순", "상태순", "모금액 높은순", "마감임박순", "좋아요 많은순"}
    );

    final JCheckBox pending = new JCheckBox("승인 대기만");
    JScrollPane workScroll;
    JPanel work, catalogPanel, centerContent;
    final JPanel projectGrid = new ProjectGrid();
    final JLabel projectCount = new JLabel("프로젝트를 불러오는 중");
    final JLabel homeStatus = new JLabel("서버 연결 대기 중");
    final java.util.Map<String, ImageIcon> coverImages = new java.util.HashMap<>();
    static final Color INK = ModernUi.INK, ACCENT = ModernUi.ACCENT, SURFACE = ModernUi.SURFACE, LINE = ModernUi.LINE;
    boolean gridQueued;

    final JButton entrySwitch = new FlatButton("회원가입");
    String projectImage;
    final DesktopConnection connection;
    int type;
    String role = "", name = "";
    boolean busy;

    DesktopFrame(int port) { super("크라우드펀딩 · TCP 클라이언트"); connection = new DesktopConnection(port); }
    void disconnect() { connection.disconnect(); }
    record MyPageMenu(String title, JComponent view, Runnable onShow) {}
    record MakerProject(String id, String title, String category, String state, String[] editFields, String approval) {
        @Override public String toString() { return title + " · " + category + " · " + state + (approval.isBlank() ? "" : " · 심사: " + approval); }
    }

    static int compareNumeric(Object a, Object b) {
        try { return new java.math.BigDecimal(String.valueOf(a).replaceAll("[,원%]", "").trim()).compareTo(new java.math.BigDecimal(String.valueOf(b).replaceAll("[,원%]", "").trim())); }
        catch (NumberFormatException ex) { return String.valueOf(a).compareTo(String.valueOf(b)); }
    }

    static boolean fundingOpen(String[] data) {
        if (data.length < 8 || !"진행중".equals(data[7])) return false;
        try {
            java.time.LocalDate today = java.time.LocalDate.now();
            return !today.isBefore(java.time.LocalDate.parse(data[5])) && !today.isAfter(java.time.LocalDate.parse(data[6]));
        } catch (java.time.DateTimeException ex) { return false; }
    }

    static String formatAddressSummary(String[] profileData) {
        if (profileData == null || profileData.length < 10) return "";
        String r = profileData.length > 6 ? cleanCell(profileData[6]) : "";
        String p = profileData.length > 7 ? cleanCell(profileData[7]) : "";
        String z = profileData.length > 8 ? cleanCell(profileData[8]) : "";
        String a1 = profileData.length > 9 ? cleanCell(profileData[9]) : "";
        String a2 = profileData.length > 10 ? cleanCell(profileData[10]) : "";
        if (r.isEmpty() && p.isEmpty() && z.isEmpty() && a1.isEmpty() && a2.isEmpty()) {
            return "";
        }
        String detailPart = a2.isEmpty() ? "" : " " + a2;
        return r + " · " + p + " · (" + z + ") " + a1 + detailPart;
    }

    static String cleanCell(String v) {
        if (v == null) return "";
        String s = v.trim();
        return "null".equalsIgnoreCase(s) ? "" : s;
    }

    static String roleName(String role) {
        return switch (role) {
            case "SUPPORTER" -> "서포터";
            case "MAKER" -> "메이커";
            case "ADMIN" -> "관리자";
            default -> role;
        };
    }

    static String unescapeCell(String value) {
        if (value.indexOf('\\') < 0) return value;
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch == '\\' && i + 1 < value.length()) {
                char next = value.charAt(++i);
                out.append(switch (next) {
                    case 't' -> '\t';
                    case 'n' -> '\n';
                    case 'r' -> '\r';
                    default -> next;
                });
            } else {
                out.append(ch);
            }
        }
        return out.toString();
    }

    abstract void queueProjectGrid();
    abstract void rebuildProjectGrid();
    abstract void syncCategoryFilterOptions();
    abstract void applyCatalogFilterAndSort();
    abstract void scheduleCatalogQuery();
    abstract String catalogQuery();
    abstract void openAdminCenter();
    abstract JPanel adminTable(JDialog dialog, int type, String[] columns);
    abstract void menu();
    abstract void button(String title, Runnable action);
    abstract void button(String title, String subtitle, Runnable action);
    abstract void showLoginDialog();
    abstract void row(String label, JComponent component);
    abstract void field(String label, JComponent c);
    abstract void reward();
    abstract void openSupporterAddressDialog(Window owner, String[] profileData, Runnable onSaved);
    abstract void openMyPageDialog();
    abstract void whenIdle(Runnable action, Runnable gaveUp);
    abstract void whenIdle(Runnable action, Runnable gaveUp, int triesLeft);
    abstract JLabel myPageSectionTitle(String text);
    abstract JTable myPageTable(DefaultTableModel model);
    abstract void openReviewDialog(JDialog owner, String projectId);
    abstract JPanel infoCard(String title, String description);
    abstract void updateHomePreview();
    abstract void loadExistingProjectImage(String projectId, JButton chooseBtn, JLabel preview);
    abstract void page(int t);
    abstract String value(JComponent c);
    abstract void send();
    abstract void request(int t, String body, java.util.function.Consumer<Packet> callback);
    abstract void refresh();
    abstract void loadCatalogImages(int modelRow);
    abstract void submitAdminReview(JDialog owner, String id, String action);
    abstract void openAdminFundingDialog(String id, Window owner);
    abstract String selected();
    abstract void openProject();
    abstract void openProject(String id, String titleText, Component failureOwner);
    abstract String stars(double rating);
    abstract JPanel reviewCard(String writer, int rating, String content, String date, Color ink, Color muted, Color line);
    abstract JLabel reviewMessage(String text, Color muted);
    abstract JPanel infoChip(String value, Color background, Color foreground);
    abstract JPanel metricBox(String label, String value, Color background, Color foreground, Color muted);
    abstract String escapeHtml(String value);
    abstract String formatMoney(String value);
    abstract void loadRewardImages(JDialog dialog, String project, ArrayList<String> ids, ArrayList<JLabel> photos, int index);
    abstract ImageIcon scaled(ImageIcon source, int width, int height);
    abstract void appendFundingHistory(String body);
    abstract void loadMakerProjects(JComboBox<MakerProject> choices);
    abstract void loadMakerProjects(JComboBox<MakerProject> choices, JButton chooseBtn, JLabel preview);
    abstract String makerDisplay(String key, String value);
    abstract void renderMakerStatus(String body, JPanel target);
    abstract void render(Packet p, int t);
    abstract void render(Packet p, int t, JPanel output);
}

