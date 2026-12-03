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

abstract class DesktopAdminActions extends DesktopRequests {
    DesktopAdminActions(int port) { super(port); }
    void submitAdminReview(JDialog owner, String id, String action) {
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

    void openAdminFundingDialog(String id, Window owner) {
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
            JPanel root=new JPanel(new BorderLayout(0,10));
            root.setBorder(BorderFactory.createEmptyBorder(16,20,16,20));
            JButton reload=new FlatButton("새로고침");
            JLabel info=new JLabel("5초마다 자동 갱신 · 최근 후원 50건");
            JPanel top=new JPanel(new BorderLayout());top.add(info,BorderLayout.CENTER);top.add(reload,BorderLayout.EAST);
            root.add(top,BorderLayout.NORTH);root.add(ModernUi.scroll(content),BorderLayout.CENTER);
            Runnable update=()->{if(!dialog.isDisplayable()||busy||!"ADMIN".equals(role))return;request(14,id,p->{if(dialog.isDisplayable()&&p.code()==Packet.SUCCESS&&!p.body().equals(content.getClientProperty("body"))){render(p,14,content);content.putClientProperty("body",p.body());}});};
            content.putClientProperty("body",result.body());reload.addActionListener(e->update.run());
            javax.swing.Timer timer=new javax.swing.Timer(5000,e->update.run());
            dialog.addWindowListener(new java.awt.event.WindowAdapter(){public void windowClosed(java.awt.event.WindowEvent e){timer.stop();}});timer.start();
            dialog.setContentPane(root);
            dialog.setSize(1050, 520);
            dialog.setLocationRelativeTo(owner);
            dialog.setVisible(true);
        });
    }

}

