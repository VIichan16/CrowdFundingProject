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

public final class SocketDesktop extends DesktopMaker {
    public static void main(String[] args) {
        int port = args.length == 0 ? 9090 : Integer.parseInt(args[0]);
        SwingUtilities.invokeLater(() -> {
            ModernUi.install();
            Font baseFont = new Font(Font.SANS_SERIF, Font.PLAIN, 14);
            for (String key : new String[]{
                    "Label.font", "Button.font", "ToggleButton.font", "CheckBox.font",
                    "RadioButton.font", "ComboBox.font", "TextField.font", "PasswordField.font",
                    "TextArea.font", "Table.font", "TableHeader.font", "TabbedPane.font",
                    "OptionPane.messageFont", "OptionPane.buttonFont"
            }) {
                UIManager.put(key, baseFont);
            }
            ModernUi.launch(() -> new SocketDesktop(port).setVisible(true));
        });
    }

    private SocketDesktop(int port) {
        super(port);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1280, 760);
        setMinimumSize(new Dimension(980, 650));
        setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout(18, 16));
        root.setBorder(BorderFactory.createEmptyBorder(18, 22, 16, 22));
        root.setBackground(Color.WHITE);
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
        head.setOpaque(false);
        head.setBorder(BorderFactory.createEmptyBorder(12, 24, 12, 24));
        head.add(heading);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        buttons.setOpaque(false);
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

        JPanel content = new JPanel(new BorderLayout());
        content.setBackground(Color.WHITE);
        JPanel stack = new JPanel();
        stack.setLayout(new BoxLayout(stack, BoxLayout.Y_AXIS));
        stack.setOpaque(false);
        form.setOpaque(false);
        output.setOpaque(false);
        form.setAlignmentX(Component.LEFT_ALIGNMENT);
        output.setAlignmentX(Component.LEFT_ALIGNMENT);
        stack.add(form);
        stack.add(output);
        content.add(stack, BorderLayout.NORTH);
        JPanel centered = new JPanel(new GridBagLayout());
        centered.setBackground(Color.WHITE);
        GridBagConstraints gc = new GridBagConstraints();
        gc.weightx = 1; gc.weighty = 1;
        gc.anchor = GridBagConstraints.NORTH;
        gc.fill = GridBagConstraints.HORIZONTAL;
        gc.insets = new Insets(12, 24, 24, 24);
        centered.add(content, gc);
        workScroll = ModernUi.scroll(centered);
        workScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        workScroll.getVerticalScrollBar().setUnitIncrement(24);
        work.add(workScroll, BorderLayout.CENTER);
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
        JLabel headline = new JLabel("당신의 다음 발견, 새로운 프로젝트"); headline.setFont(headline.getFont().deriveFont(Font.BOLD, 29f));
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
        JScrollPane catalogScroll = ModernUi.scroll(projectGrid); catalogScroll.setBorder(BorderFactory.createEmptyBorder());
        catalogScroll.getViewport().setBackground(Color.WHITE);
        catalogScroll.getVerticalScrollBar().setUnitIncrement(24);
        catalogPanel.add(catalogScroll, BorderLayout.CENTER);
        catalogPanel.add(homeStatus, BorderLayout.SOUTH);
        status.addPropertyChangeListener("text", e -> homeStatus.setText(status.getText()));
        catalogModel.addTableModelListener(e -> queueProjectGrid());
        catalogSorter.addRowSorterListener(e -> queueProjectGrid());
        catalogScroll.getViewport().addComponentListener(new java.awt.event.ComponentAdapter(){public void componentResized(java.awt.event.ComponentEvent e){queueProjectGrid();}});
        centerContent = new JPanel(new BorderLayout());
        centerContent.setOpaque(false);
        centerContent.add(catalogPanel, BorderLayout.CENTER);
        root.add(centerContent, BorderLayout.CENTER);

        catalog.setRowSorter(catalogSorter);
        catalogSorter.setComparator(0, Comparator.comparingInt(v -> {
            try {
                return Integer.parseInt(String.valueOf(v).trim());
            } catch (Exception ex) {
                return 0;
            }
        }));

        for (int c = 8; c >= 5; c--) catalog.removeColumn(catalog.getColumnModel().getColumn(c));
        catalogSorter.setComparator(5, DesktopFrame::compareNumeric);
        catalogSorter.setComparator(7, DesktopFrame::compareNumeric);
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

        // [N3] 조건이 바뀌면 서버에 다시 요청한다. (필터·정렬은 서버 MyBatis 동적 쿼리)
        ActionListener filterAction = e -> scheduleCatalogQuery();
        categoryFilter.addActionListener(filterAction);
        statusFilter.addActionListener(filterAction);
        sortOption.addActionListener(filterAction);
        keywordFilter.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { scheduleCatalogQuery(); }
            @Override public void removeUpdate(DocumentEvent e) { scheduleCatalogQuery(); }
            @Override public void changedUpdate(DocumentEvent e) { scheduleCatalogQuery(); }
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

}
