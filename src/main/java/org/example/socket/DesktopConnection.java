package org.example.socket;

import java.io.*;
import java.net.*;
import java.util.Locale;
import javax.swing.JOptionPane;

final class DesktopConnection {
    private static final int CONNECT_TIMEOUT_MS = 4000;
    private static final int READ_TIMEOUT_MS = 120000;

    private Socket socket;
    private DataInputStream in;
    private DataOutputStream out;

    private final int port;
    private final String serverIP;

    DesktopConnection(int port) {
        this.port = port;

        String input = JOptionPane.showInputDialog(
                null,
                "서버 컴퓨터의 IP 주소를 입력하세요.",
                "127.0.0.1"
        );

        if(input == null || input.trim().isEmpty()){
            serverIP = "127.0.0.1";
        }else{
            serverIP = input.trim();
        }
    }

    Socket session() {
        return socket;
    }

    // [강제 로그아웃] 3초 세션 확인과 사용자 요청이 한 연결을 같이 쓰므로 한 번에 하나씩만 보낸다.
    synchronized Packet exchange(int t, String body) throws IOException {
        boolean quiet = t == 26; // 세션 확인은 로그를 찍지 않는다.
        try {
            if (socket == null) {
                socket = new Socket();

                socket.connect(
                        new InetSocketAddress(serverIP, port),
                        CONNECT_TIMEOUT_MS
                );

                socket.setSoTimeout(READ_TIMEOUT_MS);

                in = new DataInputStream(socket.getInputStream());
                out = new DataOutputStream(socket.getOutputStream());

                System.out.println("[CONNECTED] " + serverIP + ":" + port);
            }

            long started = System.nanoTime();

            if (!quiet) System.out.printf(
                    "%n[CLIENT -> SERVER] TYPE=0x%02X CODE=0x00 LENGTH=%d | %s 요청%n",
                    t,
                    body.getBytes(java.nio.charset.StandardCharsets.UTF_8).length,
                    operation(t)
            );

            new Packet(t, Packet.REQUEST, body).write(out);

            Packet p = Packet.read(in);

            if(p != null && !quiet){
                System.out.printf(Locale.ROOT,
                        "[SERVER -> CLIENT] TYPE=0x%02X CODE=0x%02X LENGTH=%d RESULT=%s TIME=%.2f ms | %s | %s%n",
                        p.type(),
                        p.code(),
                        p.body().getBytes(java.nio.charset.StandardCharsets.UTF_8).length,
                        colored(p.code()==Packet.SUCCESS && p.type()==t),
                        (System.nanoTime()-started)/1e6,
                        operation(t), message(t, p)
                );
            }

            if (p == null || p.type() != t) {
                throw new IOException("서버 연결이 종료되었거나 응답 형식이 다릅니다.");
            }

            return p;

        } catch (IOException e) {
            System.err.println("[CLIENT ERROR] " + e.getMessage());
            disconnect();
            throw e;
        }
    }

    private static String operation(int t) {
        return switch (t) {
            case 1 -> "로그인"; case 2 -> "프로젝트 등록";
            case 3 -> "프로젝트 조회"; case 4 -> "후원";
            case 5 -> "좋아요 등록"; case 6 -> "리뷰 저장";
            case 7 -> "프로젝트 수정"; case 8 -> "리워드 등록";
            case 9 -> "프로젝트 승인 신청"; case 10 -> "후원 내역 조회";
            case 11 -> "회원가입"; case 12 -> "내 프로젝트 조회";
            case 13 -> "프로젝트 승인 심사"; case 14 -> "펀딩 관리 조회";
            case 15 -> "개인정보 조회"; case 16 -> "프로젝트 목록 조회";
            case 17 -> "리워드 사진 조회"; case 18 -> "프로젝트 대표 사진 조회";
            case 19 -> "개인정보 수정"; case 20 -> "좋아요 목록 조회";
            case 21 -> "좋아요 취소"; case 22 -> "후원 취소";
            case 23 -> "리뷰 조회"; case 24 -> "회원 목록 조회";
            case 25 -> "회원 상태 변경"; case 26 -> "세션 확인";
            case 27 -> "프로젝트 삭제 요청"; case 28 -> "삭제 처리 내역 조회";
            case 29 -> "삭제 요청 목록 조회"; case 30 -> "프로젝트 삭제 심사";
            default -> String.format("기타 요청(0x%02X)", t);
        };
    }

    private static String colored(boolean success) {
        String label = success ? "SUCCESS" : "ERROR";
        if (System.getenv("NO_COLOR") != null || "dumb".equals(System.getenv("TERM"))) return label;
        return (success ? "\u001B[32m" : "\u001B[31m") + label + "\u001B[0m";
    }

    private static String oneLine(String value) {
        String clean = value.replaceAll("[\\p{Cntrl}]", " ").strip();
        return clean.length() > 240 ? clean.substring(0, 240) + "…" : clean;
    }

    private static String message(int t, Packet p) {
        if (p.type() != t) return "응답 TYPE 불일치";
        if (p.code() != Packet.SUCCESS) {
            return p.body().isBlank() ? "서버 오류 (CODE=" + p.code() + ")" : oneLine(p.body());
        }
        // 조회 응답에는 개인정보, 테이블 데이터, Base64 이미지가 포함될 수 있다.
        // 실제 완료 문구를 반환하는 변경 요청만 응답 본문을 로그에 표시한다.
        return switch (t) {
            case 5, 6, 7, 8, 9, 11, 13, 19, 21, 22, 25, 27, 30 ->
                    p.body().isBlank() ? operation(t) + " 성공" : oneLine(p.body());
            default -> operation(t) + " 성공";
        };
    }

    void disconnect() {
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ignored) {}
        }

        socket = null;
    }
}