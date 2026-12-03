package org.example.socket;

import java.io.*;
import java.net.*;
import java.sql.SQLException;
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
        try(s;var in=new DataInputStream(s.getInputStream());var out=new DataOutputStream(s.getOutputStream())){
            s.setSoTimeout(15*60*1000); // 15분 동안 요청이 없으면 연결을 끊는다. (자리 비움 후 로그아웃 방지, 2분 → 15분)
            LoginUser user=null;

            while(true){
                Packet p;

                try{
                    p=Packet.read(in);
                }catch(Packet.Format e){
                    new Packet(e.type,FORMAT_ERROR,"패킷 형식 오류").write(out);
                    return;
                }

                if(p==null)return;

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

                try{
                    new Packet(p.type(),code,body).write(out);
                }catch(Packet.Format e){
                    new Packet(p.type(),INVALID_STATE,"응답 크기 한도 초과").write(out);
                }
                if(kick)return; // [강제 로그아웃] try-with-resources가 소켓을 닫는다.
            }
        }catch(IOException ignored){}
    }
}