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

abstract class DesktopCatalog extends DesktopFrame {
    DesktopCatalog(int port) { super(port); }
    void queueProjectGrid() {
        if(gridQueued) return; gridQueued=true;
        SwingUtilities.invokeLater(() -> {gridQueued=false; rebuildProjectGrid();});
    }

    void rebuildProjectGrid() {
        projectGrid.removeAll();
        int count=catalog.getRowCount();
        projectCount.setText(count + "개 프로젝트");
        int width=projectGrid.getParent()==null?1100:projectGrid.getParent().getWidth();
        int cols=Math.max(1, Math.min(3, width/260));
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
                String pledged=String.valueOf(catalogModel.getValueAt(row,8));
                String deadline=String.valueOf(catalogModel.getValueAt(row,6));
                String likes=String.valueOf(catalogModel.getValueAt(row,7));
                JPanel card=new JPanel(new BorderLayout(0,10)); card.setBackground(Color.WHITE);
                card.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE,1,true),BorderFactory.createEmptyBorder(10,10,12,10)));
                int photoWidth=Math.max(130, (width-22*(cols-1))/cols-30);
                JLabel photo=new JLabel("이미지 준비 중",SwingConstants.CENTER); photo.setOpaque(true); photo.setBackground(SURFACE); photo.setForeground(new Color(134, 134, 134)); photo.setPreferredSize(new Dimension(photoWidth,Math.min(220,photoWidth)));
                ImageIcon image=coverImages.get(id); if(image!=null){photo.setText("");photo.setIcon(scaled(image,photoWidth,Math.min(220,photoWidth)));} else photo.setText("대표 이미지 준비 중");
                card.add(photo,BorderLayout.NORTH);
                JPanel meta=new JPanel();meta.setOpaque(false);meta.setLayout(new BoxLayout(meta,BoxLayout.Y_AXIS));
                JLabel tag=new JLabel(category+"  ·  "+state);tag.setForeground(ACCENT);
                JLabel name=new JLabel("<html><div style='width:"+Math.max(110,photoWidth-8)+"px'>"+escapeHtml(title)+"</div></html>");name.setFont(name.getFont().deriveFont(Font.BOLD,17f));name.setForeground(INK);
                try {amount=java.text.NumberFormat.getIntegerInstance(java.util.Locale.KOREA).format(new java.math.BigDecimal(amount.replace(",","")));}catch(Exception ignored){}
                try {pledged=java.text.NumberFormat.getIntegerInstance(java.util.Locale.KOREA).format(new java.math.BigDecimal(pledged.replace(",","")));}catch(Exception ignored){pledged="0";}
                JLabel money=new JLabel("모금 "+pledged+"원 / 목표 "+amount+"원");money.setForeground(ACCENT);money.setFont(money.getFont().deriveFont(Font.BOLD,16f));
                JLabel foot=new JLabel("마감 "+deadline+"  ·  ♡ "+likes);foot.setForeground(new Color(115, 115, 115));foot.setFont(foot.getFont().deriveFont(12f));
                meta.add(tag);meta.add(Box.createVerticalStrut(5));meta.add(name);meta.add(Box.createVerticalStrut(8));meta.add(money);meta.add(Box.createVerticalStrut(5));meta.add(foot);card.add(meta,BorderLayout.CENTER);
                JButton open=new FlatButton("프로젝트 보기");open.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                Runnable action=()->{if(busy){homeStatus.setText("서버 응답을 기다리는 중입니다. 잠시 후 다시 선택하세요.");return;}openProject(id,title,this);};
                open.setText("자세히 보기  →"); primary(open); open.addActionListener(e->action.run());card.add(open,BorderLayout.SOUTH);
                bindCardClick(card,open,action);
                tiles.add(card);
            }
            for(int i=count;i%cols!=0;i++){JPanel blank=new JPanel();blank.setOpaque(false);tiles.add(blank);}
            projectGrid.add(tiles,BorderLayout.NORTH);
        }
        projectGrid.revalidate();projectGrid.repaint();
    }

    static void bindCardClick(Component c, JButton excluded, Runnable action){
        if(c==excluded)return;
        c.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        c.addMouseListener(new java.awt.event.MouseAdapter(){public void mouseClicked(java.awt.event.MouseEvent e){if(SwingUtilities.isLeftMouseButton(e))action.run();}});
        if(c instanceof Container parent) for(Component child:parent.getComponents())bindCardClick(child,excluded,action);
    }

    // ▼▼▼ [N3 목록 필터·정렬을 서버(MyBatis 동적 쿼리)로 시작] ▼▼▼
    // 콤보·검색어·칩이 바뀌면 화면에서 거르지 않고 조건을 TYPE 16으로 서버에 보낸다.
    // 서버가 WHERE·ORDER BY로 처리한 결과를 받은 순서 그대로 보여 준다.
    private static final String[] SORT_TOKENS = {"id_asc", "id_desc", "name", "category", "status", "amount", "deadline", "like"};
    private final LinkedHashSet<String> knownCategories = new LinkedHashSet<>();
    private boolean syncingFilters;
    private javax.swing.Timer catalogQueryTimer;

    /** 현재 콤보·검색어로 TYPE 16 요청 본문(카테고리 | 상태 | 검색어 | 정렬)을 만든다. */
    String catalogQuery() {
        String category = String.valueOf(categoryFilter.getSelectedItem());
        if (category.equals("전체 카테고리") || category.equals("null")) category = "";
        String state = String.valueOf(statusFilter.getSelectedItem());
        if (state.equals("전체 상태") || state.equals("null")) state = "";
        else if (state.startsWith("마감")) state = "마감";
        String keyword = keywordFilter.getText().replaceAll("[\\t\\r\\n]", " ").trim();
        if (keyword.length() > 100) keyword = keyword.substring(0, 100);
        int index = sortOption.getSelectedIndex();
        String sort = index >= 0 && index < SORT_TOKENS.length ? SORT_TOKENS[index] : "id_asc";
        return String.join("\t", category, state, keyword, sort);
    }

    /** 조건이 바뀌면 잠깐 기다렸다가 한 번만 서버에 다시 요청한다. (연속 입력·칩 클릭을 한 요청으로 묶음) */
    void scheduleCatalogQuery() {
        if (syncingFilters) return;
        if (catalogQueryTimer == null) {
            catalogQueryTimer = new javax.swing.Timer(300, e -> {
                if (busy) { catalogQueryTimer.restart(); return; } // 다른 요청 중이면 끝난 뒤 다시 시도
                refresh();
            });
            catalogQueryTimer.setRepeats(false);
        }
        catalogQueryTimer.restart();
    }

    /** 카테고리 목록은 지금까지 받은 카테고리를 모두 유지한다. (식품만 걸러도 가전을 다시 고를 수 있게) */
    void syncCategoryFilterOptions() {
        for (int r = 0; r < catalogModel.getRowCount(); r++) {
            String cat = String.valueOf(catalogModel.getValueAt(r, 3)).trim();
            if (!cat.isEmpty()) knownCategories.add(cat);
        }
        String current = String.valueOf(categoryFilter.getSelectedItem());
        syncingFilters = true;
        try {
            categoryModel.removeAllElements();
            categoryModel.addElement("전체 카테고리");
            for (String cat : knownCategories) categoryModel.addElement(cat);
            if (knownCategories.contains(current)) categoryFilter.setSelectedItem(current);
            else categoryFilter.setSelectedIndex(0);
        } finally {
            syncingFilters = false;
        }
    }

    /** 서버가 이미 걸러서 정렬한 순서를 그대로 쓴다. (화면 필터·정렬 없음) */
    void applyCatalogFilterAndSort() {
        catalogSorter.setRowFilter(null);
        catalogSorter.setSortKeys(null);
        queueProjectGrid();
    }
    // ▲▲▲ [N3 목록 필터·정렬을 서버(MyBatis 동적 쿼리)로 끝] ▲▲▲

}

