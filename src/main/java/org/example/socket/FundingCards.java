package org.example.socket;
import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import static org.example.socket.DesktopFrame.unescapeCell;
final class FundingCards {
    static List<String[]> rows(String body,int width){var out=new ArrayList<String[]>();String[] lines=body.split("\n");for(int i=1;i<lines.length;i++){String[] d=lines[i].split("\t",-1);if(d.length!=width)continue;for(int j=0;j<d.length;j++)d[j]=unescapeCell(d[j]);out.add(d);}return out;}
    static String money(String v){try{return new java.text.DecimalFormat("#,##0.##").format(new java.math.BigDecimal(v))+"원";}catch(Exception e){return v;}}
    static JPanel base(){JPanel p=new JPanel();p.setLayout(new BoxLayout(p,BoxLayout.Y_AXIS));p.setBackground(Color.WHITE);p.setAlignmentX(Component.LEFT_ALIGNMENT);p.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(220,225,230)),BorderFactory.createEmptyBorder(14,18,14,18)));return p;}
    static void label(JPanel p,String text,int size,boolean bold){JLabel l=new JLabel(text);l.setFont(l.getFont().deriveFont(bold?Font.BOLD:Font.PLAIN,(float)size));l.setAlignmentX(Component.LEFT_ALIGNMENT);p.add(l);p.add(Box.createVerticalStrut(5));}
    static JPanel project(String[] d){JPanel p=base();label(p,d[1]+"  ·  "+d[2],19,true);label(p,"메이커  "+d[3]+"     |     서포터  "+d[9]+"명     |     심사  "+d[7],13,false);label(p,money(d[5])+" / 목표 "+money(d[4]),17,true);JProgressBar bar=new JProgressBar(0,100);try{bar.setValue((int)Math.max(0,Math.min(100,Double.parseDouble(d[6]))));}catch(Exception ignored){}bar.setStringPainted(true);bar.setString(d[6]+"% 달성");bar.setAlignmentX(Component.LEFT_ALIGNMENT);p.add(bar);if(!d[8].isBlank())label(p,"심사 사유: "+d[8],12,false);return p;}
    static JPanel project(String[] d, ImageIcon image){
        JPanel row=new JPanel(new BorderLayout(16,0));row.setBackground(Color.WHITE);row.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel photo=new JLabel("대표 사진 없음",SwingConstants.CENTER);photo.setPreferredSize(new Dimension(156,112));photo.setOpaque(true);photo.setBackground(new Color(241,245,249));
        if(image!=null&&image.getIconWidth()>0&&image.getIconHeight()>0){double scale=Math.min(156.0/image.getIconWidth(),112.0/image.getIconHeight());photo.setIcon(new ImageIcon(image.getImage().getScaledInstance(Math.max(1,(int)(image.getIconWidth()*scale)),Math.max(1,(int)(image.getIconHeight()*scale)),Image.SCALE_SMOOTH)));photo.setText("");}
        row.add(photo,BorderLayout.WEST);row.add(project(d),BorderLayout.CENTER);return row;
    }
    static void render(String body,JPanel target){
        String[] blocks=body.split("\n\n",-1);var projects=rows(blocks[0],10);
        target.setBackground(new Color(245,247,250));target.setBorder(BorderFactory.createEmptyBorder(12,12,12,12));
        label(target,"프로젝트 펀딩 현황",23,true);
        for(String[] d:projects){target.add(project(d));target.add(Box.createVerticalStrut(12));}
        if(blocks.length>2){label(target,"리워드 재고",18,true);for(String[] d:rows(blocks[2],3)){JPanel card=base();label(card,d[0],15,true);label(card,d[2].isBlank()?"수량 제한 없음":"잔여 "+d[2]+"개 / 전체 "+d[1]+"개",16,true);target.add(card);target.add(Box.createVerticalStrut(6));}}
        if(blocks.length<2)return;
        label(target,"후원 상세 내역",20,true);
        var funding=rows(blocks[1],9);
        JComboBox<String> order=new JComboBox<>(new String[]{"최신순","후원 금액 높은순","후원 금액 낮은순","수량 많은순"});
        JComboBox<String> filter=new JComboBox<>(new String[]{"전체 상태","후원완료","취소"});
        JTextField search=new JTextField((String)java.util.Objects.requireNonNullElse(target.getClientProperty("fundSearch"),""),16);JLabel count=new JLabel();
        order.setSelectedIndex((Integer)java.util.Objects.requireNonNullElse(target.getClientProperty("fundOrder"),0));filter.setSelectedIndex((Integer)java.util.Objects.requireNonNullElse(target.getClientProperty("fundFilter"),0));
        JPanel controls=new JPanel(new FlowLayout(FlowLayout.LEFT));controls.setOpaque(false);controls.setAlignmentX(Component.LEFT_ALIGNMENT);controls.add(new JLabel("검색"));controls.add(search);controls.add(filter);controls.add(order);controls.add(count);target.add(controls);
        JPanel entries=new JPanel();entries.setOpaque(false);entries.setLayout(new BoxLayout(entries,BoxLayout.Y_AXIS));entries.setAlignmentX(Component.LEFT_ALIGNMENT);target.add(entries);
        Runnable redraw=()->{target.putClientProperty("fundSearch",search.getText());target.putClientProperty("fundOrder",order.getSelectedIndex());target.putClientProperty("fundFilter",filter.getSelectedIndex());entries.removeAll();int m=order.getSelectedIndex(),c=m==0?0:m==3?4:5;funding.sort((a,b)->m==2?DesktopFrame.compareNumeric(a[c],b[c]):DesktopFrame.compareNumeric(b[c],a[c]));int n=0;
            for(String[] d:funding){if(filter.getSelectedIndex()!=0&&!d[6].equals(filter.getSelectedItem()))continue;if(!String.join(" ",d).toLowerCase(java.util.Locale.ROOT).contains(search.getText().toLowerCase(java.util.Locale.ROOT)))continue;n++;
                JPanel card=base();JPanel head=new JPanel(new BorderLayout());head.setOpaque(false);head.setAlignmentX(Component.LEFT_ALIGNMENT);JLabel who=new JLabel(d[3]+"  ·  "+d[2]);who.setFont(who.getFont().deriveFont(Font.BOLD,16f));head.add(who,BorderLayout.WEST);JLabel state=new JLabel(d[6]);state.setForeground(d[6].equals("후원완료")?new Color(15,118,80):new Color(160,65,65));head.add(state,BorderLayout.EAST);card.add(head);card.add(Box.createVerticalStrut(8));label(card,d[7],15,true);label(card,money(d[5])+"   /   "+d[4]+"개",20,true);label(card,"후원번호 #"+d[0]+"   ·   "+d[8],12,false);entries.add(card);entries.add(Box.createVerticalStrut(8));}
            count.setText(n+"건");if(n==0)entries.add(new JLabel("후원 내역이 없습니다."));entries.revalidate();entries.repaint();};
        order.addActionListener(e->redraw.run());filter.addActionListener(e->redraw.run());search.getDocument().addDocumentListener(new javax.swing.event.DocumentListener(){public void insertUpdate(javax.swing.event.DocumentEvent e){redraw.run();}public void removeUpdate(javax.swing.event.DocumentEvent e){redraw.run();}public void changedUpdate(javax.swing.event.DocumentEvent e){redraw.run();}});redraw.run();
    }
}
