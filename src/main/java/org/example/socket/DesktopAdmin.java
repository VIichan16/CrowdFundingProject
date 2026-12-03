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

abstract class DesktopAdmin extends DesktopCatalog {
    DesktopAdmin(int port) { super(port); }
    void openAdminCenter() {
        if (!"ADMIN".equals(role)) return;
        if (busy) { status.setText("서버 처리 중입니다. 잠시 후 다시 시도하세요."); return; }
        JDialog dialog = new JDialog(this, "관리자 센터", true);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        JTabbedPane tabs = new JTabbedPane(JTabbedPane.LEFT);
        tabs.addTab("회원 관리", adminTable(dialog, 24, new String[]{"회원 번호","아이디","이름","전화번호","권한","상태"}));
        tabs.addTab("펀딩 관리", adminFundingCards(dialog));
        tabs.addTab("삭제 요청", adminTable(dialog, 29, new String[]{"요청번호","프로젝트번호","프로젝트","상태","요청사유","처리사유","요청일","처리일"}));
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

    JPanel adminFundingCards(JDialog dialog) {
        JPanel panel = new JPanel(new BorderLayout(10,10));
        JPanel cards = new JPanel(); cards.setLayout(new BoxLayout(cards,BoxLayout.Y_AXIS));
        JTextField search = new JTextField(16);
        JComboBox<String> sort = new JComboBox<>(new String[]{"최신 프로젝트순","달성률 높은순","달성률 낮은순","후원 금액 높은순","목표 금액 높은순","서포터 많은순","프로젝트 이름순"});
        JLabel count = new JLabel("조회 대기 중"); JButton reload = new FlatButton("새로고침");
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT)); top.add(new JLabel("검색"));top.add(search);top.add(sort);top.add(reload);top.add(count);
        java.util.List<String[]> data = new ArrayList<>();
        java.util.Map<String,ImageIcon> photos = new java.util.HashMap<>();
        java.util.Set<String> attempted = new java.util.HashSet<>();
        Runnable[] images = {()->{}};
        Runnable[] load = {()->{}};
        Runnable draw = () -> {
            cards.removeAll(); var filtered = new ArrayList<String[]>();
            for(String[] d:data) if(String.join(" ",d).toLowerCase(Locale.ROOT).contains(search.getText().toLowerCase(Locale.ROOT))) filtered.add(d);
            int mode=sort.getSelectedIndex(); int col=switch(mode){case 1,2->6;case 3->5;case 4->4;case 5->9;case 6->1;default->0;};
            filtered.sort((a,b)->mode==6?a[col].compareToIgnoreCase(b[col]):mode==2?DesktopFrame.compareNumeric(a[col],b[col]):DesktopFrame.compareNumeric(b[col],a[col]));
            for(String[] d:filtered){
                JPanel card=FundingCards.project(d, photos.get(d[0])); JPanel actions=new JPanel(new FlowLayout(FlowLayout.RIGHT)); actions.setOpaque(false);
                JButton detail=new FlatButton("후원 상세"), delete=new FlatButton("프로젝트 삭제");actions.add(detail);actions.add(delete);card.add(actions,BorderLayout.SOUTH);
                detail.addActionListener(e->openAdminFundingDialog(d[0],dialog));
                delete.addActionListener(e->{if(busy||!"ADMIN".equals(role))return;String reason=JOptionPane.showInputDialog(dialog,"메이커에게 전달할 삭제 사유 (500자 이하)");if(reason==null||reason.isBlank()||reason.length()>500||reason.matches("(?s).*[\\t\\r\\n].*"))return;if(JOptionPane.showConfirmDialog(dialog,"삭제 시 후원 기록은 보존되며 진행 중 후원은 시스템에서 취소됩니다. 실제 환불은 별도 처리해야 합니다. 계속하시겠습니까?","확인",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION)return;if(busy||!"ADMIN".equals(role))return;request(30,d[0]+"\t삭제\t"+reason,r->{JOptionPane.showMessageDialog(dialog,r.body());if(r.code()==Packet.SUCCESS)load[0].run();});});
                cards.add(card);cards.add(Box.createVerticalStrut(10));
            }
            count.setText(filtered.size()+" / "+data.size()+"개");if(filtered.isEmpty())cards.add(new JLabel("조회 결과가 없습니다."));cards.revalidate();cards.repaint();
        };
        images[0]=()->{if(!dialog.isDisplayable()||!panel.isShowing()||!"ADMIN".equals(role)||busy)return;for(String[] d:data){String id=d[0];if(!attempted.add(id))continue;request(18,id,r->{if(r.code()==Packet.SUCCESS){try{photos.put(id,new ImageIcon(java.util.Base64.getDecoder().decode(r.body())));}catch(IllegalArgumentException ignored){}}draw.run();images[0].run();});break;}};
        load[0]=()->whenIdle(()->{if(!dialog.isDisplayable()||!"ADMIN".equals(role))return;request(14,"",r->{if(r.code()!=Packet.SUCCESS){count.setText(r.body());return;}data.clear();data.addAll(FundingCards.rows(r.body(),10));draw.run();images[0].run();});},()->count.setText("서버 처리 중"));
        reload.addActionListener(e->load[0].run());sort.addActionListener(e->draw.run());search.getDocument().addDocumentListener(new DocumentListener(){public void insertUpdate(DocumentEvent e){draw.run();}public void removeUpdate(DocumentEvent e){draw.run();}public void changedUpdate(DocumentEvent e){draw.run();}});
        javax.swing.Timer poll=new javax.swing.Timer(5000,e->{if(!dialog.isDisplayable()){((javax.swing.Timer)e.getSource()).stop();return;}if(panel.isShowing()&&!busy&&"ADMIN".equals(role))load[0].run();});poll.start();
        panel.add(top,BorderLayout.NORTH);panel.add(ModernUi.scroll(cards),BorderLayout.CENTER);panel.addHierarchyListener(e->{if((e.getChangeFlags()&java.awt.event.HierarchyEvent.SHOWING_CHANGED)!=0&&panel.isShowing())SwingUtilities.invokeLater(load[0]);});return panel;
    }

