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

abstract class DesktopRequests extends DesktopForms {
    DesktopRequests(int port) {
        super(port);
        // [강제 로그아웃] 로그인 중이면 3초마다 조용히 계정 상태를 확인한다.
        new javax.swing.Timer(3000, e -> checkSession()).start();
    }

    private boolean checking;

    private void checkSession() {
        if (checking || busy || role.isEmpty() || "ADMIN".equals(role)) return;
        checking = true;
        new SwingWorker<Packet, Void>() {
            protected Packet doInBackground() throws Exception {
                return connection.exchange(26, "");
            }

            protected void done() {
                checking = false;
                try {
                    Packet p = get();
                    if (p.code() == Packet.ACCOUNT_RESTRICTED) forceLogout(p.body());
                } catch (Exception ignored) {
                    // 확인 실패는 조용히 넘긴다. (서버 문제는 다음 사용자 요청에서 기존처럼 알린다)
                }
            }
        }.execute();
    }

    // [강제 로그아웃] 열린 창을 모두 닫고 첫 화면으로 돌아간 뒤 이유를 알려 준다.
    void forceLogout(String message) {
        if (role.isEmpty()) return;
        for (Window w : Window.getWindows()) if (w != this && w.isDisplayable()) w.dispose();
        disconnect();
        role = "";
        name = "";
        menu();
        page(0);
        status.setText("관리자에 의해 로그아웃되었습니다.");
        JOptionPane.showMessageDialog(this, message + "\n로그아웃됩니다.", "강제 로그아웃", JOptionPane.WARNING_MESSAGE);
        refresh();
    }

    void request(int t, String body, java.util.function.Consumer<Packet> callback) {
        if (busy) return;

        busy = true;
        submit.setEnabled(false);
        status.setText("서버 응답을 기다리는 중…");

        new SwingWorker<Packet, Void>() {
            protected Packet doInBackground() throws Exception {
                return connection.exchange(t, body);
            }

            protected void done() {
                busy = false;
                submit.setEnabled(true);

                try {
                    Packet result = get();
                    if (result.code() == Packet.ACCOUNT_RESTRICTED) { forceLogout(result.body()); return; } // [강제 로그아웃]
                    callback.accept(result);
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

    void refresh() {
        // [N3] 현재 필터·정렬 조건을 함께 보낸다. (서버 MyBatis 동적 쿼리)
        request(16, pending.isSelected() && role.equals("ADMIN") ? "pending" : catalogQuery(), p -> {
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
                    catalogModel.addRow(new Object[]{cells[0], null, unescapeCell(cells[1]), unescapeCell(cells[2]), cells[3], cells.length > 4 ? cells[4] : "0", cells.length > 5 ? cells[5] : "", cells.length > 6 ? cells[6] : "0", cells.length > 7 ? cells[7] : "0"});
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

    void loadCatalogImages(int modelRow) {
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

}

