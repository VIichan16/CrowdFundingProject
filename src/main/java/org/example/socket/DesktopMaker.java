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

abstract class DesktopMaker extends DesktopResults {
    DesktopMaker(int port) { super(port); }
    void openDeletionCenter() {
        if(busy || !"MAKER".equals(role)) return;
        request(12,"",result->{
            if(result.code()!=Packet.SUCCESS){JOptionPane.showMessageDialog(this,result.body());return;}
            JComboBox<MakerProject> choices=new JComboBox<>();
            for(String line:result.body().split("\n")) {
                String[] d=line.split("\t",-1);
                if(d.length<9 || !d[0].matches("[0-9]+"))continue;
                choices.addItem(new MakerProject(d[0],unescapeCell(d[1]),d[2],d[3],new String[]{d[1],d[2],d[4],d[5],d[6],d[7]},d[8]));
            }
            JDialog dialog=new JDialog(this,"프로젝트 삭제 관리",true);
            JPanel root=new JPanel(new BorderLayout(10,10));
            JPanel top=new JPanel(new BorderLayout(8,8));
            JButton submit=new FlatButton("삭제 요청"); top.add(choices,BorderLayout.CENTER);top.add(submit,BorderLayout.EAST);
            DefaultTableModel model=new DefaultTableModel(new String[]{"요청번호","프로젝트번호","프로젝트","상태","요청사유","처리사유","요청일","처리일"},0){public boolean isCellEditable(int r,int c){return false;}};
            JTable table=new JTable(model);table.setRowHeight(32);
            Runnable load=()->{if(busy||!"MAKER".equals(role))return;request(28,"",p->{if(p.code()!=Packet.SUCCESS){JOptionPane.showMessageDialog(dialog,p.body());return;}model.setRowCount(0);String[] lines=p.body().split("\n");for(int i=1;i<lines.length;i++){String[] d=lines[i].split("\t",-1);if(d.length!=8)continue;for(int j=0;j<d.length;j++)d[j]=unescapeCell(d[j]);model.addRow(d);}});};
            JButton reload=new FlatButton("처리 결과 새로고침");reload.addActionListener(e->load.run());
            submit.addActionListener(e->{if(busy||!"MAKER".equals(role))return;MakerProject selected=(MakerProject)choices.getSelectedItem();if(selected==null)return;String reason=JOptionPane.showInputDialog(dialog,"삭제 요청 사유 (500자 이하)");if(reason==null||reason.isBlank()||reason.length()>500||reason.matches("(?s).*[\\t\\r\\n].*"))return;if(JOptionPane.showConfirmDialog(dialog,"삭제를 요청하시겠습니까? 관리자 승인 후 목록에서 삭제되며 진행 중 후원은 시스템에서 취소됩니다. 실제 환불은 별도 처리해야 합니다.","확인",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION)return;if(busy||!"MAKER".equals(role))return;request(27,selected.id()+"\t"+reason,p->{JOptionPane.showMessageDialog(dialog,p.body());SwingUtilities.invokeLater(load);});});
            root.setBorder(BorderFactory.createEmptyBorder(20,20,20,20));root.add(top,BorderLayout.NORTH);root.add(ModernUi.scroll(table),BorderLayout.CENTER);root.add(reload,BorderLayout.SOUTH);
            dialog.setContentPane(root);dialog.setSize(1050,480);dialog.setLocationRelativeTo(this);dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
            SwingUtilities.invokeLater(load);dialog.setVisible(true);if(!busy)refresh();
        });
    }
    void loadMakerProjects(JComboBox<MakerProject> choices) {
        loadMakerProjects(choices, null, null);
    }

    void loadMakerProjects(JComboBox<MakerProject> choices, JButton chooseBtn, JLabel preview) {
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

    String makerDisplay(String key, String value) {
        if (value.isBlank() || value.equals("null")) return key.equals("remaining_quantity") || key.equals("total_quantity") ? "무제한" : "—";
        try {
            if (key.equals("target_amount") || key.equals("pledged_amount") || key.equals("funding_amount"))
                return new java.text.DecimalFormat("#,##0.##").format(new java.math.BigDecimal(value)) + "원";
            if (key.equals("achievement_pct")) return value + "%";
        } catch (NumberFormatException ignored) { }
        return value;
    }

    void renderMakerStatus(String body, JPanel target) {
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
                JScrollPane scroll = ModernUi.scroll(table); scroll.setPreferredSize(new Dimension(450, Math.min(220, 55 + 30 * model.getRowCount()))); target.add(scroll);
            }
            target.add(Box.createVerticalStrut(12));
        }
        if (blocks.length >= 5) {
            JLabel heading = new JLabel("프로젝트 리뷰"); heading.setFont(heading.getFont().deriveFont(Font.BOLD, 18f)); target.add(heading);
            String[] stats = blocks[3].split("\n");
            if (stats.length > 1) { String[] d = stats[1].split("\t",-1); if(d.length >= 2) target.add(infoCard("평균 별점 / 리뷰 수", (d[0].isBlank()?"—":d[0]+" / 5")+" · "+d[1]+"개")); }
            String[] reviews = blocks[4].split("\n");
            if(reviews.length < 2) target.add(new JLabel("아직 작성된 리뷰가 없습니다."));
            for(int i=1;i<reviews.length;i++){String[] d=reviews[i].split("\t",-1); if(d.length<4)continue; try {target.add(reviewCard(unescapeCell(d[0]),Integer.parseInt(d[1]),unescapeCell(d[2]),d[3],Color.DARK_GRAY,Color.GRAY,new Color(225,225,225))); target.add(Box.createVerticalStrut(8));} catch(NumberFormatException ignored){} }
        }
    }

    void render(Packet p, int t) {
        render(p, t, output);
    }

    void render(Packet p, int t, JPanel output) {
        output.removeAll();

        boolean ok = p.code() == Packet.SUCCESS;
        status.setText(ok ? "요청 완료" : "요청 실패 · " + String.format("CODE 0x%02X", p.code()));

        if (ok && t == 12) {
            renderMakerStatus(p.body(), output);
        } else if (ok && t == 14) {
            FundingCards.render(p.body(), output);
        } else if (ok && (t == 3 || t == 10 || t == 15)) {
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
                        if (col >= 0) numericSorter.setComparator(col, DesktopFrame::compareNumeric);
                    }
                }
                table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);

                for (int j = 0; j < table.getColumnCount(); j++) {
                    table.getColumnModel().getColumn(j).setPreferredWidth(
                            Math.max(115, table.getColumnName(j).length() * 10)
                    );
                }

                JScrollPane panel = ModernUi.scroll(table);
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