    JPanel adminTable(JDialog dialog, int type, String[] columns) {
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
        sorter.setComparator(0, DesktopFrame::compareNumeric);
        if (type == 14) for (int c : new int[]{4,5,6,9}) sorter.setComparator(c, DesktopFrame::compareNumeric);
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
        JLabel title=new JLabel(type==24?"회원 관리":type==14?"펀딩 관리 (최근 50개)":type==29?"삭제 요청 관리":"승인 대기 프로젝트");
        title.setFont(new Font("SansSerif",Font.BOLD,24));
        top.add(title,BorderLayout.NORTH); top.add(search,BorderLayout.CENTER); top.add(reload,BorderLayout.EAST);
        search.setToolTipText("검색어 입력");
        search.getDocument().addDocumentListener(new DocumentListener(){
            private void filter(){sorter.setRowFilter(RowFilter.regexFilter("(?iu)"+java.util.regex.Pattern.quote(search.getText())));}
            public void insertUpdate(DocumentEvent e){filter();} public void removeUpdate(DocumentEvent e){filter();} public void changedUpdate(DocumentEvent e){filter();}
        });
        JPanel actions=new JPanel(new FlowLayout(FlowLayout.RIGHT));
        String[] labels=type==24?new String[]{"상세 정보","이용 정지","정지 해제","강제 탈퇴"}:type==14?new String[]{"후원 상세","프로젝트 삭제"}:type==29?new String[]{"삭제 승인","삭제 거절"}:new String[]{"프로젝트 상세","승인","거절"};
        for(String label:labels){
            JButton b=new FlatButton(label); if(label.equals("강제 탈퇴") || label.equals("승인")) primary(b); actions.add(b);
            b.addActionListener(e->{
                if (!"ADMIN".equals(role)) return;
                if (busy) { info.setText("서버 처리 중입니다. 잠시 후 다시 시도하세요."); return; }
                int view=table.getSelectedRow(); if(view<0){JOptionPane.showMessageDialog(dialog,"항목을 선택하세요.");return;}
                int row=table.convertRowIndexToModel(view); String id=model.getValueAt(row,0).toString();
                if(label.equals("프로젝트 삭제") || type==29){
                    String projectId=type==29?model.getValueAt(row,1).toString():id;
                    String action=type==29?(label.equals("삭제 승인")?"승인":"거절"):"삭제";
                    String reason=JOptionPane.showInputDialog(dialog,"메이커에게 전달할 처리 사유 (500자 이하)");
                    if(reason==null||reason.isBlank()||reason.length()>500||reason.matches("(?s).*[\\t\\r\\n].*"))return;
                    if(JOptionPane.showConfirmDialog(dialog,label+" 처리하시겠습니까? 삭제 시 후원 기록은 보존되며 진행 중 후원은 시스템에서 취소됩니다. 실제 환불은 별도 처리해야 합니다.","확인",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION)return;
                    if(busy||!"ADMIN".equals(role))return;
                    request(30,projectId+"\t"+action+"\t"+reason,result->{JOptionPane.showMessageDialog(dialog,result.body());if(result.code()==Packet.SUCCESS)load.run();});return;
                }
                if(label.equals("후원 상세")){openAdminFundingDialog(id,dialog);return;}
                if(label.equals("프로젝트 상세")){openProject(id,model.getValueAt(row,1).toString(),dialog);return;}
                if(label.equals("상세 정보")){
                    StringBuilder text=new StringBuilder(); for(int i=0;i<columns.length;i++)text.append(columns[i]).append(": ").append(model.getValueAt(row,i)).append("\n");
                    JOptionPane.showMessageDialog(dialog,text.toString());return;
                }
                String body; int op;
                if(type==24){
                    if("ADMIN".equals(model.getValueAt(row,4))){JOptionPane.showMessageDialog(dialog,"관리자 계정은 변경할 수 없습니다.");return;} // [W3]
                    if("WITHDRAWN".equals(model.getValueAt(row,5))){JOptionPane.showMessageDialog(dialog,"이미 탈퇴한 회원입니다.");return;}
                    String state=label.equals("이용 정지")?"SUSPENDED":label.equals("정지 해제")?"ACTIVE":"WITHDRAWN";
                    body=id+"\t"+state;op=25;
                }else{
                    String reason="";
                    if(label.equals("거절")){reason=JOptionPane.showInputDialog(dialog,"거절 사유");if(reason==null||reason.isBlank()||reason.matches("(?s).*[\\t\\r\\n].*"))return;}
                    body=id+"\t"+label+"\t"+reason;op=13;
                }
                // [W4] 강제 탈퇴는 되돌릴 수 없으므로 경고 창으로 한 번 더 알린다.
                if(label.equals("강제 탈퇴")){
                    // [탈퇴 정리] 자동으로 정리되는 내용을 권한별로 알려 준다.
                    String cleanup="MAKER".equals(model.getValueAt(row,4))?"- 진행 중인 프로젝트는 '실패'로 중단되고 그 후원은 모두 취소됩니다\n- 승인 대기 프로젝트는 삭제됩니다\n":"- 진행 중인 프로젝트의 후원은 모두 취소됩니다 (한정 수량 복구)\n- 좋아요는 삭제됩니다\n";
                    String warn=model.getValueAt(row,1)+" 회원을 강제 탈퇴시킵니다.\n\n"+cleanup+"- 접속 중이면 3초 안에 강제 로그아웃됩니다\n- 되돌릴 수 없습니다 (정지 해제 불가)\n- 같은 아이디·전화번호로 다시 가입할 수 없습니다\n\n계속하시겠습니까?";
                    if(JOptionPane.showConfirmDialog(dialog,warn,"강제 탈퇴 확인",JOptionPane.YES_NO_OPTION,JOptionPane.WARNING_MESSAGE)!=JOptionPane.YES_OPTION)return;
                }else if(JOptionPane.showConfirmDialog(dialog,model.getValueAt(row,1)+" : "+label+" 처리하시겠습니까?","확인",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION)return;
                request(op,body,result->{JOptionPane.showMessageDialog(dialog,result.body());if(result.code()==Packet.SUCCESS && dialog.isDisplayable())load.run();});
            });
        }
        JPanel bottom=new JPanel(new BorderLayout());bottom.add(info,BorderLayout.WEST);bottom.add(actions,BorderLayout.EAST);
        panel.add(top,BorderLayout.NORTH);panel.add(ModernUi.scroll(table),BorderLayout.CENTER);panel.add(bottom,BorderLayout.SOUTH);
        panel.addHierarchyListener(e->{if((e.getChangeFlags() & java.awt.event.HierarchyEvent.SHOWING_CHANGED)!=0 && panel.isShowing())SwingUtilities.invokeLater(load);});
        return panel;
    }

}

