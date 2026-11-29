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

public final class SocketDesktop extends JFrame {
    private static final String[] TITLES = {
            "프로젝트", "로그인", "프로젝트 등록", "프로젝트 조회", "후원하기", "좋아요",
            "리뷰 작성", "프로젝트 수정", "리워드 등록", "승인 신청", "내 후원 내역",
            "후원자 회원가입", "내 프로젝트 현황", "승인·거절", "전체 펀딩 현황", "마이페이지"
    };
    private static final String[][] FIELDS = {
            {},
            {"아이디", "비밀번호"},
            {"제목", "카테고리", "설명", "목표 금액", "시작일 (YYYY-MM-DD)", "종료일 (YYYY-MM-DD)"},
            {"프로젝트 ID 또는 검색 기준", "검색어"},
            {"프로젝트 ID", "리워드 ID", "수량"},
            {"프로젝트 ID"},
            {"프로젝트 ID", "별점 (1–5)", "리뷰 내용"},
            {"프로젝트 ID", "제목", "카테고리", "설명", "목표 금액", "시작일 (YYYY-MM-DD)", "종료일 (YYYY-MM-DD)"},
            {"프로젝트 ID"},
            {"프로젝트 ID"},
            {},
            {"아이디", "비밀번호", "이름", "전화번호"},
            {"프로젝트 ID"},
            {"프로젝트 ID", "처리", "거절 사유"},
            {"프로젝트 ID (전체 조회는 비워두기)"},
            {}
    };

    private final JPanel nav = new JPanel(), form = new JPanel(), output = new JPanel();
    private final JLabel account = new JLabel("로그인 전"), heading = new JLabel(), status = new JLabel("서버를 먼저 실행하세요.");
    private final JButton submit = new FlatButton("실행");
    private final ArrayList<JComponent> fields = new ArrayList<>();
    private final DefaultTableModel catalogModel = new DefaultTableModel(
            new String[]{"ID", "사진", "프로젝트", "카테고리", "상태", "모집금액", "마감일", "좋아요 수"}, 0
    ) {
        @Override
        public boolean isCellEditable(int r, int c) {
            return false;
        }
    };
    private final JTable catalog = new JTable(catalogModel);
    private final TableRowSorter<DefaultTableModel> catalogSorter = new TableRowSorter<>(catalogModel);
    private final DefaultComboBoxModel<String> categoryModel = new DefaultComboBoxModel<>(new String[]{"전체 카테고리"});
    private final JComboBox<String> categoryFilter = new JComboBox<>(categoryModel);
    private final JComboBox<String> statusFilter = new JComboBox<>(
            new String[]{"전체 상태", "진행중", "성공", "대기", "종료", "실패"}
    );
    private final JTextField keywordFilter = new JTextField();
    private final JComboBox<String> sortOption = new JComboBox<>(
            new String[]{"기본순(번호순)", "번호 내림차순", "프로젝트명 가나다순", "카테고리순", "상태순", "목표금액 높은순", "마감임박순", "좋아요 많은순"}
    );

    private final JCheckBox pending = new JCheckBox("승인 대기만");
    private JSplitPane split, mainSplit;
    private JPanel work, catalogPanel, centerContent;
    private final JPanel projectGrid = new ProjectGrid();
    private static final class ProjectGrid extends JPanel implements Scrollable {
        public Dimension getPreferredScrollableViewportSize(){return new Dimension(1000,500);}
        public int getScrollableUnitIncrement(Rectangle r,int o,int d){return 24;}
        public int getScrollableBlockIncrement(Rectangle r,int o,int d){return Math.max(24,r.height-24);}
        public boolean getScrollableTracksViewportWidth(){return true;}
        public boolean getScrollableTracksViewportHeight(){return false;}
    }
    private final JLabel projectCount = new JLabel("프로젝트를 불러오는 중");
    private final JLabel homeStatus = new JLabel("서버 연결 대기 중");
    private final java.util.Map<String, ImageIcon> coverImages = new java.util.HashMap<>();
    private static final Color INK = new Color(23, 23, 23), ACCENT = new Color(23, 23, 23), SURFACE = new Color(247, 247, 248), LINE = new Color(229, 231, 235);
    private boolean gridQueued;

    private final JButton entrySwitch = new FlatButton("회원가입");
    private String projectImage;
    private Socket socket;
    private DataInputStream in;
    private DataOutputStream out;
    private final int port;
    private int type;
    private String role = "", name = "";
    private boolean busy;

