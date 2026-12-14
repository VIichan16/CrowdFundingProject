package org.example.socket;

import java.io.*;
import java.net.*;
import java.sql.SQLException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.*;
import org.example.dto.LoginUser;
import org.example.service.AuthService;
import static org.example.socket.Packet.*;

public final class SocketServer {
    public static void main(String[] args)throws IOException {
        int port=args.length==0?9090:Integer.parseInt(args[0]);
        var pool=new ThreadPoolExecutor(16,16,0,TimeUnit.SECONDS,new SynchronousQueue<>());

        try(var server=new ServerSocket(port)){
            System.out.println("Socket server: "+server.getLocalSocketAddress());

            while(true){
                var s=server.accept();
                try{
                    pool.execute(()->serve(s));
                }catch(RejectedExecutionException e){
                    s.close();
                }
            }
        }finally{
            pool.shutdownNow();
        }
    }

    private static void serve(Socket s){
        String remote = String.valueOf(s.getRemoteSocketAddress());
        System.out.printf("[CONNECTED] CLIENT=%s%n", remote);
        try(s;var in=new DataInputStream(s.getInputStream());var out=new DataOutputStream(s.getOutputStream())){
            s.setSoTimeout(15*60*1000); // 15분 동안 요청이 없으면 연결을 끊는다. (자리 비움 후 로그아웃 방지, 2분 → 15분)
            LoginUser user=null;

            while(true){
                Packet p;

                try{
                    p=Packet.read(in);
                }catch(Packet.Format e){
                    Packet response = new Packet(e.type,FORMAT_ERROR,"패킷 형식 오류");
                    response.write(out);
                    logResponse(remote, response, System.nanoTime());
                    return;
                }

                if(p==null)return;

                long started = System.nanoTime();
                boolean quiet = p.type() == 26;
                if (!quiet) System.out.printf(Locale.ROOT,
                        "[CLIENT -> SERVER] CLIENT=%s TYPE=0x%04X CODE=0x%04X LENGTH=%d | %s 요청%n",
                        remote, p.type(), p.code(), length(p), operation(p.type()));

                int code=SUCCESS;
                String body;
                boolean kick=false; // [강제 로그아웃] 응답을 보낸 뒤 연결을 끊는다.

                try{
                    if(p.code()!=REQUEST||p.type()<1||p.type()>30) // [강제 로그아웃] TYPE 26 = 세션 확인
                        throw new Operations.Failure(FORMAT_ERROR,"TYPE 또는 CODE 오류");

                    String[] fields=p.body().isEmpty()?new String[0]:p.body().split("\t",-1);

                    if(user!=null && p.type()!=1){
                        String status=null;
                        try(var c=org.example.persistence.DBConnection.getConnection();var ps=Operations.stmt(c,"SELECT status FROM users WHERE id=? AND role=?",user.getId(),user.getRole());var rs=ps.executeQuery()){
                            if(rs.next())status=rs.getString(1);
                        }
                        if(!"ACTIVE".equals(status)){
                            // [강제 로그아웃] 정지·탈퇴된 계정은 CODE 9로 알리고 연결을 끊는다.
                            user=null; kick=true;
                            throw new Operations.Failure(ACCOUNT_RESTRICTED,"SUSPENDED".equals(status)?"관리자에 의해 이용이 정지되었습니다.":"관리자에 의해 강제 탈퇴되었습니다.");
                        }
                    }

                    if(p.type()==1){
                        user=null;
                        Operations.arity(fields,2);
                        Operations.text(fields[0]);
                        Operations.text(fields[1]);

                        user=AuthService.login(fields[0],fields[1]);

                        if(user==null)
                            throw new Operations.Failure(PERMISSION_DENIED,"로그인 실패");

                        body=user.getRole()+"\t"+user.getName();

                    }else if(p.type()==26){
                        // [강제 로그아웃] 세션 확인: 위의 상태 검사를 통과했으면 OK
                        if(user==null)throw new Operations.Failure(PERMISSION_DENIED,"로그인이 필요합니다.");
                        body="OK";
                    }else if(p.type()==11 && user!=null){
                        throw new Operations.Failure(PERMISSION_DENIED,"로그아웃 후 가입하세요.");
                    }else{
                        body=Operations.run(p.type(),fields,user);
                    }

                }catch(Operations.Failure e){
                    code=e.code;
                    body=e.getMessage();
                }catch(IllegalArgumentException|java.time.DateTimeException e){
                    code=INVALID_INPUT;
                    body="입력값을 확인하세요.";
                }catch(SQLException|org.apache.ibatis.exceptions.PersistenceException|ExceptionInInitializerError|NoClassDefFoundError e){
                    code=DATABASE_ERROR;
                    body="DB 처리 오류";
                    System.err.println(e.getClass().getSimpleName());
                }catch(Exception e){
                    code=DATABASE_ERROR;
                    body="요청 처리 오류";
                    System.err.println(e.getClass().getSimpleName());
                }

                Packet response = new Packet(p.type(),code,body);
                try{
                    response.write(out);
                }catch(Packet.Format e){
                    response = new Packet(p.type(),INVALID_STATE,"응답 크기 한도 초과");
                    response.write(out);
                }
                if (!quiet || response.code() != SUCCESS) logResponse(remote, response, started);
                if(kick)return; // [강제 로그아웃] try-with-resources가 소켓을 닫는다.
            }
        }catch(IOException e){
            System.err.printf("[CLIENT ERROR] CLIENT=%s %s%n", remote, e.getClass().getSimpleName());
        }finally{
            System.out.printf("[DISCONNECTED] CLIENT=%s%n", remote);
        }
    }

    private static int length(Packet p) {
        return p.body().getBytes(StandardCharsets.UTF_8).length;
    }

    private static void logResponse(String remote, Packet p, long started) {
        boolean success = p.code() == SUCCESS;
        System.out.printf(Locale.ROOT,
                "[SERVER -> CLIENT] CLIENT=%s TYPE=0x%04X CODE=0x%04X LENGTH=%d RESULT=%s TIME=%.2f ms | %s | %s%n",
                remote, p.type(), p.code(), length(p), success ? "SUCCESS" : "ERROR",
                (System.nanoTime()-started)/1e6, operation(p.type()),
                operation(p.type()) + (success ? " 성공" : " 실패"));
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
            default -> String.format("기타 요청(0x%04X)", t);
        };
    }

}