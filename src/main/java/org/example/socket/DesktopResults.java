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

abstract class DesktopResults extends DesktopProjectDetails {
    DesktopResults(int port) { super(port); }
    void appendFundingHistory(String body) {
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
        JScrollPane scroll = ModernUi.scroll(table);
        scroll.setPreferredSize(new Dimension(570, Math.min(240, 58 + 25 * model.getRowCount())));
        output.add(scroll);
        if (model.getRowCount() == 0) output.add(new JLabel("후원 내역이 없습니다."));
        output.revalidate();
        output.repaint();
    }

}