    public static void main(String[] args) {
        int port = args.length == 0 ? 9090 : Integer.parseInt(args[0]);
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(new javax.swing.plaf.metal.MetalLookAndFeel());
                UIManager.put("control", Color.WHITE);
                UIManager.put("Panel.background", Color.WHITE);
                UIManager.put("ComboBox.background", SURFACE);
                UIManager.put("ComboBox.foreground", INK);
                UIManager.put("TextField.background", SURFACE);
                UIManager.put("TextField.border", BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE),BorderFactory.createEmptyBorder(7,10,7,10)));
                UIManager.put("ScrollBar.width", 9);
                UIManager.put("nimbusBase", new Color(220, 220, 220));
                UIManager.put("nimbusBlueGrey", new Color(225, 225, 225));
                UIManager.put("nimbusLightBackground", Color.WHITE);
                UIManager.put("nimbusSelectedText", INK);
                UIManager.put("textForeground", INK);
                UIManager.put("Table.selectionForeground", INK);
                UIManager.put("Table.selectionBackground", new Color(235, 235, 235));
                UIManager.put("nimbusFocus", ACCENT);
                UIManager.put("nimbusSelectionBackground", new Color(235, 235, 235));
                UIManager.put("text", INK);
                UIManager.put("Table.alternateRowColor", SURFACE);
            } catch (Exception ignored) {}
            Font baseFont = new Font(Font.SANS_SERIF, Font.PLAIN, 14);
            for (String key : new String[]{
                    "Label.font", "Button.font", "ToggleButton.font", "CheckBox.font",
                    "RadioButton.font", "ComboBox.font", "TextField.font", "PasswordField.font",
                    "TextArea.font", "Table.font", "TableHeader.font", "TabbedPane.font",
                    "OptionPane.messageFont", "OptionPane.buttonFont"
            }) {
                UIManager.put(key, baseFont);
            }
            new SocketDesktop(port).setVisible(true);
        });
    }

    private SocketDesktop(int port) {
        super("크라우드펀딩 · TCP 클라이언트");
        this.port = port;
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1280, 760);
        setMinimumSize(new Dimension(980, 650));
        setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout(18, 16));
        root.setBorder(BorderFactory.createEmptyBorder(18, 22, 16, 22));
        root.setBackground(new Color(255, 255, 255));
        setContentPane(root);

        JLabel title = new JLabel("FUNDING.");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 27f));
        title.setForeground(ACCENT);

        JPanel bar = new JPanel(new BorderLayout(12, 0));
        bar.setOpaque(false);
        bar.setBorder(BorderFactory.createEmptyBorder(2, 2, 10, 2));
        bar.add(title, BorderLayout.WEST);
        account.setFont(account.getFont().deriveFont(Font.BOLD, 14f));
        account.setForeground(new Color(86, 86, 86));
        bar.add(account, BorderLayout.EAST);

        nav.setLayout(new FlowLayout(FlowLayout.LEFT, 6, 3));
        nav.setOpaque(false);
        JPanel topArea = new JPanel(new BorderLayout(0, 8));
        topArea.setOpaque(false);
        topArea.add(bar, BorderLayout.NORTH);
        topArea.add(nav, BorderLayout.CENTER);
        root.add(topArea, BorderLayout.NORTH);

        work = new JPanel(new BorderLayout(0, 10));
        work.setOpaque(false);
        work.setBorder(BorderFactory.createEmptyBorder(2, 0, 0, 0));
        JPanel head = new JPanel(new BorderLayout());
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, 19f));
        head.add(heading);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        buttons.add(entrySwitch);
        buttons.add(submit);
        head.add(buttons, BorderLayout.EAST);

        entrySwitch.addActionListener(e -> {
            if (busy) return;
            if (type == 11) showLoginDialog();
            else page(11);
        });

        work.add(head, BorderLayout.NORTH);

        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        output.setLayout(new BoxLayout(output, BoxLayout.Y_AXIS));

        split = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                new JScrollPane(form), new JScrollPane(output));
        split.setResizeWeight(.34);
        split.setDividerLocation(205);
        split.setDividerSize(0);
        split.setEnabled(false);

        work.add(split, BorderLayout.CENTER);
        status.setForeground(new Color(115, 115, 115));
        status.setFont(status.getFont().deriveFont(12f));
        work.add(status, BorderLayout.SOUTH);

        catalogPanel = new JPanel(new BorderLayout(0, 10));
        catalogPanel.setPreferredSize(new Dimension(610, 0));
        catalogPanel.setBorder(BorderFactory.createEmptyBorder(12, 0, 0, 0));
        catalogPanel.setBackground(Color.WHITE);

        JButton refreshBtn = new FlatButton("새로고침");
        JButton detail = new FlatButton("선택한 프로젝트 보기");
        JPanel catalogTop = new JPanel(new BorderLayout(0, 12));
        catalogTop.setOpaque(false);
        JPanel intro = new JPanel(new BorderLayout(12, 0));
        intro.setOpaque(false);
        JPanel copy = new JPanel(); copy.setOpaque(false); copy.setLayout(new BoxLayout(copy, BoxLayout.Y_AXIS));
        JLabel eyebrow = new JLabel("DISCOVER  /  새로운 가능성"); eyebrow.setForeground(ACCENT);
        JLabel headline = new JLabel("새로운 프로젝트 발견"); headline.setFont(headline.getFont().deriveFont(Font.BOLD, 24f));
        copy.add(eyebrow); copy.add(Box.createVerticalStrut(5)); copy.add(headline);
        intro.add(copy, BorderLayout.CENTER); JPanel refreshWrap=new JPanel(new FlowLayout(FlowLayout.RIGHT,0,0)); refreshWrap.setOpaque(false); refreshWrap.add(refreshBtn); intro.add(refreshWrap, BorderLayout.EAST);
        catalogTop.add(intro, BorderLayout.NORTH);
        JPanel filters = new JPanel(new GridLayout(1, 4, 10, 0)); filters.setOpaque(false);
        keywordFilter.putClientProperty("JTextField.placeholderText", "프로젝트 검색");
        keywordFilter.setToolTipText("프로젝트 이름 검색");
        JPanel searchBox = new JPanel(new BorderLayout(6,0)); searchBox.setOpaque(false);
        searchBox.add(keywordFilter); keywordFilter.setPreferredSize(new Dimension(180,40)); keywordFilter.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE),BorderFactory.createEmptyBorder(8,12,8,12)));
        filters.add(searchBox); filters.add(categoryFilter); filters.add(statusFilter); filters.add(sortOption);
        catalogTop.add(filters, BorderLayout.CENTER);
        JPanel quick = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0)); quick.setOpaque(false);
        String[] quickLabels = {"전체", "인기", "신규", "마감 임박"}; int[] quickSort = {0,7,1,6};
        ButtonGroup group = new ButtonGroup();
        for(int i=0;i<quickLabels.length;i++){ final int idx=i; JToggleButton chip=new FlatToggle(quickLabels[i]); group.add(chip); quick.add(chip); if(i==0)chip.setSelected(true); chip.addActionListener(e->{statusFilter.setSelectedItem(idx==3?"진행중":"전체 상태"); sortOption.setSelectedIndex(quickSort[idx]);}); }
        JPanel strip = new JPanel(new BorderLayout()); strip.setOpaque(false); strip.add(quick,BorderLayout.WEST); strip.add(projectCount,BorderLayout.EAST);
        catalogTop.add(strip,BorderLayout.SOUTH);
        catalogPanel.add(catalogTop, BorderLayout.NORTH);
        projectGrid.setBackground(Color.WHITE);
        JScrollPane catalogScroll = new JScrollPane(projectGrid); catalogScroll.setBorder(BorderFactory.createEmptyBorder());
        catalogScroll.getViewport().setBackground(Color.WHITE);
        catalogScroll.getVerticalScrollBar().setUnitIncrement(24);
        catalogPanel.add(catalogScroll, BorderLayout.CENTER);
        catalogPanel.add(homeStatus, BorderLayout.SOUTH);
        status.addPropertyChangeListener("text", e -> homeStatus.setText(status.getText()));
        catalogModel.addTableModelListener(e -> queueProjectGrid());
        catalogSorter.addRowSorterListener(e -> queueProjectGrid());
        catalogScroll.getViewport().addComponentListener(new java.awt.event.ComponentAdapter(){public void componentResized(java.awt.event.ComponentEvent e){queueProjectGrid();}});
        mainSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, catalogPanel, work);
        mainSplit.setResizeWeight(.52);
        mainSplit.setDividerLocation(0.52);
        mainSplit.setDividerSize(0);
        mainSplit.setEnabled(false);
        SwingUtilities.invokeLater(() -> mainSplit.setDividerLocation(0.52));
        mainSplit.setBorder(null);
        mainSplit.setOpaque(false);
        centerContent = new JPanel(new BorderLayout());
        centerContent.setOpaque(false);
        centerContent.add(mainSplit, BorderLayout.CENTER);
        root.add(centerContent, BorderLayout.CENTER);

        catalog.setRowSorter(catalogSorter);
        catalogSorter.setComparator(0, Comparator.comparingInt(v -> {
            try {
                return Integer.parseInt(String.valueOf(v).trim());
            } catch (Exception ex) {
                return 0;
            }
        }));

        for (int c = 7; c >= 5; c--) catalog.removeColumn(catalog.getColumnModel().getColumn(c));
        catalogSorter.setComparator(5, SocketDesktop::compareNumeric);
        catalogSorter.setComparator(7, SocketDesktop::compareNumeric);
        catalog.setRowHeight(38);
        catalog.setShowVerticalLines(false);
        catalog.setIntercellSpacing(new Dimension(0, 1));
        catalog.setFillsViewportHeight(true);
        catalog.setSelectionBackground(new Color(235, 235, 235));
        catalog.setSelectionForeground(INK);
        catalog.getTableHeader().setPreferredSize(new Dimension(0, 34));
        catalog.setFont(catalog.getFont().deriveFont(15f));
        catalog.getTableHeader().setFont(catalog.getTableHeader().getFont().deriveFont(Font.BOLD, 15f));
        catalog.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        catalog.setRowHeight(112);
        catalog.getColumnModel().getColumn(0).setMinWidth(0);
        catalog.getColumnModel().getColumn(0).setMaxWidth(0);
        catalog.getColumnModel().getColumn(0).setWidth(0);
        catalog.getColumnModel().getColumn(1).setPreferredWidth(140);
        catalog.getColumnModel().getColumn(2).setPreferredWidth(390);
        catalog.getColumnModel().getColumn(3).setPreferredWidth(150);
        catalog.getColumnModel().getColumn(4).setPreferredWidth(110);
        catalog.getColumn("사진").setCellRenderer(new javax.swing.table.DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                           boolean focused, int row, int column) {
                JLabel label = (JLabel) super.getTableCellRendererComponent(
                        table, value == null ? "사진 없음" : "", selected, focused, row, column);
                label.setHorizontalAlignment(SwingConstants.CENTER);
                label.setIcon(value instanceof ImageIcon icon ? icon : null);
                return label;
            }
        });

        ActionListener filterAction = e -> applyCatalogFilterAndSort();
        categoryFilter.addActionListener(filterAction);
        statusFilter.addActionListener(filterAction);
        sortOption.addActionListener(filterAction);
        keywordFilter.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { applyCatalogFilterAndSort(); }
            @Override public void removeUpdate(DocumentEvent e) { applyCatalogFilterAndSort(); }
            @Override public void changedUpdate(DocumentEvent e) { applyCatalogFilterAndSort(); }
        });

        refreshBtn.addActionListener(e -> refresh());
        pending.addActionListener(e -> refresh());
        detail.addActionListener(e -> openProject());

        catalog.getSelectionModel().addListSelectionListener(e -> {
        });

        catalog.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e) && catalog.rowAtPoint(e.getPoint()) >= 0) {
                    int row = catalog.rowAtPoint(e.getPoint());
                    catalog.setRowSelectionInterval(row, row);
                    openProject();
                }
            }
        });

        primary(submit);
        submit.addActionListener(e -> send());
        getRootPane().setDefaultButton(submit);

        menu();
        page(0);
        refresh();
        applyCatalogFilterAndSort();
    }

    private static void paintButton(Graphics g, AbstractButton b, boolean primary) {
        Graphics2D q=(Graphics2D)g.create();
        q.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        boolean dark=primary || b.isSelected();
        Color fill=dark ? INK : SURFACE;
        if(b.getModel().isRollover()) fill=dark?new Color(55,55,55):new Color(232,233,235);
        if(b.getModel().isPressed()) fill=dark?new Color(75,75,75):new Color(218,220,223);
        if(!b.isEnabled()) fill=new Color(238,238,238);
        q.setColor(fill); q.fillRoundRect(0,0,b.getWidth(),b.getHeight(),14,14);
        if(b.hasFocus()){q.setColor(new Color(130,130,130));q.drawRoundRect(1,1,b.getWidth()-3,b.getHeight()-3,14,14);}
        q.dispose();
    }
    private static void setupButton(AbstractButton b){
        b.setOpaque(false); b.setContentAreaFilled(false); b.setBorderPainted(false);
        b.setFocusPainted(false); b.setRolloverEnabled(true);
        b.setBorder(BorderFactory.createEmptyBorder(10,16,10,16));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    }
    private static final class FlatButton extends JButton {
        FlatButton(){this("");}
        FlatButton(String text){super(text);setupButton(this);}
        @Override protected void paintComponent(Graphics g){
            boolean dark=Boolean.TRUE.equals(getClientProperty("primary"));
            paintButton(g,this,dark); super.paintComponent(g);
        }
    }
    private static final class FlatToggle extends JToggleButton {
        FlatToggle(String text){super(text);setupButton(this);addItemListener(e->setForeground(isSelected()?Color.WHITE:INK));}
        @Override protected void paintComponent(Graphics g){paintButton(g,this,false);super.paintComponent(g);}
    }
    private static void primary(JButton button) {
        button.putClientProperty("primary",true); button.setForeground(Color.WHITE);
        button.setFont(button.getFont().deriveFont(Font.BOLD));
    }

    private void queueProjectGrid() {
        if(gridQueued) return; gridQueued=true;
        SwingUtilities.invokeLater(() -> {gridQueued=false; rebuildProjectGrid();});
    }

    private void rebuildProjectGrid() {
        projectGrid.removeAll();
        int count=catalog.getRowCount();
        projectCount.setText(count + "개 프로젝트");
        int width=projectGrid.getParent()==null?1100:projectGrid.getParent().getWidth();
        int cols=Math.max(1, Math.min(4, width/245));
        projectGrid.setLayout(new BorderLayout());
        JPanel tiles=new JPanel(new GridLayout(0,cols,22,24)); tiles.setOpaque(false);
        tiles.setBorder(BorderFactory.createEmptyBorder(8,2,14,2));
        if(count==0){JLabel empty=new JLabel("표시할 프로젝트가 없습니다. 검색 조건을 바꾸거나 새로고침하세요.",SwingConstants.CENTER); empty.setForeground(INK); projectGrid.add(empty,BorderLayout.CENTER);}
        else {
            for(int view=0;view<count;view++){
                int row=catalog.convertRowIndexToModel(view);
                String id=String.valueOf(catalogModel.getValueAt(row,0));
                String title=String.valueOf(catalogModel.getValueAt(row,2));
                String category=String.valueOf(catalogModel.getValueAt(row,3));
                String state=String.valueOf(catalogModel.getValueAt(row,4));
                String amount=String.valueOf(catalogModel.getValueAt(row,5));
                String deadline=String.valueOf(catalogModel.getValueAt(row,6));
                String likes=String.valueOf(catalogModel.getValueAt(row,7));
                JPanel card=new JPanel(new BorderLayout(0,10)); card.setBackground(Color.WHITE);
                card.setBorder(BorderFactory.createEmptyBorder(4,4,12,4));
                int photoWidth=Math.max(130, (width-22*(cols-1))/cols-16);
                JLabel photo=new JLabel("이미지 준비 중",SwingConstants.CENTER); photo.setOpaque(true); photo.setBackground(SURFACE); photo.setForeground(new Color(134, 134, 134)); photo.setPreferredSize(new Dimension(photoWidth,Math.min(220,photoWidth)));
                ImageIcon image=coverImages.get(id); if(image!=null){photo.setText("");photo.setIcon(scaled(image,photoWidth,Math.min(220,photoWidth)));} else photo.setText("대표 이미지 준비 중");
                card.add(photo,BorderLayout.NORTH);
                JPanel meta=new JPanel();meta.setOpaque(false);meta.setLayout(new BoxLayout(meta,BoxLayout.Y_AXIS));
                JLabel tag=new JLabel(category+"  ·  "+state);tag.setForeground(new Color(115, 115, 115));
                JLabel name=new JLabel("<html><div style='width:"+Math.max(110,photoWidth-8)+"px'>"+escapeHtml(title)+"</div></html>");name.setFont(name.getFont().deriveFont(Font.BOLD,17f));name.setForeground(INK);
                try {amount=java.text.NumberFormat.getIntegerInstance(java.util.Locale.KOREA).format(new java.math.BigDecimal(amount.replace(",","")));}catch(Exception ignored){}
                JLabel money=new JLabel("목표 "+amount+"원");money.setForeground(ACCENT);money.setFont(money.getFont().deriveFont(Font.BOLD,16f));
                JLabel foot=new JLabel("마감 "+deadline+"  ·  ♡ "+likes);foot.setForeground(new Color(115, 115, 115));foot.setFont(foot.getFont().deriveFont(12f));
                meta.add(tag);meta.add(Box.createVerticalStrut(5));meta.add(name);meta.add(Box.createVerticalStrut(8));meta.add(money);meta.add(Box.createVerticalStrut(5));meta.add(foot);card.add(meta,BorderLayout.CENTER);
                JButton open=new FlatButton("프로젝트 보기");open.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                Runnable action=()->{if(busy){homeStatus.setText("서버 응답을 기다리는 중입니다. 잠시 후 다시 선택하세요.");return;}openProject(id,title,this);};
                open.setText("자세히 보기  →"); open.addActionListener(e->action.run());card.add(open,BorderLayout.SOUTH);
                bindCardClick(card,open,action);
                tiles.add(card);
            }
            for(int i=count;i%cols!=0;i++){JPanel blank=new JPanel();blank.setOpaque(false);tiles.add(blank);}
            projectGrid.add(tiles,BorderLayout.NORTH);
        }
        projectGrid.revalidate();projectGrid.repaint();
    }

    private static void bindCardClick(Component c, JButton excluded, Runnable action){
        if(c==excluded)return;
        c.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        c.addMouseListener(new java.awt.event.MouseAdapter(){public void mouseClicked(java.awt.event.MouseEvent e){if(SwingUtilities.isLeftMouseButton(e))action.run();}});
        if(c instanceof Container parent) for(Component child:parent.getComponents())bindCardClick(child,excluded,action);
    }

    private void syncCategoryFilterOptions() {
        String current = String.valueOf(categoryFilter.getSelectedItem());
        LinkedHashSet<String> categories = new LinkedHashSet<>();
        categories.add("전체 카테고리");
        for (int r = 0; r < catalogModel.getRowCount(); r++) {
            String cat = String.valueOf(catalogModel.getValueAt(r, 3)).trim();
            if (!cat.isEmpty()) categories.add(cat);
        }
        categoryModel.removeAllElements();
        for (String cat : categories) {
            categoryModel.addElement(cat);
        }
        if (categories.contains(current)) {
            categoryFilter.setSelectedItem(current);
        } else {
            categoryFilter.setSelectedIndex(0);
        }
    }

    private static int compareNumeric(Object a, Object b) {
        try { return new java.math.BigDecimal(String.valueOf(a).replaceAll("[,원%]", "").trim()).compareTo(new java.math.BigDecimal(String.valueOf(b).replaceAll("[,원%]", "").trim())); }
        catch (NumberFormatException ex) { return String.valueOf(a).compareTo(String.valueOf(b)); }
    }

    private static boolean fundingOpen(String[] data) {
        if (data.length < 8 || !"진행중".equals(data[7])) return false;
        try {
            java.time.LocalDate today = java.time.LocalDate.now();
            return !today.isBefore(java.time.LocalDate.parse(data[5])) && !today.isAfter(java.time.LocalDate.parse(data[6]));
        } catch (java.time.DateTimeException ex) { return false; }
    }

    private void applyCatalogFilterAndSort() {
        String selectedCategory = String.valueOf(categoryFilter.getSelectedItem());
        String selectedStatus = String.valueOf(statusFilter.getSelectedItem());
        String keyword = keywordFilter.getText().trim().toLowerCase(Locale.ROOT);

        catalogSorter.setRowFilter(new RowFilter<DefaultTableModel, Integer>() {
            @Override
            public boolean include(Entry<? extends DefaultTableModel, ? extends Integer> entry) {
                String title = entry.getStringValue(2).toLowerCase(Locale.ROOT);
                String category = entry.getStringValue(3).trim();
                String statusText = entry.getStringValue(4).trim();

                if (!"전체 카테고리".equals(selectedCategory) && !selectedCategory.equals(category)) {
                    return false;
                }
                if (!"전체 상태".equals(selectedStatus) && !selectedStatus.equals(statusText)) {
                    return false;
                }
                if (!keyword.isEmpty() && !title.contains(keyword)) {
                    return false;
                }
                return true;
            }
        });

        int sortIdx = sortOption.getSelectedIndex();
        List<RowSorter.SortKey> keys = new ArrayList<>();
        switch (sortIdx) {
            case 1 -> keys.add(new RowSorter.SortKey(0, SortOrder.DESCENDING));
            case 2 -> keys.add(new RowSorter.SortKey(2, SortOrder.ASCENDING));
            case 3 -> keys.add(new RowSorter.SortKey(3, SortOrder.ASCENDING));
            case 4 -> keys.add(new RowSorter.SortKey(4, SortOrder.ASCENDING));
            case 5 -> keys.add(new RowSorter.SortKey(5, SortOrder.DESCENDING));
            case 6 -> keys.add(new RowSorter.SortKey(6, SortOrder.ASCENDING));
            case 7 -> keys.add(new RowSorter.SortKey(7, SortOrder.DESCENDING));
            default -> keys.add(new RowSorter.SortKey(0, SortOrder.ASCENDING));
        }
        catalogSorter.setSortKeys(keys);
        catalogSorter.sort();
        queueProjectGrid();
    }

    private void openAdminCenter() {
        if (!"ADMIN".equals(role)) return;
        if (busy) { status.setText("서버 처리 중입니다. 잠시 후 다시 시도하세요."); return; }
        JDialog dialog = new JDialog(this, "관리자 센터", true);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        JTabbedPane tabs = new JTabbedPane(JTabbedPane.LEFT);
        tabs.addTab("회원 관리", adminTable(dialog, 24, new String[]{"회원 번호","아이디","이름","전화번호","권한","상태"}));
        tabs.addTab("펀딩 관리", adminTable(dialog, 14, new String[]{"번호","프로젝트","상태","메이커","목표 금액","후원 금액","달성률","심사","사유","서포터 수"}));
        tabs.addTab("승인 관리", adminTable(dialog, 16, new String[]{"번호","프로젝트","카테고리","상태"}));
        JPanel adminRoot = new JPanel(new BorderLayout(0, 12));
        adminRoot.setBackground(Color.WHITE);
        adminRoot.setBorder(BorderFactory.createEmptyBorder(20, 22, 20, 22));
        JLabel adminTitle = new JLabel("ADMIN CENTER  /  운영 관리"); adminTitle.setFont(adminTitle.getFont().deriveFont(Font.BOLD, 25f)); adminTitle.setForeground(INK);
        adminRoot.add(adminTitle, BorderLayout.NORTH); adminRoot.add(tabs, BorderLayout.CENTER);
        dialog.setContentPane(adminRoot);
        dialog.setSize(1120, 650);
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
        if (!busy) refresh();
    }

    private JPanel adminTable(JDialog dialog, int type, String[] columns) {
        JPanel panel = new JPanel(new BorderLayout(12,12));
        panel.setBackground(Color.WHITE);
        panel.setBorder(BorderFactory.createEmptyBorder(22,22,22,22));
        DefaultTableModel model = new DefaultTableModel(columns,0) {
            public boolean isCellEditable(int r,int c){return false;}
        };
        JTable table = new JTable(model);
        table.setRowHeight(36);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        TableRowSorter<DefaultTableModel> sorter = new TableRowSorter<>(model);
        table.setRowSorter(sorter);
        sorter.setComparator(0, SocketDesktop::compareNumeric);
        if (type == 14) for (int c : new int[]{4,5,6,9}) sorter.setComparator(c, SocketDesktop::compareNumeric);
        JTextField search = new JTextField();
        JLabel info = new JLabel("조회 버튼을 눌러주세요.");
        Runnable load = () -> {
            if (!"ADMIN".equals(role) || !dialog.isDisplayable()) return;
            info.setText("조회 대기 중...");
            whenIdle(() -> {
                if (!dialog.isDisplayable() || !panel.isShowing() || !"ADMIN".equals(role)) return;
                request(type,type==16?"pending":"",result -> {
                    if(!dialog.isDisplayable()) return;
                    if(result.code()!=Packet.SUCCESS){info.setText(result.body());return;}
                    model.setRowCount(0);
                    String[] lines=result.body().split("\n",-1);
                    for(int i=1;i<lines.length;i++){
                        String[] cells=lines[i].split("\t",-1);
                        if(cells.length!=columns.length) continue;
                        for(int j=0;j<cells.length;j++) cells[j]=unescapeCell(cells[j]);
                        model.addRow(cells);
                    }
                    info.setText("조회 결과: "+model.getRowCount()+"건");
                });
            }, () -> info.setText("서버 처리 중입니다. 새로고침을 눌러주세요."));
        };
        JButton reload=new FlatButton("새로고침"); reload.addActionListener(e->load.run());
        JPanel top=new JPanel(new BorderLayout(8,8));
        JLabel title=new JLabel(type==24?"회원 관리":type==14?"펀딩 관리 (최근 50개)":"승인 대기 프로젝트");
        title.setFont(new Font("SansSerif",Font.BOLD,24));
        top.add(title,BorderLayout.NORTH); top.add(search,BorderLayout.CENTER); top.add(reload,BorderLayout.EAST);
        search.setToolTipText("검색어 입력");
        search.getDocument().addDocumentListener(new DocumentListener(){
            private void filter(){sorter.setRowFilter(RowFilter.regexFilter("(?iu)"+java.util.regex.Pattern.quote(search.getText())));}
            public void insertUpdate(DocumentEvent e){filter();} public void removeUpdate(DocumentEvent e){filter();} public void changedUpdate(DocumentEvent e){filter();}
        });
        JPanel actions=new JPanel(new FlowLayout(FlowLayout.RIGHT));
        String[] labels=type==24?new String[]{"상세 정보","이용 정지","정지 해제","강제 탈퇴"}:type==14?new String[]{"후원 상세"}:new String[]{"프로젝트 상세","승인","거절"};
        for(String label:labels){
            JButton b=new FlatButton(label); if(label.equals("강제 탈퇴") || label.equals("승인")) primary(b); actions.add(b);
            b.addActionListener(e->{
                if (!"ADMIN".equals(role)) return;
                if (busy) { info.setText("서버 처리 중입니다. 잠시 후 다시 시도하세요."); return; }
                int view=table.getSelectedRow(); if(view<0){JOptionPane.showMessageDialog(dialog,"항목을 선택하세요.");return;}
                int row=table.convertRowIndexToModel(view); String id=model.getValueAt(row,0).toString();
                if(label.equals("후원 상세")){openAdminFundingDialog(id,dialog);return;}
                if(label.equals("프로젝트 상세")){openProject(id,model.getValueAt(row,1).toString(),dialog);return;}
                if(label.equals("상세 정보")){
                    StringBuilder text=new StringBuilder(); for(int i=0;i<columns.length;i++)text.append(columns[i]).append(": ").append(model.getValueAt(row,i)).append("\n");
                    JOptionPane.showMessageDialog(dialog,text.toString());return;
                }
                String body; int op;
                if(type==24){
                    if("ADMIN".equals(model.getValueAt(row,4)) || "WITHDRAWN".equals(model.getValueAt(row,5))){JOptionPane.showMessageDialog(dialog,"변경할 수 없는 회원입니다.");return;}
                    String state=label.equals("이용 정지")?"SUSPENDED":label.equals("정지 해제")?"ACTIVE":"WITHDRAWN";
                    body=id+"\t"+state;op=25;
                }else{
                    String reason="";
                    if(label.equals("거절")){reason=JOptionPane.showInputDialog(dialog,"거절 사유");if(reason==null||reason.isBlank()||reason.matches("(?s).*[\\t\\r\\n].*"))return;}
                    body=id+"\t"+label+"\t"+reason;op=13;
                }
                if(JOptionPane.showConfirmDialog(dialog,model.getValueAt(row,1)+" : "+label+" 처리하시겠습니까?","확인",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION)return;
                request(op,body,result->{JOptionPane.showMessageDialog(dialog,result.body());if(result.code()==Packet.SUCCESS && dialog.isDisplayable())load.run();});
            });
        }
        JPanel bottom=new JPanel(new BorderLayout());bottom.add(info,BorderLayout.WEST);bottom.add(actions,BorderLayout.EAST);
        panel.add(top,BorderLayout.NORTH);panel.add(new JScrollPane(table),BorderLayout.CENTER);panel.add(bottom,BorderLayout.SOUTH);
        panel.addHierarchyListener(e->{if((e.getChangeFlags() & java.awt.event.HierarchyEvent.SHOWING_CHANGED)!=0 && panel.isShowing())SwingUtilities.invokeLater(load);});
        return panel;
    }

    private void menu() {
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

    private void button(String title, Runnable action) {
        button(title, null, action);
    }

    private void button(String title, String subtitle, Runnable action) {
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

    private void showLoginDialog() {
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

    private void row(String label, JComponent component) {
        JPanel r = new JPanel(new BorderLayout(10, 0));
        r.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));

        JLabel l = new JLabel(label);
        l.setPreferredSize(new Dimension(role.isEmpty() ? 90 : 155, 26));

        r.add(l, BorderLayout.WEST);
        r.add(component);
        int rowHeight = "projectImagePreview".equals(component.getName()) ? 190 : 42;
        r.setMaximumSize(new Dimension(Integer.MAX_VALUE, rowHeight));
        r.setPreferredSize(new Dimension(0, rowHeight));
        form.add(r);
    }

    private void field(String label, JComponent c) {
        fields.add(c);
        row(label, c);
    }

    private void reward() {
        form.add(new JSeparator());

        for (String label : new String[]{"리워드명", "설명", "필요 금액", "수량 (무제한은 0)"}) {
            field(label, new JTextField());
        }

        JTextField encoded = new JTextField();
        fields.add(encoded);

        JButton choose = new FlatButton("사진 선택 (JPG/PNG)");

        choose.addActionListener(e -> {
            if (busy) return;

            JFileChooser picker = new JFileChooser();
            picker.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("JPG / PNG", "jpg", "jpeg", "png"));

            if (picker.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;

            try (var input = java.nio.file.Files.newInputStream(picker.getSelectedFile().toPath())) {
                byte[] bytes = input.readNBytes(2 * 1024 * 1024 + 1);

                if (bytes.length > 2 * 1024 * 1024) {
                    throw new IOException("리워드 사진은 2 MiB 이하로 선택하세요.");
                }

                if (bytes.length == 0 || new ImageIcon(bytes).getIconWidth() <= 0) {
                    throw new IOException("사진을 읽을 수 없습니다.");
                }

                encoded.setText(java.util.Base64.getEncoder().encodeToString(bytes));
                choose.setText(picker.getSelectedFile().getName());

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

    private record MyPageMenu(String title, JComponent view, Runnable onShow) {}

    private static String formatAddressSummary(String[] profileData) {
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

    private static String cleanCell(String v) {
        if (v == null) return "";
        String s = v.trim();
        return "null".equalsIgnoreCase(s) ? "" : s;
    }

    private void openSupporterAddressDialog(Window owner, String[] profileData, Runnable onSaved) {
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

    private void openMyPageDialog() {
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
        infoView.add(new JScrollPane(infoGrid), BorderLayout.CENTER);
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
        editView.add(new JScrollPane(profileForm), BorderLayout.CENTER);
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
                new Object[]{"구분", "프로젝트명", "세부 내용", "금액/상태", "일시/비고", "PROJECT_ID", "FUNDING_ID", "REVIEW_ALLOWED"}, 0
        ) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        };
        JTable usageTable = myPageTable(usageModel);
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

        usagePanel.add(new JScrollPane(usageTable), BorderLayout.CENTER);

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
                usageCancelAction.setEnabled(!fundingId.isBlank() && amountOrState.contains("후원완료"));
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
                                fundId, cells.length > 8 ? cells[8] : "0"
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
            if (!projId.isBlank()) openReviewDialog(dialog, projId);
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
        historyPanel.add(new JScrollPane(historyTable), BorderLayout.CENTER);
        JButton writeReview = new FlatButton("선택한 프로젝트 리뷰 작성");
        writeReview.setEnabled(false);
        historyTable.getSelectionModel().addListSelectionListener(e ->
        {
            int row = historyTable.getSelectedRow();
            int col = historyModel.findColumn("review_allowed");
            writeReview.setEnabled(!e.getValueIsAdjusting() && row >= 0 && col >= 0 && "1".equals(String.valueOf(historyModel.getValueAt(historyTable.convertRowIndexToModel(row), col))));
        });
        writeReview.addActionListener(e -> {
            int selectedViewRow = historyTable.getSelectedRow();
            if (selectedViewRow < 0) return;
            int selectedModelRow = historyTable.convertRowIndexToModel(selectedViewRow);
            int idColumn = historyModel.findColumn("project_id");
            if (idColumn < 0) return;
            String projectId = String.valueOf(historyModel.getValueAt(selectedModelRow, idColumn));
            openReviewDialog(dialog, projectId);
        });
        JPanel historyBottom = new JPanel(new BorderLayout(8, 8));
        JLabel historyStatus = new JLabel(" ");
        historyBottom.add(historyStatus, BorderLayout.CENTER);
        JButton cancelFunding = new FlatButton("후원 취소");
        cancelFunding.setEnabled(false);
        historyTable.getSelectionModel().addListSelectionListener(e -> {
            int row = historyTable.getSelectedRow();
            cancelFunding.setEnabled(row >= 0 && historyModel.findColumn("funding_id") >= 0
                    && "후원완료".equals(String.valueOf(historyModel.getValueAt(historyTable.convertRowIndexToModel(row), 5))));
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
                if (historyTable.getColumnModel().getColumnCount() == 9) historyTable.removeColumn(historyTable.getColumnModel().getColumn(8));
                if (historyTable.getColumnModel().getColumnCount() == 8) {
                    historyTable.removeColumn(historyTable.getColumnModel().getColumn(7));
                    historyTable.removeColumn(historyTable.getColumnModel().getColumn(6));
                }
                if (historyTable.getColumnModel().getColumnCount() == 6) {
                    int[] widths = {280, 220, 85, 145, 170, 100};
                    for (int i = 0; i < widths.length; i++)
                        historyTable.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
                }
                historyStatus.setText(historyModel.getRowCount() == 0 ? "후원 내역이 없습니다." : "총 " + historyModel.getRowCount() + "건의 후원 내역");
            }), () -> historyStatus.setText("다른 요청을 처리 중입니다. 잠시 후 [내 후원 내역]을 다시 눌러 주세요."));
        };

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
        likePanel.add(new JScrollPane(likeTable), BorderLayout.CENTER);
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

    private void whenIdle(Runnable action, Runnable gaveUp) {
        whenIdle(action, gaveUp, 25);
    }

    private void whenIdle(Runnable action, Runnable gaveUp, int triesLeft) {
        if (!busy) { action.run(); return; }
        if (triesLeft <= 0) { gaveUp.run(); return; }
        Timer retry = new Timer(200, e -> whenIdle(action, gaveUp, triesLeft - 1));
        retry.setRepeats(false);
        retry.start();
    }

    private JLabel myPageSectionTitle(String text) {
        JLabel label = new JLabel(text);
        label.setFont(label.getFont().deriveFont(Font.BOLD, 19f));
        return label;
    }

    private JTable myPageTable(DefaultTableModel model) {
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

    private static String roleName(String role) {
        return switch (role) {
            case "SUPPORTER" -> "서포터";
            case "MAKER" -> "메이커";
            case "ADMIN" -> "관리자";
            default -> role;
        };
    }

    private static String unescapeCell(String value) {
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

    private void openReviewDialog(JDialog owner, String projectId) {
        if (!"SUPPORTER".equals(role)) {
            JOptionPane.showMessageDialog(owner, "서포터 계정에서만 리뷰를 작성할 수 있습니다.");
            return;
        }
        JDialog reviewDialog = new JDialog(owner, "프로젝트 리뷰 작성", Dialog.ModalityType.APPLICATION_MODAL);
        reviewDialog.setSize(480, 330);
        reviewDialog.setLocationRelativeTo(owner);
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBorder(BorderFactory.createEmptyBorder(18, 18, 18, 18));
        JPanel top = new JPanel(new GridLayout(2, 2, 8, 8));
        top.add(new JLabel("프로젝트 번호"));
        top.add(new JLabel(projectId));
        top.add(new JLabel("별점"));
        JComboBox<Integer> rating = new JComboBox<>(new Integer[]{5, 4, 3, 2, 1});
        top.add(rating);
        JTextArea content = new JTextArea(6, 30);
        content.setLineWrap(true);
        content.setWrapStyleWord(true);
        JScrollPane contentScroll = new JScrollPane(content);
        contentScroll.setBorder(BorderFactory.createTitledBorder("리뷰 내용"));
        JButton save = new FlatButton("리뷰 등록");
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
                    JOptionPane.showMessageDialog(reviewDialog, "리뷰가 등록되었습니다.");
                    reviewDialog.dispose();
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

    private JPanel infoCard(String title, String description) {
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

    private void updateHomePreview() {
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

    private void loadExistingProjectImage(String projectId, JButton chooseBtn, JLabel preview) {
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

    private void page(int t) {
        type = t;
        projectImage = null;

        entrySwitch.setVisible(t == 11);
        submit.setVisible(t != 0);
        entrySwitch.setText(t == 1 ? "회원가입" : "로그인으로");

        split.setResizeWeight(t == 1 || t == 11 ? 0 : .52);
        split.setDividerLocation(t == 1 ? 106 : t == 11 ? 184 : 290);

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
                editImgPreview.setBackground(new Color(249, 249, 249));
                editImgPreview.setForeground(new Color(117, 117, 117));
                editImgPreview.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(new Color(216, 216, 216)),
                        BorderFactory.createEmptyBorder(6, 6, 6, 6)
                ));

                editChooseBtnRef = chooseEditImg;
                editPreviewRef = editImgPreview;

                final JButton fChoose = chooseEditImg;
                final JLabel fPreview = editImgPreview;

                chooseEditImg.addActionListener(e -> {
                    if (busy) return;
                    JFileChooser picker = new JFileChooser();
                    picker.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("JPG / PNG", "jpg", "jpeg", "png"));
                    if (picker.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
                    try (var input = java.nio.file.Files.newInputStream(picker.getSelectedFile().toPath())) {
                        byte[] bytes = input.readNBytes(10 * 1024 * 1024 + 1);
                        if (bytes.length > 10 * 1024 * 1024) {
                            throw new IOException("사진은 10 MiB 이하로 줄여 주세요.");
                        }
                        ImageIcon icon = new ImageIcon(bytes);
                        if (icon.getIconWidth() <= 0 || icon.getIconHeight() <= 0) {
                            throw new IOException("사진 파일을 읽을 수 없습니다.");
                        }
                        projectImage = java.util.Base64.getEncoder().encodeToString(bytes);
                        fChoose.setText(picker.getSelectedFile().getName() + " (교체 예정)");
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

        if (t == 2) {
            JButton choose = new FlatButton("대표 사진 선택 (JPG/PNG)");

            JLabel imagePreview = new JLabel("선택한 대표 사진이 여기에 표시됩니다.", SwingConstants.CENTER);
            imagePreview.setName("projectImagePreview");
            imagePreview.setPreferredSize(new Dimension(240, 170));
            imagePreview.setMinimumSize(new Dimension(240, 170));
            imagePreview.setOpaque(true);
            imagePreview.setBackground(new Color(249, 249, 249));
            imagePreview.setForeground(new Color(117, 117, 117));
            imagePreview.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(new Color(216, 216, 216)),
                    BorderFactory.createEmptyBorder(6, 6, 6, 6)
            ));

            choose.addActionListener(e -> {
                if (busy) return;

                JFileChooser picker = new JFileChooser();
                picker.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("JPG / PNG", "jpg", "jpeg", "png"));

                if (picker.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;

                try (var input = java.nio.file.Files.newInputStream(picker.getSelectedFile().toPath())) {
                    byte[] bytes = input.readNBytes(10 * 1024 * 1024 + 1);

                    if (bytes.length > 10 * 1024 * 1024) {
                        throw new IOException("사진은 10 MiB 이하로 줄여 주세요.");
                    }

                    ImageIcon icon = new ImageIcon(bytes);

                    if (icon.getIconWidth() <= 0 || icon.getIconHeight() <= 0) {
                        throw new IOException("사진 파일을 읽을 수 없습니다.");
                    }

                    projectImage = java.util.Base64.getEncoder().encodeToString(bytes);
                    choose.setText(picker.getSelectedFile().getName());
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
        if (t == 0) {
            mainSplit.setLeftComponent(null);
            mainSplit.setRightComponent(null);
            centerContent.add(catalogPanel, BorderLayout.CENTER);
        } else {
            mainSplit.setLeftComponent(catalogPanel);
            mainSplit.setRightComponent(work);
            mainSplit.setResizeWeight(.52);
            mainSplit.setDividerSize(0);
            mainSplit.setEnabled(false);
            centerContent.add(mainSplit, BorderLayout.CENTER);
            SwingUtilities.invokeLater(() -> {
                if (type == t && mainSplit.getParent() == centerContent) {
                    mainSplit.setDividerLocation(.52);
                    split.setDividerLocation(t == 11 ? 184 : 290);
                }
            });
            split.setEnabled(true);
            split.setDividerSize(8);
            split.setLeftComponent(new JScrollPane(form));
            split.setRightComponent(new JScrollPane(output));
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

    private String value(JComponent c) {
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

    private void send() {
        if (busy) return;

        int t = type;
        var values = new ArrayList<String>();

        for (var c : fields) values.add(value(c));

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

            if ((t == 7 || t == 8 || t == 9 || t == 12) && type != t) return;
            if (t == 9 && p.code() == Packet.SUCCESS) {
                render(p, requestType);
                page(9);
                JOptionPane.showMessageDialog(this, p.body());
                return;
            }
            render(p, requestType);

            if (t == 7 && p.code() == Packet.SUCCESS) { page(7); JOptionPane.showMessageDialog(this, p.body()); }
            if (t == 1 || (p.code() == Packet.SUCCESS && (t == 2 || t == 7 || t == 13))) {
                refresh();
            }
        });
    }

    private void request(int t, String body, java.util.function.Consumer<Packet> callback) {
        if (busy) return;

        busy = true;
        submit.setEnabled(false);
        status.setText("서버 응답을 기다리는 중…");

        new SwingWorker<Packet, Void>() {
            protected Packet doInBackground() throws Exception {
                try {
                    if (socket == null) {
                        socket = new Socket();
                        socket.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 4000);
                        socket.setSoTimeout(120000);
                        in = new DataInputStream(socket.getInputStream());
                        out = new DataOutputStream(socket.getOutputStream());
                    }

                    long started = System.nanoTime();
                    System.out.printf("[CLIENT -> SERVER] TYPE=0x%04X CODE=0x0000 LENGTH=%d%n", t, body.getBytes(java.nio.charset.StandardCharsets.UTF_8).length);
                    new Packet(t, Packet.REQUEST, body).write(out);
                    Packet p = Packet.read(in);
                    if(p != null) System.out.printf("[SERVER -> CLIENT] TYPE=0x%04X CODE=0x%04X LENGTH=%d RESULT=%s TIME=%.2f ms%n", p.type(), p.code(), p.body().getBytes(java.nio.charset.StandardCharsets.UTF_8).length, p.code()==Packet.SUCCESS?"SUCCESS":"ERROR", (System.nanoTime()-started)/1e6);

                    if (p == null || p.type() != t) {
                        throw new IOException("서버 연결이 종료되었거나 응답 형식이 다릅니다.");
                    }

                    return p;

                } catch (IOException e) {
                    System.err.println("[CLIENT ERROR] " + e.getClass().getSimpleName());
                    disconnect();
                    throw e;
                }
            }

            protected void done() {
                busy = false;
                submit.setEnabled(true);

                try {
                    callback.accept(get());
                } catch (Exception e) {
                    role = "";
                    name = "";
                    menu();
                    page(0);
                    status.setText("연결 오류: 서버 실행 상태와 포트를 확인한 뒤 다시 시도하세요.");
                }
            }
        }.execute();
    }

    private void refresh() {
        request(16, pending.isSelected() && role.equals("ADMIN") ? "pending" : "", p -> {
            coverImages.clear();
            catalogModel.setRowCount(0);

            if (p.code() != Packet.SUCCESS) {
                syncCategoryFilterOptions();
                applyCatalogFilterAndSort();
                status.setText(p.body());
                return;
            }

            String[] lines = p.body().split("\n");

            for (int i = 1; i < lines.length; i++) {
                String[] cells = lines[i].split("\t", -1);
                if (cells.length >= 4) {
                    catalogModel.addRow(new Object[]{cells[0], null, unescapeCell(cells[1]), unescapeCell(cells[2]), cells[3], cells.length > 4 ? cells[4] : "0", cells.length > 5 ? cells[5] : "", cells.length > 6 ? cells[6] : "0"});
                }
            }

            syncCategoryFilterOptions();
            applyCatalogFilterAndSort();
            status.setText("프로젝트 " + catalog.getRowCount() + "개 표시 (전체 " + catalogModel.getRowCount() + "개)");
            if (type == 0 && catalog.getRowCount() > 0 && catalog.getSelectedRow() < 0) catalog.setRowSelectionInterval(0, 0);
            updateHomePreview();
            loadCatalogImages(0);
        });
    }

    private void loadCatalogImages(int modelRow) {
        if (modelRow >= catalogModel.getRowCount()) return;
        String projectId = String.valueOf(catalogModel.getValueAt(modelRow, 0));
        request(18, projectId, result -> {
            if (result.code() == Packet.SUCCESS) {
                try {
                    ImageIcon image = new ImageIcon(java.util.Base64.getDecoder().decode(result.body()));
                    if (image.getIconWidth() > 0 && image.getIconHeight() > 0) {
                        coverImages.put(projectId, scaled(image, 640, 420));
                        catalogModel.setValueAt(scaled(image, 126, 96), modelRow, 1);
                    }
                } catch (IllegalArgumentException ignored) {}
            }
            loadCatalogImages(modelRow + 1);
        });
    }

    private void submitAdminReview(JDialog owner, String id, String action) {
        if (!"ADMIN".equals(role)) return;
        if (busy) {
            JOptionPane.showMessageDialog(owner, "서버 응답을 기다린 후 다시 시도하세요.");
            return;
        }
        String reason = "";
        if ("거절".equals(action)) {
            reason = JOptionPane.showInputDialog(owner, "거절 사유를 입력하세요.");
            if (reason == null) return;
            reason = reason.strip();
            if (reason.isBlank() || reason.indexOf('\t') >= 0 || reason.indexOf('\n') >= 0 || reason.indexOf('\r') >= 0) {
                JOptionPane.showMessageDialog(owner, "거절 사유를 한 줄로 입력하세요.");
                return;
            }
        }
        if (JOptionPane.showConfirmDialog(owner, action + " 처리하시겠습니까?", "프로젝트 심사", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        if (busy || !"ADMIN".equals(role)) return;
        request(13, id + "\t" + action + "\t" + reason, result -> {
            JOptionPane.showMessageDialog(owner, result.body());
            if (result.code() == Packet.SUCCESS) {
                owner.dispose();
                refresh();
            }
        });
    }

    private void openAdminFundingDialog(String id, Window owner) {
        if (!"ADMIN".equals(role)) return;
        if (busy) {
            JOptionPane.showMessageDialog(owner, "서버 응답을 기다린 후 다시 시도하세요.");
            return;
        }
        request(14, id, result -> {
            if (result.code() != Packet.SUCCESS) {
                JOptionPane.showMessageDialog(owner, result.body());
                return;
            }
            JDialog dialog = new JDialog(owner, id.isEmpty() ? "전체 펀딩 현황" : "프로젝트 펀딩 현황", Dialog.ModalityType.MODELESS);
            dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
            JPanel content = new JPanel();
            content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
            render(result, 14, content);
            dialog.setContentPane(new JScrollPane(content));
            dialog.setSize(1050, 520);
            dialog.setLocationRelativeTo(owner);
            dialog.setVisible(true);
        });
    }

    private String selected() {
        int viewRow = catalog.getSelectedRow();

        if (viewRow < 0) {
            status.setText("목록에서 프로젝트를 선택하세요.");
            return null;
        }

        int modelRow = catalog.convertRowIndexToModel(viewRow);
        return String.valueOf(catalogModel.getValueAt(modelRow, 0));
    }

    private void openProject() {
        if (busy) return;

        int viewRow = catalog.getSelectedRow();
        String id = selected();
        if (id == null || viewRow < 0) return;

        int modelRow = catalog.convertRowIndexToModel(viewRow);
        String titleText = String.valueOf(catalogModel.getValueAt(modelRow, 2));
        openProject(id, titleText, null);
    }

    private void openProject(String id, String titleText, Component failureOwner) {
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

            Color ink = new Color(39, 39, 39);
            Color muted = new Color(119, 119, 119);
            Color line = new Color(233, 233, 233);
            Color soft = new Color(248, 248, 248);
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

            Socket detailSession = socket;
            likeButton.addActionListener(likeEvent -> {
                likeButton.setEnabled(false);
                Timer timer = new Timer(100, null);
                timer.addActionListener(event -> {
                    if (!dialog.isDisplayable() || socket != detailSession || !"SUPPORTER".equals(role)) {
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
                fundingAmount.setFont(fundingAmount.getFont().deriveFont(Font.BOLD, 24f));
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
                progress.setBackground(new Color(238, 238, 238));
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
                        boolean alreadyBacked = backedRewardIds.contains(rewardId) || backedProjectIds.contains(id.trim());

                        JButton fundButton = new FlatButton(alreadyBacked ? "추가 후원하기" : "이 리워드 후원하기");
                        primary(fundButton);
                        fundButton.setEnabled("SUPPORTER".equals(role) && fundingOpen(currentProject[0]));
                        fundButton.setToolTipText(
                                role.isEmpty() ? "후원하려면 먼저 로그인하세요."
                                        : !"SUPPORTER".equals(role) ? "후원자 계정으로만 후원할 수 있습니다."
                                        : alreadyBacked ? "이미 후원한 리워드에 추가로 후원합니다." : "선택한 리워드를 후원합니다."
                        );

                        refreshFundButtons.add(() -> {
                            boolean nowBacked = backedRewardIds.contains(rewardId) || backedProjectIds.contains(id.trim());
                            fundButton.setText(nowBacked ? "추가 후원하기" : "이 리워드 후원하기");
                            fundButton.setEnabled("SUPPORTER".equals(role) && fundingOpen(currentProject[0]));
                        });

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
                            boolean isAdditional = backedRewardIds.contains(rewardId) || backedProjectIds.contains(id.trim());
                            String prompt = (currentAddrText.isEmpty() ? "" : "배송지: " + currentAddrText + "\n\n")
                                    + (isAdditional
                                    ? "이미 후원하신 리워드입니다. 추가로 후원할 수량을 입력하세요."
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
                                fundButton.setEnabled("SUPPORTER".equals(role) && fundingOpen(currentProject[0]));
                                if (result.code() == Packet.SUCCESS) {
                                    backedRewardIds.add(rewardId);
                                    backedProjectIds.add(id.trim());
                                    fundButton.setText("추가 후원하기");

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

            JScrollPane rewardScroll = new JScrollPane(rewardAndReviews);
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
                        if (!dialog.isDisplayable() || socket != detailSession || !"SUPPORTER".equals(role)) {
                            historyTimer.stop();
                            return;
                        }
                        if (busy) return;
                        historyTimer.stop();

                        request(10, "", historyRes -> {
                            if (!dialog.isDisplayable()) return;
                            if (historyRes.code() == Packet.SUCCESS && historyRes.body() != null && !historyRes.body().isBlank()) {
                                String[] hLines = historyRes.body().split("\n", -1);
                                for (int idx = 1; idx < hLines.length; idx++) {
                                    if (hLines[idx].isBlank()) continue;
                                    String[] cols = hLines[idx].split("\t", -1);
                                    if (cols.length >= 1) backedProjectIds.add(cols[0].trim());
                                    if (cols.length >= 2) backedRewardIds.add(cols[1].trim());
                                    if (cols.length >= 7) {
                                        backedProjectIds.add(cols[6].trim());
                                        backedProjectIds.add(cols[cols.length - 1].trim());
                                    }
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
                    if (!dialog.isDisplayable() || socket != detailSession) return;

                    request(23, id, reviewRes -> {
                        if (!dialog.isDisplayable()) return;
                        showReviews.accept(reviewRes);

                        request(18, id, res -> {
                            if (!dialog.isDisplayable()) return;

                            if (res.code() != Packet.SUCCESS) {
                                hero.setText("대표 이미지를 불러오지 못했습니다.");
                            } else {
                                try {
                                    ImageIcon icon = new ImageIcon(java.util.Base64.getDecoder().decode(res.body()));
                                    if (icon.getIconWidth() > 0 && icon.getIconHeight() > 0) {
                                        hero.setText("");
                                        hero.setIcon(scaled(icon, 440, 440));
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
                    if (!dialog.isDisplayable() || socket != detailSession) return;
                    ratingLabel.setText("★ 리뷰 조회 실패");
                    hero.setText("대표 이미지 조회 실패");
                });
            };

            reloadDetailRef[0] = () -> {
                if (!dialog.isDisplayable()) return;
                Timer detailTimer = new Timer(100, null);
                detailTimer.addActionListener(event -> {
                    if (!dialog.isDisplayable() || socket != detailSession) {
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

    private String stars(double rating) {
        int full = (int) Math.round(Math.max(0, Math.min(5, rating)));
        return "★".repeat(full) + "☆".repeat(5 - full);
    }

    private JPanel reviewCard(String writer, int rating, String content, String date, Color ink, Color muted, Color line) {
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

    private JLabel reviewMessage(String text, Color muted) {
        JLabel label = new JLabel(text);
        label.setForeground(muted);
        label.setFont(label.getFont().deriveFont(14f));
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        label.setBorder(BorderFactory.createEmptyBorder(4, 2, 4, 2));
        return label;
    }

    private JPanel infoChip(String value, Color background, Color foreground) {
        JPanel chip = new JPanel(new FlowLayout(FlowLayout.LEFT, 9, 5));
        chip.setBackground(background);
        JLabel label = new JLabel(escapeHtml(value));
        label.setForeground(foreground);
        label.setFont(label.getFont().deriveFont(Font.BOLD, 12f));
        chip.add(label);
        return chip;
    }

    private JPanel metricBox(String label, String value, Color background, Color foreground, Color muted) {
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

    private String escapeHtml(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("\n", "<br>");
    }

    private String formatMoney(String value) {
        try {
            java.text.DecimalFormat formatter = new java.text.DecimalFormat("#,##0.##");
            return formatter.format(new java.math.BigDecimal(value));
        } catch (Exception e) {
            return value;
        }
    }

    private void loadRewardImages(JDialog dialog, String project, ArrayList<String> ids, ArrayList<JLabel> photos, int index) {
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

    private ImageIcon scaled(ImageIcon source, int width, int height) {
        double ratio = Math.min((double) width / source.getIconWidth(), (double) height / source.getIconHeight());
        return new ImageIcon(source.getImage().getScaledInstance(
                Math.max(1, (int) (source.getIconWidth() * ratio)),
                Math.max(1, (int) (source.getIconHeight() * ratio)),
                Image.SCALE_SMOOTH
        ));
    }

    private void appendFundingHistory(String body) {
        output.add(new JSeparator());
        JLabel title = new JLabel("내 후원 내역");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 17f));
        output.add(title);

        if (body == null || body.isBlank()) {
            output.add(new JLabel("후원 내역이 없습니다."));
            output.revalidate();
            output.repaint();
            return;
        }

        if (body.startsWith("후원 내역은 후원자 계정")) {
            output.add(new JLabel(body));
            output.revalidate();
            output.repaint();
            return;
        }

        String[] lines = body.split("\\n", -1);
        if (lines.length == 0 || lines[0].isBlank()) {
            output.add(new JLabel("후원 내역이 없습니다."));
            output.revalidate();
            output.repaint();
            return;
        }

        DefaultTableModel model = new DefaultTableModel(lines[0].split("\\t", -1), 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        for (int i = 1; i < lines.length; i++) {
            if (!lines[i].isBlank()) model.addRow(lines[i].split("\\t", -1));
        }
        JTable table = new JTable(model);
        table.setRowHeight(25);
        table.setAutoCreateRowSorter(true);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        for (int j = 0; j < table.getColumnCount(); j++) {
            table.getColumnModel().getColumn(j).setPreferredWidth(
                    Math.max(115, table.getColumnName(j).length() * 10));
        }
        JScrollPane scroll = new JScrollPane(table);
        scroll.setPreferredSize(new Dimension(570, Math.min(240, 58 + 25 * model.getRowCount())));
        output.add(scroll);
        if (model.getRowCount() == 0) output.add(new JLabel("후원 내역이 없습니다."));
        output.revalidate();
        output.repaint();
    }

    private void disconnect() {
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ignored) {}
        }

        socket = null;
    }

    private record MakerProject(String id, String title, String category, String state, String[] editFields, String approval) {
        @Override public String toString() { return title + " · " + category + " · " + state + (approval.isBlank() ? "" : " · 심사: " + approval); }
    }

    private void loadMakerProjects(JComboBox<MakerProject> choices) {
        loadMakerProjects(choices, null, null);
    }

    private void loadMakerProjects(JComboBox<MakerProject> choices, JButton chooseBtn, JLabel preview) {
        if (busy) { status.setText("요청 처리 중입니다. 목록 새로고침을 눌러 주세요."); return; }
        int pageType = type;
        request(12, "", p -> {
            if (type != pageType || fields.isEmpty() || fields.get(0) != choices) return;
            if (p.code() != Packet.SUCCESS) { status.setText(p.body()); JOptionPane.showMessageDialog(this, "프로젝트 목록 조회 실패: " + p.body() + "\n서버도 최신 코드로 재실행했는지 확인하세요."); return; }
            choices.removeAllItems();
            String[] lines = p.body().split("\n");
            for (int i = 1; i < lines.length; i++) {
                String[] d = lines[i].split("\t", -1);
                if (d.length < 9) continue;
                for (int j = 0; j < d.length; j++) d[j] = unescapeCell(d[j]);

                choices.addItem(new MakerProject(d[0], d[1], d[2], d[3], new String[]{d[1], d[2], d[4], d[5], d[6], d[7]}, d[8]));
            }
            status.setText(choices.getItemCount() == 0 ? "등록된 프로젝트가 없습니다." : "프로젝트 이름을 선택하세요.");
            if (choices.getItemCount() == 0) {
                JOptionPane.showMessageDialog(this, "등록된 프로젝트가 없거나 목록 응답 형식이 다릅니다. 서버 버전과 로그인 계정을 확인하세요.");
            } else if (pageType == 7 && chooseBtn != null && preview != null) {
                MakerProject first = (MakerProject) choices.getSelectedItem();
                if (first != null) loadExistingProjectImage(first.id(), chooseBtn, preview);
            }
        });
    }

    private String makerDisplay(String key, String value) {
        if (value.isBlank() || value.equals("null")) return key.equals("remaining_quantity") || key.equals("total_quantity") ? "무제한" : "—";
        try {
            if (key.equals("target_amount") || key.equals("pledged_amount") || key.equals("funding_amount"))
                return new java.text.DecimalFormat("#,##0.##").format(new java.math.BigDecimal(value)) + "원";
            if (key.equals("achievement_pct")) return value + "%";
        } catch (NumberFormatException ignored) { }
        return value;
    }

    private void renderMakerStatus(String body, JPanel target) {
        var labels = java.util.Map.ofEntries(
                java.util.Map.entry("project_name", "프로젝트명"), java.util.Map.entry("project_status", "진행 상태"),
                java.util.Map.entry("maker", "메이커"), java.util.Map.entry("target_amount", "목표 금액"),
                java.util.Map.entry("pledged_amount", "누적 후원 금액"), java.util.Map.entry("achievement_pct", "달성률"),
                java.util.Map.entry("approval", "심사 상태"), java.util.Map.entry("reason", "심사 사유"),
                java.util.Map.entry("reward_name", "리워드명"), java.util.Map.entry("total_quantity", "전체 수량"),
                java.util.Map.entry("remaining_quantity", "남은 수량"), java.util.Map.entry("pledged_quantity", "후원 수량"),
                java.util.Map.entry("quantity", "수량"), java.util.Map.entry("funding_amount", "후원 금액"),
                java.util.Map.entry("funding_status", "후원 상태"),
                java.util.Map.entry("supporter_name", "서포터"), java.util.Map.entry("recipient_name", "수령인"),
                java.util.Map.entry("recipient_phone", "수령인 연락처"), java.util.Map.entry("shipping_address", "배송지"));
        String[] titles = {"프로젝트 요약", "리워드별 현황", "최근 후원 내역 (최대 50건)"};
        String[] blocks = body.split("\n\n");
        for (int b = 0; b < Math.min(blocks.length, titles.length); b++) {
            String[] lines = blocks[b].split("\n");
            String[] keys = lines[0].split("\t", -1);
            JLabel heading = new JLabel(titles[b]);
            heading.setFont(heading.getFont().deriveFont(Font.BOLD, 16f));
            target.add(heading);
            if (lines.length < 2) { target.add(new JLabel("조회 결과가 없습니다.")); continue; }
            if (b == 0) {
                String[] data = lines[1].split("\t", -1);
                for (int j = 0; j < Math.min(keys.length, data.length); j++) {
                    if (!labels.containsKey(keys[j])) continue;
                    target.add(infoCard(labels.get(keys[j]), makerDisplay(keys[j], data[j])));
                    if (keys[j].equals("achievement_pct")) {
                        JProgressBar progress = new JProgressBar(0, 100);
                        try { progress.setValue(Math.max(0, Math.min(100, new java.math.BigDecimal(data[j]).intValue()))); } catch (NumberFormatException ignored) { }
                        progress.setStringPainted(true); progress.setString(makerDisplay(keys[j], data[j]));
                        target.add(progress);
                    }
                }
            } else {
                var indices = new ArrayList<Integer>();
                var columns = new ArrayList<String>();
                for (int j = 0; j < keys.length; j++) if (labels.containsKey(keys[j])) { indices.add(j); columns.add(labels.get(keys[j])); }
                var model = new DefaultTableModel(columns.toArray(), 0) { public boolean isCellEditable(int r, int c) { return false; } };
                for (int i = 1; i < lines.length; i++) {
                    String[] data = lines[i].split("\t", -1);
                    var values = new ArrayList<String>();
                    for (int j : indices) values.add(makerDisplay(keys[j], j < data.length ? data[j] : ""));
                    model.addRow(values.toArray());
                }
                JTable table = new JTable(model); table.setRowHeight(30); table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
                for (int j = 0; j < table.getColumnCount(); j++) table.getColumnModel().getColumn(j).setPreferredWidth(columns.get(j).equals("배송지") ? 320 : 115);
                JScrollPane scroll = new JScrollPane(table); scroll.setPreferredSize(new Dimension(450, Math.min(220, 55 + 30 * model.getRowCount()))); target.add(scroll);
            }
            target.add(Box.createVerticalStrut(12));
        }
    }

    private void render(Packet p, int t) {
        render(p, t, output);
    }

    private void render(Packet p, int t, JPanel output) {
        output.removeAll();

        boolean ok = p.code() == Packet.SUCCESS;
        status.setText(ok ? "요청 완료" : "요청 실패 · " + String.format("CODE 0x%04X", p.code()));

        if (ok && t == 12) {
            renderMakerStatus(p.body(), output);
        } else if (ok && (t == 3 || t == 10 || t == 14 || t == 15)) {
            for (String block : p.body().split("\n\n")) {
                String[] lines = block.split("\n");

                var model = new DefaultTableModel(lines[0].split("\t", -1), 0) {
                    @Override
                    public boolean isCellEditable(int r, int c) {
                        return false;
                    }
                };

                for (int i = 1; i < lines.length; i++) {
                    model.addRow(lines[i].split("\t", -1));
                }

                JTable table = new JTable(model);
                table.setRowHeight(25);
                table.setAutoCreateRowSorter(true);
                if (t == 14) {
                    @SuppressWarnings("unchecked") TableRowSorter<DefaultTableModel> numericSorter = (TableRowSorter<DefaultTableModel>) table.getRowSorter();
                    for (String key : new String[]{"project_id", "target_amount", "pledged_amount", "achievement_pct", "supporter_count", "funding_amount", "quantity"}) {
                        int col = model.findColumn(key);
                        if (col >= 0) numericSorter.setComparator(col, SocketDesktop::compareNumeric);
                    }
                }
                table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);

                for (int j = 0; j < table.getColumnCount(); j++) {
                    table.getColumnModel().getColumn(j).setPreferredWidth(
                            Math.max(115, table.getColumnName(j).length() * 10)
                    );
                }

                JScrollPane panel = new JScrollPane(table);
                panel.setPreferredSize(new Dimension(570, Math.min(220, 58 + 25 * model.getRowCount())));

                output.add(panel);

                if (model.getRowCount() == 0) {
                    output.add(new JLabel("조회 결과가 없습니다."));
                }

                output.add(Box.createVerticalStrut(8));
            }
        } else {
            String message = ok ? switch (t) {
                case 1 -> name + "님, 로그인되었습니다.";
                case 2 -> "등록된 프로젝트 ID: " + p.body();
                case 4 -> "후원 완료 · 금액: " + p.body();
                case 19 -> "개인정보가 성공적으로 수정되었습니다.";
                default -> p.body();
            } : p.body();

            JTextArea a = new JTextArea(message);
            a.setLineWrap(true);
            a.setWrapStyleWord(true);
            a.setEditable(false);
            a.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
            output.add(a);
        }

        output.revalidate();
        output.repaint();
    }
}