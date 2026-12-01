package org.example.socket;
import java.sql.*;
import java.time.LocalDate;
import java.math.BigDecimal;
import org.example.dto.LoginUser;
import org.example.persistence.DBConnection;
import org.example.service.*;
import org.example.common.BusinessException;
import static org.example.socket.Packet.*;
final class Operations {
    static final class Failure extends Exception {final int code;Failure(int code,String msg){super(msg);this.code=code;}}
    static void require(boolean ok,int code,String msg)throws Failure{if(!ok)throw new Failure(code,msg);}
    static void arity(String[] f,int n)throws Failure{require(f.length==n,FORMAT_ERROR,"필드 개수 오류");}
    static String text(String v)throws Failure{require(!v.isBlank(),INVALID_INPUT,"빈 입력값");return v;}
    // [#6] DB 칸 크기를 넘는 값은 DB에 보내기 전에 정확한 문구로 거절한다. (VARCHAR는 글자 수, TEXT는 65,535바이트)
    static String text(String v,int maxChars,String label)throws Failure{
        text(v);require(v.codePointCount(0,v.length())<=maxChars,INVALID_INPUT,label+"은(는) "+maxChars+"자 이하로 입력하세요.");return v;
    }
    static String longText(String v,String label)throws Failure{
        require(v.getBytes(java.nio.charset.StandardCharsets.UTF_8).length<=65535,INVALID_INPUT,label+"이(가) 너무 깁니다. (한글 약 2만 자 이하)");return v;
    }
    static int positive(String v)throws Failure{int x=Integer.parseInt(v);require(x>0,INVALID_INPUT,"양의 정수가 필요합니다.");return x;}
    static BigDecimal money(String v)throws Failure{require(v.matches("[0-9]{1,16}(\\.[0-9]{1,2})?"),INVALID_INPUT,"금액 형식 오류");
        // [#6] DB 금액 칸은 DECIMAL(15,2) → 정수 부분 13자리까지
        require(new BigDecimal(v).compareTo(new BigDecimal("10000000000000"))<0,INVALID_INPUT,"금액은 9,999,999,999,999원 이하로 입력하세요.");var x=new BigDecimal(v);require(x.signum()>0,INVALID_INPUT,"금액은 0보다 커야 합니다.");return x;}
    // ▼▼▼ [P 대표 사진 검사·저장] 등록(TYPE 2)과 수정(TYPE 7)이 같이 쓴다. 거절 이유는 문구 그대로 화면에 간다. ▼▼▼
    static java.nio.file.Path saveProjectImage(String base64)throws Failure{
        byte[] bytes;
        // Base64가 깨지면 IllegalArgumentException → SocketServer가 "입력값을 확인하세요."로 뭉개므로 여기서 문구로 바꾼다.
        try{bytes=java.util.Base64.getDecoder().decode(base64);}
        catch(IllegalArgumentException e){throw new Failure(INVALID_INPUT,"사진 데이터가 올바르지 않습니다. 다시 선택하세요.");}
        require(bytes.length<=2*1024*1024,INVALID_INPUT,"사진은 2 MiB 이하로 줄여 주세요."); // [#4] 화면과 같은 한도
        boolean jpeg=bytes.length>=3&&(bytes[0]&255)==0xFF&&(bytes[1]&255)==0xD8&&(bytes[2]&255)==0xFF;
        boolean png=bytes.length>=8&&java.util.Arrays.equals(java.util.Arrays.copyOf(bytes,8),new byte[]{(byte)137,80,78,71,13,10,26,10});
        require(jpeg||png,INVALID_INPUT,"JPG 또는 PNG 사진만 등록할 수 있습니다."); // 확장자가 아니라 파일 앞부분으로 판별
        var file=java.nio.file.Path.of("project-images").resolve(java.util.UUID.randomUUID()+(jpeg?".jpg":".png"));
        try{java.nio.file.Files.createDirectories(file.getParent());java.nio.file.Files.write(file,bytes,java.nio.file.StandardOpenOption.CREATE_NEW);}
        catch(java.io.IOException e){deleteImage(file,e);throw new Failure(DATABASE_ERROR,"사진을 저장하지 못했습니다.");}
        return file;
    }
    /** DB 처리가 실패하면 방금 저장한 사진 파일을 지운다. (지우다 난 오류는 원래 오류에 붙여 둔다) */
    static void deleteImage(java.nio.file.Path file,Exception cause){
        try{java.nio.file.Files.deleteIfExists(file);}catch(java.io.IOException cleanup){cause.addSuppressed(cleanup);}
    }
    static String imagePath(java.nio.file.Path file){return file.toString().replace('\\','/');}
    // ▲▲▲ [P 대표 사진 검사·저장 끝] ▲▲▲
    // ▼▼▼ [탈퇴 정리] 메이커: 진행중 → 후원 전부 취소 + '실패', 대기 → 삭제. 끝난 프로젝트는 그대로. ▼▼▼
    static String withdrawMaker(Connection c,int makerId)throws SQLException{
        var live=new java.util.ArrayList<Integer>();
        try(var ps=stmt(c,"SELECT project_id FROM project WHERE maker_id=? AND project_status='진행중' ORDER BY project_id FOR UPDATE",makerId);var rs=ps.executeQuery()){while(rs.next())live.add(rs.getInt(1));}
        int canceled=0;
        for(int pid:live){
            canceled+=update(c,"UPDATE funding SET funding_status='취소',canceled_at=CURRENT_TIMESTAMP WHERE project_id=? AND funding_status='후원완료'",pid);
            update(c,"UPDATE project SET project_status='실패' WHERE project_id=?",pid);
        }
        var waiting=new java.util.ArrayList<Integer>();
        try(var ps=stmt(c,"SELECT p.project_id FROM project p WHERE p.maker_id=? AND p.project_status='대기' AND NOT EXISTS (SELECT 1 FROM funding f WHERE f.project_id=p.project_id) ORDER BY p.project_id FOR UPDATE",makerId);var rs=ps.executeQuery()){while(rs.next())waiting.add(rs.getInt(1));}
        for(int pid:waiting){
            update(c,"UPDATE project_deletion_history SET state='삭제 완료',decision_reason='회원 강제 탈퇴에 따른 삭제',decided_at=CURRENT_TIMESTAMP WHERE project_id=? AND state='대기'",pid);
            update(c,"DELETE FROM approval_history WHERE project_id=?",pid);
            update(c,"DELETE FROM reward WHERE project_id=?",pid);
            update(c,"DELETE FROM project WHERE project_id=?",pid); // 좋아요·리뷰는 ON DELETE CASCADE
        }
        return "강제 탈퇴 완료 · 진행 중 프로젝트 "+live.size()+"개 중단(후원 "+canceled+"건 취소) · 대기 프로젝트 "+waiting.size()+"개 삭제";
    }
    // [탈퇴 정리] 서포터: 진행중 프로젝트의 후원 취소 + 한정 수량 복구, 좋아요 삭제. 끝난 후원·리뷰·배송지는 그대로.
    static String withdrawSupporter(Connection c,int supporterId)throws SQLException{
        record Pledge(int fundingId,int projectId,Integer rewardId,int quantity){}
        var list=new java.util.ArrayList<Pledge>();
        try(var ps=stmt(c,"SELECT f.funding_id,f.project_id,f.reward_id,f.quantity FROM funding f JOIN project p ON p.project_id=f.project_id WHERE f.supporter_id=? AND f.funding_status='후원완료' AND p.project_status='진행중' ORDER BY f.project_id,f.funding_id FOR UPDATE",supporterId);var rs=ps.executeQuery()){
            while(rs.next())list.add(new Pledge(rs.getInt(1),rs.getInt(2),rs.getObject(3)==null?null:rs.getInt(3),rs.getInt(4)));
        }
        for(var p:list){
            if(p.rewardId()!=null)update(c,"UPDATE reward SET remaining_quantity=remaining_quantity+? WHERE reward_id=? AND project_id=? AND remaining_quantity IS NOT NULL",p.quantity(),p.rewardId(),p.projectId());
            update(c,"UPDATE funding SET funding_status='취소',canceled_at=CURRENT_TIMESTAMP WHERE funding_id=? AND funding_status='후원완료'",p.fundingId());
        }
        int likes=update(c,"DELETE FROM project_like WHERE supporter_id=?",supporterId);
        return "강제 탈퇴 완료 · 진행 중 후원 "+list.size()+"건 취소 · 좋아요 "+likes+"개 삭제";
    }
    // ▲▲▲ [탈퇴 정리] ▲▲▲

    static PreparedStatement stmt(Connection c,String sql,Object... args)throws SQLException{
        var p=c.prepareStatement(sql);try{for(int i=0;i<args.length;i++)p.setObject(i+1,args[i]);return p;}catch(SQLException e){p.close();throw e;}
    }
    static int update(Connection c,String sql,Object... args)throws SQLException{try(var p=stmt(c,sql,args)){return p.executeUpdate();}}
    static boolean exists(Connection c,String sql,Object... args)throws SQLException{try(var p=stmt(c,sql,args);var r=p.executeQuery()){return r.next();}}
    static String rows(Connection c,String sql,Object... args)throws SQLException{
        try(var p=stmt(c,sql,args);var r=p.executeQuery()){
            var b=new StringBuilder();int n=r.getMetaData().getColumnCount();
            for(int i=1;i<=n;i++){if(i>1)b.append('\t');b.append(r.getMetaData().getColumnLabel(i));}
            while(r.next()){b.append('\n');for(int i=1;i<=n;i++){if(i>1)b.append('\t');String v=r.getString(i);if(v!=null)b.append(v.replace("\\","\\\\").replace("\t","\\t").replace("\r","\\r").replace("\n","\\n"));}}
            return b.toString();
        }
    }
    static boolean visible(String status){return java.util.Set.of("진행중","성공","종료","실패").contains(status);}
    static String project(Connection c,int id,LoginUser u,boolean owner,boolean lock)throws Exception{
        try(var p=stmt(c,"SELECT maker_id,project_status FROM project WHERE project_id=? AND NOT EXISTS (SELECT 1 FROM project_deletion_history dh WHERE dh.project_id=project.project_id AND dh.state='삭제 완료')"+(lock?" FOR UPDATE":""),id);var r=p.executeQuery()){
            require(r.next(),NOT_FOUND,"프로젝트 없음"); boolean own=r.getLong(1)==u.getId();String status=r.getString(2);
            require(owner?own:(own||visible(status)),PERMISSION_DENIED,"프로젝트 접근 권한 없음");return status;
        }
    }
    static Object[] projectFields(String[] f,int offset)throws Exception{
        var start=LocalDate.parse(f[offset+4]);var end=LocalDate.parse(f[offset+5]);require(!end.isBefore(start),INVALID_INPUT,"종료일이 시작일보다 빠릅니다.");
        // [#3] 화면뿐 아니라 서버에서도 과거 시작일을 막는다. (콘솔 클라이언트 포함, 등록·수정 공통)
        require(!start.isBefore(LocalDate.now()),INVALID_INPUT,"시작일은 오늘 이후로 입력하세요.");
        return new Object[]{text(f[offset],200,"제목"),text(f[offset+1],50,"카테고리"),longText(f[offset+2],"설명"),money(f[offset+3]),Date.valueOf(start),Date.valueOf(end)};
    }
    // ▼▼▼ [프로젝트 상태 자동 전환 시작] ▼▼▼
    /**
     * 종료일이 지난 '진행중' 프로젝트를 모금액에 따라 '성공' 또는 '실패'로 바꾼다.
     * 요청을 처리하기 전에 매번 호출한다. 바꿀 프로젝트가 없으면 조회 1번으로 끝난다.
     *
     * 동시성: 후원(TYPE 4)·후원 취소(TYPE 22)와 같은 순서로 project 행을 먼저 FOR UPDATE로 잠근다.
     * 마감 직전에 들어온 후원이 커밋될 때까지 기다린 뒤 모금액을 계산하므로 방금 들어온 후원도 판정에 포함된다.
     * funding 행은 잠그지 않고 읽기만 하므로 후원 INSERT와 교착 상태가 생기지 않는다.
     * 프로젝트마다 짧은 트랜잭션으로 처리하고, 실패해도 원래 요청은 그대로 진행한다. (다음 요청에서 다시 시도)
     */
    static void closeExpiredProjects(){
        try(var c=DBConnection.getConnection()){
            var expired=new java.util.ArrayList<Integer>();
            try(var p=stmt(c,"SELECT project_id FROM project WHERE project_status='진행중' AND end_date<CURRENT_DATE");var r=p.executeQuery()){
                while(r.next())expired.add(r.getInt(1));
            }
            for(int id:expired){
                c.setAutoCommit(false);
                try{
                    // 잠근 뒤 조건을 다시 확인한다. 다른 요청이 먼저 처리했으면 건너뛴다.
                    if(exists(c,"SELECT 1 FROM project WHERE project_id=? AND project_status='진행중' AND end_date<CURRENT_DATE FOR UPDATE",id)){
                        update(c,"UPDATE project SET project_status=CASE WHEN COALESCE((SELECT SUM(f.funding_amount) FROM funding f WHERE f.project_id=? AND f.funding_status='후원완료'),0)>=target_amount THEN '성공' ELSE '실패' END WHERE project_id=?",id,id);
                    }
                    c.commit();
                }catch(SQLException e){try{c.rollback();}catch(SQLException r){e.addSuppressed(r);}throw e;}
                finally{c.setAutoCommit(true);}
            }
        }catch(SQLException|RuntimeException|ExceptionInInitializerError|NoClassDefFoundError e){
            System.err.println("프로젝트 상태 자동 전환 실패(다음 요청에서 재시도): "+e.getClass().getSimpleName());
        }
    }
    // ▲▲▲ [프로젝트 상태 자동 전환 끝] ▲▲▲
    // ▼▼▼ [N3 목록 필터·정렬 동적 쿼리 시작] ▼▼▼
    // TYPE 16 요청 본문: 빈 본문(조건 없음) 또는 "카테고리 | 상태 | 검색어 | 정렬" 4칸. 빈 칸은 조건 없음.
    // SQL은 resources/mapper/ProjectMapper.xml(MyBatis <where>·<if>·<choose>)이 조건에 따라 만든다.
    static final java.util.Set<String> LIST_STATES=java.util.Set.of("","진행중","성공","실패","종료","대기","마감");
    static final java.util.Set<String> LIST_SORTS=java.util.Set.of("","id_asc","id_desc","name","category","status","amount","deadline","like");
    static final String[] LIST_COLUMNS={"project_id","project_name","category","project_status","target_amount","end_date","like_count","pledged_amount"};
    static String searchProjects(String[] f,LoginUser u)throws Failure{
        String category=f.length==4?f[0].trim():"",state=f.length==4?f[1].trim():"",keyword=f.length==4?f[2].trim():"",sort=f.length==4?f[3].trim():"";
        require(category.length()<=50,INVALID_INPUT,"카테고리는 50자 이하로 입력하세요.");
        require(keyword.length()<=100,INVALID_INPUT,"검색어는 100자 이하로 입력하세요.");
        require(LIST_STATES.contains(state),INVALID_INPUT,"상태 조건 오류");
        require(LIST_SORTS.contains(sort),INVALID_INPUT,"정렬 조건 오류");
        var filter=new org.example.persistence.DTO.ProjectFilterDTO(u==null?-1:u.getId(),category,state,keyword,sort);
        java.util.List<java.util.Map<String,Object>> list;
        try(var session=org.example.persistence.MyBatisConnectionFactory.openSession()){
            list=session.getMapper(org.example.persistence.mapper.ProjectMapper.class).searchProjects(filter);
        }
        var b=new StringBuilder(String.join("\t",LIST_COLUMNS));
        for(var row:list){
            b.append('\n');
            for(int i=0;i<LIST_COLUMNS.length;i++){
                if(i>0)b.append('\t');
                Object v=row.get(LIST_COLUMNS[i]);
                String text=v==null?"":v instanceof BigDecimal d?d.toPlainString():v.toString();
                b.append(text.replace("\\","\\\\").replace("\t","\\t").replace("\r","\\r").replace("\n","\\n"));
            }
        }
        return b.toString();
    }
    // ▲▲▲ [N3 목록 필터·정렬 동적 쿼리 끝] ▲▲▲
    static String run(int t,String[] f,LoginUser u)throws Exception{
        if(t==11){
            require(f.length==4||f.length==5,FORMAT_ERROR,"필드 개수 오류");
            String signupRole=f.length==5?f[4].trim().toUpperCase(java.util.Locale.ROOT):"SUPPORTER"; // [S2] "maker " 같은 입력도 허용
            require("MAKER".equals(signupRole)||"SUPPORTER".equals(signupRole),INVALID_INPUT,"메이커 또는 서포터만 가입할 수 있습니다.");
            // 회원가입 실패 원인을 그대로 알려 준다. (SocketServer는 IllegalArgumentException을 "입력값을 확인하세요."로 바꾸므로 여기서 변환)
            try{AuthService.register(f[0],f[1],f[2],f[3],signupRole);}
            catch(NumberFormatException e){throw e;}
            catch(IllegalArgumentException e){throw new Failure(INVALID_INPUT,e.getMessage()==null||e.getMessage().isBlank()?"입력값을 확인하세요.":e.getMessage());}
            catch(SQLIntegrityConstraintViolationException e){throw new Failure(INVALID_INPUT,"이미 사용 중인 아이디 또는 전화번호입니다.");}
            return "회원가입 완료";}
        if(t==16){
            boolean pending=f.length==1&&f[0].equals("pending");
            if(pending)require(u!=null&&"ADMIN".equals(u.getRole()),PERMISSION_DENIED,"관리자 전용입니다.");
            else require(f.length==0||f.length==4,FORMAT_ERROR,"필드 개수 오류");
            closeExpiredProjects();
            if(pending){
                try(var c=DBConnection.getConnection()){
                    return rows(c,"SELECT p.project_id,p.project_name,p.category,p.project_status FROM project p WHERE p.project_status='대기' AND (SELECT a.action FROM approval_history a WHERE a.project_id=p.project_id ORDER BY a.history_id DESC LIMIT 1) IN ('신청','재신청') ORDER BY p.project_id DESC");
                }
            }
            return searchProjects(f,u);
        }
        // 프로젝트 상세 조회는 비로그인 사용자도 허용한다. (목록 조회와 동일하게 공개 상태만)
        if(t==3 && f.length==1 && u==null){
            int id=positive(f[0]);
            closeExpiredProjects();
            try(var c=DBConnection.getConnection()){
                require(exists(c,"SELECT 1 FROM project WHERE project_id=? AND NOT EXISTS (SELECT 1 FROM project_deletion_history dh WHERE dh.project_id=project.project_id AND dh.state='삭제 완료') AND project_status IN ('진행중','성공','종료','실패')",id),NOT_FOUND,"공개된 프로젝트가 아닙니다.");
                String amount="COALESCE((SELECT SUM(f.funding_amount) FROM funding f WHERE f.project_id=project.project_id AND f.funding_status='후원완료'),0)";
                String detail="SELECT project_id,project_name,category,description,target_amount,start_date,end_date,project_status,"+amount+" AS pledged_amount,ROUND(100*"+amount+"/NULLIF(target_amount,0),2) AS achievement_pct,0 AS liked,(SELECT COUNT(*) FROM project_like lc WHERE lc.project_id=project.project_id) AS like_count FROM project";
                return rows(c,detail+" WHERE project_id=?",id)+"\n\n"+rows(c,"SELECT reward_id,reward_name,description,required_amount,remaining_quantity FROM reward WHERE project_id=? ORDER BY reward_id LIMIT 50",id);
            }
        }
        if(u==null && t!=17 && t!=18 && t!=23)require(false,PERMISSION_DENIED,"로그인이 필요합니다.");
        if(t==27||t==28||t==2||t==7||t==8||t==9||t==12)require("MAKER".equals(u.getRole()),PERMISSION_DENIED,"메이커 전용입니다.");
        if(t==4||t==5||t==6||t==10||t==20||t==21||t==22)require("SUPPORTER".equals(u.getRole()),PERMISSION_DENIED,"후원자 전용입니다.");
        if(t==29||t==30||t==13||t==14||t==24||t==25) require("ADMIN".equals(u.getRole()),PERMISSION_DENIED,"관리자 전용입니다.");
        closeExpiredProjects(); // 로그인·권한 확인을 통과한 요청은 처리 전에 만료 프로젝트를 먼저 정리한다.
        try(var c=DBConnection.getConnection()){
            if(t==4){arity(f,3);int id=positive(f[0]),rid=positive(f[1]),qty=positive(f[2]);project(c,id,u,false,false);
                require(exists(c,"SELECT 1 FROM reward WHERE project_id=? AND reward_id=?",id,rid),NOT_FOUND,"리워드 없음");
                // [W1 메이커②] 메이커가 정지·탈퇴 상태면 새 후원을 받지 않는다. (기존 후원·취소는 그대로)
                require(exists(c,"SELECT 1 FROM project p JOIN users m ON m.id=p.maker_id WHERE p.project_id=? AND m.status='ACTIVE'",id),INVALID_STATE,"메이커 계정이 이용 제한 상태라 지금은 후원할 수 없습니다.");
                try{return FundingService.applyReward(c,u.getId(),id,rid,qty).toPlainString();}catch(BusinessException e){throw new Failure(INVALID_STATE,e.getMessage());}
            }
            if(t==25 || (t>=27 && t<=30)) ProjectDeletion.ensureTable(c);
            c.setAutoCommit(false);
            try{String result=execute(c,t,f,u);c.commit();return result;}catch(Exception e){try{c.rollback();}catch(SQLException r){e.addSuppressed(r);}throw e;}
        }
    }
    // ▼▼▼ [④ 서포터·배송지] 기본 배송지 저장 (TYPE 19, 서포터) ▼▼▼
    // f[6..10] = 수령인, 수령인 연락처, 우편번호, 기본 주소, 상세 주소. 다섯 칸이 모두 비면 배송지를 바꾸지 않는다.
    static void saveDefaultAddress(Connection c,long uid,String[] f)throws Failure,SQLException{
        String recipient=f[6].trim(),rPhone=f[7].trim(),postal=f[8].trim(),base=f[9].trim(),detail=f[10].trim();
        if((recipient+rPhone+postal+base+detail).isEmpty())return;
        require(!recipient.isEmpty()&&!rPhone.isEmpty()&&!postal.isEmpty()&&!base.isEmpty(),INVALID_INPUT,"배송지는 수령인, 수령인 연락처, 우편번호, 기본 주소를 모두 입력하세요. (상세 주소는 선택)");
        require(recipient.length()<=50,INVALID_INPUT,"수령인은 50자 이하로 입력하세요.");
        String digits=rPhone.replaceAll("[- ]","");
        require(digits.matches("[0-9]{10,11}"),INVALID_INPUT,"수령인 연락처는 숫자 10~11자리로 입력하세요.");
        rPhone=digits.length()==11?digits.substring(0,3)+"-"+digits.substring(3,7)+"-"+digits.substring(7):digits.substring(0,3)+"-"+digits.substring(3,6)+"-"+digits.substring(6);
        require(postal.matches("[0-9]{5}"),INVALID_INPUT,"우편번호는 숫자 5자리로 입력하세요.");
        require(base.length()<=255&&detail.length()<=255,INVALID_INPUT,"주소는 255자 이하로 입력하세요.");
        // 같은 회원의 동시 저장으로 기본 배송지가 두 개 생기지 않도록 회원 행을 먼저 잠근다.
        require(exists(c,"SELECT 1 FROM users WHERE id=? FOR UPDATE",uid),NOT_FOUND,"회원정보를 찾을 수 없습니다.");
        // 잠금 읽기(FOR UPDATE)로 조회해야 트랜잭션 시작 때의 스냅샷이 아니라 방금 커밋된 배송지까지 보인다.
        Integer addressId=null;
        try(var p=stmt(c,"SELECT address_id FROM shipping_address WHERE user_id=? AND is_default=TRUE ORDER BY address_id LIMIT 1 FOR UPDATE",uid);var r=p.executeQuery()){
            if(r.next())addressId=r.getInt(1);
        }
        if(addressId==null)update(c,"INSERT INTO shipping_address(user_id,address_name,recipient_name,recipient_phone,postal_code,base_address,detail_address,is_default) VALUES (?,'기본 배송지',?,?,?,?,?,TRUE)",uid,recipient,rPhone,postal,base,detail);
        else update(c,"UPDATE shipping_address SET recipient_name=?,recipient_phone=?,postal_code=?,base_address=?,detail_address=? WHERE address_id=? AND user_id=?",recipient,rPhone,postal,base,detail,addressId,uid);
    }
    // ▲▲▲ [④ 서포터·배송지 끝] ▲▲▲
    static String summary(Connection c,String where,Object... args)throws SQLException{
        String amount="COALESCE((SELECT SUM(f.funding_amount) FROM funding f WHERE f.project_id=p.project_id AND f.funding_status='후원완료'),0)";
        return rows(c,"SELECT p.project_id,p.project_name,p.project_status,u.name AS maker,p.target_amount,"+amount+" AS pledged_amount,ROUND(100*"+amount+"/NULLIF(p.target_amount,0),2) AS achievement_pct,(SELECT action FROM approval_history a WHERE a.project_id=p.project_id ORDER BY history_id DESC LIMIT 1) AS approval,(SELECT reason FROM approval_history a WHERE a.project_id=p.project_id ORDER BY history_id DESC LIMIT 1) AS reason,(SELECT COUNT(DISTINCT f.supporter_id) FROM funding f WHERE f.project_id=p.project_id AND f.funding_status='후원완료') AS supporter_count FROM project p JOIN users u ON u.id=p.maker_id"+where+" ORDER BY p.project_id DESC LIMIT 50",args);
    }
    static String registerRewardImages(Connection c,String[] f,LoginUser u)throws Exception{
        require(f.length>=7&&(f.length-2)%5==0,FORMAT_ERROR,
                "사진 포함 리워드 필드 개수 오류 (수신 필드: "+f.length+", 프로젝트 ID 이후 필드는 5개씩 필요)");
        int id=positive(f[1]);require("대기".equals(project(c,id,u,true,true)),INVALID_STATE,"대기 중인 프로젝트만 처리할 수 있습니다.");
        String last=MakerService.findLastApprovalAction(c,id);
        require(last==null||last.equals("거절"),INVALID_STATE,"이미 신청했거나 처리된 프로젝트입니다.");
        var files=new java.util.ArrayList<java.nio.file.Path>();
        try{
            for(int i=2;i<f.length;i+=5){
                int qty=Integer.parseInt(f[i+3]);require(qty>=0,INVALID_INPUT,"수량은 0 이상이어야 합니다.");Integer q=qty==0?null:qty;
                String path=null;
                if(!f[i+4].isEmpty()){
                    byte[] bytes=java.util.Base64.getDecoder().decode(f[i+4]);
                    require(bytes.length>=8&&bytes.length<=2 * 1024 * 1024,INVALID_INPUT,"리워드 사진은 2 MiB 이하로 선택하세요.");
                    boolean jpeg=(bytes[0]&255)==255&&(bytes[1]&255)==216&&(bytes[2]&255)==255;
                    boolean png=java.util.Arrays.equals(java.util.Arrays.copyOf(bytes,8),new byte[]{(byte)137,80,78,71,13,10,26,10});
                    require(jpeg||png,INVALID_INPUT,"JPG 또는 PNG 사진만 등록할 수 있습니다.");
                    var dir=java.nio.file.Files.createDirectories(java.nio.file.Path.of("reward-images"));
                    var file=java.nio.file.Files.createTempFile(dir,"reward-",jpeg?".jpg":".png");files.add(file);
                    java.nio.file.Files.write(file,bytes);path="reward-images/"+file.getFileName();
                }
                update(c,"INSERT INTO reward(project_id,reward_name,description,required_amount,total_quantity,remaining_quantity,image_path) VALUES (?,?,?,?,?,?,?)",id,text(f[i],200,"리워드명"),longText(text(f[i+1]),"리워드 설명"),money(f[i+2]),q,q,path);
            }
            return "리워드 등록 완료";
        }catch(Exception e){for(var file:files)try{java.nio.file.Files.deleteIfExists(file);}catch(java.io.IOException x){e.addSuppressed(x);}throw e;}
    }
    static String execute(Connection c,int t,String[] f,LoginUser u)throws Exception{
        long uid=u==null?-1:u.getId();
        switch(t){
            case 27: case 28: case 29: case 30: return ProjectDeletion.execute(c,t,f,u);
            case 24: {
                arity(f,0);
                return rows(c,"SELECT id,login_id,name,phone_number,role,status FROM users ORDER BY id DESC");
            }
            case 25: {
                arity(f,2); int id=positive(f[0]); String state=f[1];
                require(java.util.Set.of("ACTIVE","SUSPENDED","WITHDRAWN").contains(state),INVALID_INPUT,"잘못된 상태입니다.");
                require(id!=uid,PERMISSION_DENIED,"자신의 계정은 변경할 수 없습니다.");
                // [W3] 대상 회원을 먼저 잠그고 읽어서, 바꿀 수 없는 이유를 나눠서 알려 준다.
                String role,now;
                try(var ps=stmt(c,"SELECT role,status FROM users WHERE id=? FOR UPDATE",id);var rs=ps.executeQuery()){
                    require(rs.next(),NOT_FOUND,"회원을 찾을 수 없습니다.");
                    role=rs.getString(1); now=rs.getString(2);
                }
                require(!"ADMIN".equals(role),INVALID_STATE,"관리자 계정은 변경할 수 없습니다.");
                require(!"WITHDRAWN".equals(now),INVALID_STATE,"이미 탈퇴한 회원입니다.");
                require(!state.equals(now),INVALID_STATE,state.equals("SUSPENDED")?"이미 이용 정지 상태입니다.":"이미 정상(ACTIVE) 상태입니다.");
                // [탈퇴 정리] 강제 탈퇴는 진행 중인 것을 같은 트랜잭션에서 자동으로 정리한다. (이용 정지는 되돌릴 수 있어야 하므로 데이터를 건드리지 않는다)
                String result=state.equals("WITHDRAWN")?("MAKER".equals(role)?withdrawMaker(c,id):withdrawSupporter(c,id)):"회원 상태 변경 완료";
                require(update(c,"UPDATE users SET status=? WHERE id=?",state,id)==1,DATABASE_ERROR,"회원 상태를 바꾸지 못했습니다.");
                // [강제 로그아웃] 접속 중인 회원의 화면은 3초 확인(TYPE 26)에서 CODE 9를 받고 꺼진다.
                return state.equals("ACTIVE")?result:result+"\n접속 중이면 3초 안에 강제 로그아웃됩니다.";
            }

            case 2:{require(f.length==6||f.length==7,FORMAT_ERROR,"필드 개수 오류");var a=projectFields(f,0);
                if(f.length==6) update(c,"INSERT INTO project (project_name,category,description,target_amount,start_date,end_date,maker_id,project_status) VALUES (?,?,?,?,?,?,?,'대기')",a[0],a[1],a[2],a[3],a[4],a[5],uid);
                else {
                    var file=saveProjectImage(f[6]); // [P] 검사·저장을 메서드로 (동작은 그대로)
                    try{update(c,"INSERT INTO project (project_name,category,description,target_amount,start_date,end_date,maker_id,project_status,image_path) VALUES (?,?,?,?,?,?,?,'대기',?)",a[0],a[1],a[2],a[3],a[4],a[5],uid,imagePath(file));}
                    catch(Exception e){deleteImage(file,e);throw e;}
                }
                try(var p=c.prepareStatement("SELECT LAST_INSERT_ID()");var r=p.executeQuery()){r.next();return r.getString(1);}
            }
            case 3:{
                String select="SELECT project_id,project_name,category,target_amount,start_date,end_date,project_status FROM project";
                if(f.length==0)return rows(c,select+" WHERE NOT EXISTS (SELECT 1 FROM project_deletion_history dh WHERE dh.project_id=project.project_id AND dh.state='삭제 완료') AND (maker_id=? OR project_status IN ('진행중','성공','종료','실패')) ORDER BY project_id DESC LIMIT 50",uid);
                if(f.length==2){String column=switch(f[0]){case "제목"->"project_name";case "카테고리"->"category";case "상태"->"project_status";default->throw new Failure(INVALID_INPUT,"검색 조건 오류");};
                    return rows(c,select+" WHERE NOT EXISTS (SELECT 1 FROM project_deletion_history dh WHERE dh.project_id=project.project_id AND dh.state='삭제 완료') AND (maker_id=? OR project_status IN ('진행중','성공','종료','실패')) AND "+column+(column.equals("project_name")?" LIKE ?":" = ?")+" ORDER BY project_id DESC LIMIT 50",uid,column.equals("project_name")?"%"+f[1]+"%":f[1]);}
                arity(f,1);int id=positive(f[0]);if(!"ADMIN".equals(u.getRole()))project(c,id,u,false,false);
                else require(exists(c,"SELECT 1 FROM project WHERE project_id=? AND NOT EXISTS (SELECT 1 FROM project_deletion_history dh WHERE dh.project_id=project.project_id AND dh.state='삭제 완료')",id),NOT_FOUND,"프로젝트 없음"); // [#13] 관리자도 없는 프로젝트는 NOT_FOUND
                String amount="COALESCE((SELECT SUM(f.funding_amount) FROM funding f WHERE f.project_id=project.project_id AND f.funding_status='후원완료'),0)";
                String detail="SELECT project_id,project_name,category,description,target_amount,start_date,end_date,project_status,"+amount+" AS pledged_amount,ROUND(100*"+amount+"/NULLIF(target_amount,0),2) AS achievement_pct,CASE WHEN EXISTS (SELECT 1 FROM project_like l WHERE l.project_id=project.project_id AND l.supporter_id=?) THEN 1 ELSE 0 END AS liked,(SELECT COUNT(*) FROM project_like lc WHERE lc.project_id=project.project_id) AS like_count FROM project";
                return rows(c,detail+" WHERE project_id=?",uid,id)+"\n\n"+rows(c,"SELECT reward_id,reward_name,description,required_amount,remaining_quantity FROM reward WHERE project_id=? ORDER BY reward_id LIMIT 50",id);
            }
            case 5:{arity(f,1);int id=positive(f[0]);project(c,id,u,false,true);
                require(!exists(c,"SELECT 1 FROM project_like WHERE project_id=? AND supporter_id=?",id,uid),INVALID_STATE,"이미 좋아요를 눌렀습니다.");
                update(c,"INSERT INTO project_like(project_id,supporter_id) VALUES (?,?)",id,uid);return "좋아요 등록 완료";
            }
            case 20:{arity(f,0);
                // 로그인한 서포터 본인이 누른 좋아요만 최신순으로 조회한다. 마지막 열 project_id는 GUI의 상세 보기·좋아요 취소용.
                String amount="COALESCE((SELECT SUM(fd.funding_amount) FROM funding fd WHERE fd.project_id=p.project_id AND fd.funding_status='후원완료'),0)";
                return rows(c,"SELECT p.project_name AS 프로젝트명,p.category AS 카테고리,p.project_status AS 상태,ROUND(100*"+amount+"/NULLIF(p.target_amount,0),2) AS 달성률,DATE_FORMAT(l.created_at,'%Y-%m-%d') AS 좋아요날짜,p.project_id AS project_id FROM project_like l JOIN project p ON p.project_id=l.project_id WHERE l.supporter_id=? AND NOT EXISTS (SELECT 1 FROM project_deletion_history dh WHERE dh.project_id=p.project_id AND dh.state='삭제 완료') ORDER BY l.created_at DESC,l.like_id DESC LIMIT 50",uid);
            }
            case 21:{arity(f,1);int id=positive(f[0]);
                int removed=update(c,"DELETE FROM project_like WHERE project_id=? AND supporter_id=?",id,uid);
                require(removed==1,NOT_FOUND,"좋아요하지 않은 프로젝트입니다.");
                return "좋아요 취소 완료";
            }
            case 6:{arity(f,3);int id=positive(f[0]),rating=positive(f[1]);String content=longText(text(f[2]),"리뷰 내용");require(rating<=5,INVALID_INPUT,"별점 범위는 1~5입니다.");String state=project(c,id,u,false,true);
                require((state.equals("성공")||state.equals("종료"))&&exists(c,"SELECT 1 FROM funding WHERE project_id=? AND supporter_id=? AND funding_status='후원완료'",id,uid),INVALID_STATE,"리뷰를 작성할 수 없는 상태입니다.");
                if(exists(c,"SELECT 1 FROM project_review WHERE project_id=? AND supporter_id=?",id,uid))update(c,"UPDATE project_review SET rating=?,content=? WHERE project_id=? AND supporter_id=?",rating,content,id,uid);
                else update(c,"INSERT INTO project_review(rating,content,project_id,supporter_id) VALUES (?,?,?,?)",rating,content,id,uid);return "리뷰 저장 완료";
            }
            case 7: case 8: case 9:{
                if(t==8&&f.length>0&&f[0].equals("images-v1"))return registerRewardImages(c,f,u);
                if(t==8)require(f.length>=5&&(f.length-1)%4==0,FORMAT_ERROR,"리워드 필드 개수 오류");else if(t==7)require(f.length==7||f.length==8,FORMAT_ERROR,"필드 개수 오류"); // [P] 8번째 칸 = 새 대표 사진(선택)
                else arity(f,1);
                int id=positive(f[0]);require("대기".equals(project(c,id,u,true,true)),INVALID_STATE,"대기 중인 프로젝트만 처리할 수 있습니다.");
                String last=MakerService.findLastApprovalAction(c,id);
                require(last==null||last.equals("거절"),INVALID_STATE,"이미 신청했거나 처리된 프로젝트입니다.");
                if(t==7){var a=projectFields(f,1);
                    if(f.length==7) update(c,"UPDATE project SET project_name=?,category=?,description=?,target_amount=?,start_date=?,end_date=? WHERE project_id=?",a[0],a[1],a[2],a[3],a[4],a[5],id);
                    else {
                        // [P] 새 사진: 모든 검사를 통과한 뒤에 파일을 쓰고, image_path도 함께 바꾼다. 예전 사진 파일은 지우지 않는다. (커밋 실패 시 사진이 사라지지 않게)
                        var file=saveProjectImage(f[7]);
                        try{update(c,"UPDATE project SET project_name=?,category=?,description=?,target_amount=?,start_date=?,end_date=?,image_path=? WHERE project_id=?",a[0],a[1],a[2],a[3],a[4],a[5],imagePath(file),id);}
                        catch(Exception e){deleteImage(file,e);throw e;}
                    }
                    return f.length==8?"프로젝트 수정 완료 (대표 사진 변경)":"프로젝트 수정 완료";}
                if(t==8){for(int i=1;i<f.length;i+=4){int qty=Integer.parseInt(f[i+3]);require(qty>=0,INVALID_INPUT,"수량은 0 이상이어야 합니다.");Integer q=qty==0?null:qty;
                    update(c,"INSERT INTO reward(project_id,reward_name,description,required_amount,total_quantity,remaining_quantity) VALUES (?,?,?,?,?,?)",id,text(f[i],200,"리워드명"),longText(text(f[i+1]),"리워드 설명"),money(f[i+2]),q,q);}return "리워드 등록 완료";}
                require(exists(c,"SELECT COUNT(*) FROM reward WHERE project_id=? HAVING COUNT(*)>=2 AND SUM(total_quantity>0)>=1",id),REWARD_CONDITION,"리워드 2개 이상, 수량 한정 리워드 1개 이상 필요");
                String action=last==null?"신청":"재신청";update(c,"INSERT INTO approval_history(project_id,actor_id,action,reason) VALUES (?,?,?,NULL)",id,uid,action);return "승인 "+action+" 완료";
            }
            case 22:{
                arity(f,1); int fid=positive(f[0]); int pid;
                try(var ps=stmt(c,"SELECT project_id FROM funding WHERE funding_id=? AND supporter_id=?",fid,uid);var rs=ps.executeQuery()){
                    require(rs.next(),NOT_FOUND,"후원 내역이 없습니다."); pid=rs.getInt(1);
                }
                require(exists(c,"SELECT 1 FROM project WHERE project_id=? AND project_status='진행중' AND end_date>=CURRENT_DATE FOR UPDATE",pid),INVALID_STATE,"진행 중인 프로젝트만 취소할 수 있습니다.");
                int qty; Integer rid;
                try(var ps=stmt(c,"SELECT reward_id,quantity FROM funding WHERE funding_id=? AND supporter_id=? AND project_id=? AND funding_status='후원완료' FOR UPDATE",fid,uid,pid);var rs=ps.executeQuery()){
                    require(rs.next(),INVALID_STATE,"이미 취소되었거나 취소할 수 없는 후원입니다.");
                    rid=rs.getObject(1)==null?null:rs.getInt(1); qty=rs.getInt(2);
                }
                if(rid!=null) update(c,"UPDATE reward SET remaining_quantity=remaining_quantity+? WHERE reward_id=? AND project_id=? AND remaining_quantity IS NOT NULL",qty,rid,pid);
                require(update(c,"DELETE FROM funding WHERE funding_id=? AND supporter_id=? AND funding_status='후원완료'",fid,uid)==1,INVALID_STATE,"후원 취소 실패");
                return "후원 취소 완료";
            }
            case 10:{arity(f,0);return rows(c,"SELECT p.project_name AS 프로젝트명,r.reward_name AS 리워드명,f.quantity AS 후원수량,f.funding_amount AS 후원금액,f.funding_date AS 후원일시,f.funding_status AS 후원상태,p.project_id AS project_id,f.funding_id AS funding_id,CASE WHEN p.project_status IN ('성공','종료') AND f.funding_status='후원완료' THEN 1 ELSE 0 END AS review_allowed,"
                    // [17 후원 내역] 맨 뒤 2칸 추가: 프로젝트 진행/마감, 리뷰 작성 여부. 0~8번 칸 순서는 그대로 둔다. (GUI 4곳이 칸 번호로 읽음)
                    +"CASE WHEN NOT (NOT EXISTS (SELECT 1 FROM project_deletion_history dh WHERE dh.project_id=p.project_id AND dh.state='삭제 완료')) THEN '삭제됨' ELSE CASE p.project_status WHEN '진행중' THEN '진행중' WHEN '성공' THEN '마감(성공)' WHEN '실패' THEN '마감(실패)' WHEN '종료' THEN '마감' ELSE p.project_status END END AS 펀딩상태,"
                    +"CASE WHEN EXISTS (SELECT 1 FROM project_review rv WHERE rv.project_id=f.project_id AND rv.supporter_id=f.supporter_id) THEN '작성 완료' WHEN p.project_status IN ('성공','종료') AND f.funding_status='후원완료' THEN '작성 가능' ELSE '작성 불가' END AS 리뷰작성,"
                    // [14'] 맨 뒤 11번 칸: 상세 화면이 "내가 고른 리워드"를 알아내는 데 쓴다. (화면에서는 숨김)
                    +"f.reward_id AS reward_id "
                    +"FROM funding f JOIN project p ON p.project_id=f.project_id LEFT JOIN reward r ON r.reward_id=f.reward_id WHERE f.supporter_id=? ORDER BY f.funding_date DESC LIMIT 50",uid);}
            case 12:{if(f.length==0)return rows(c,"SELECT p.project_id,p.project_name,p.category,p.project_status,p.description,p.target_amount,p.start_date,p.end_date,COALESCE((SELECT a.action FROM approval_history a WHERE a.project_id=p.project_id ORDER BY a.history_id DESC LIMIT 1),'') AS approval FROM project p WHERE p.maker_id=? AND NOT EXISTS (SELECT 1 FROM project_deletion_history dh WHERE dh.project_id=p.project_id AND dh.state='삭제 완료') ORDER BY p.project_id DESC",uid);arity(f,1);int id=positive(f[0]);project(c,id,u,true,false);
                return summary(c," WHERE p.project_id=?",id)+"\n\n"+rows(c,"SELECT reward_id,reward_name,total_quantity,remaining_quantity,COALESCE((SELECT SUM(quantity) FROM funding f WHERE f.reward_id=r.reward_id AND f.funding_status='후원완료'),0) AS pledged_quantity FROM reward r WHERE project_id=?",id)+"\n\n"+rows(c,"SELECT f.funding_id,COALESCE(r.reward_name,'일반 후원') AS reward_name,f.quantity,f.funding_amount,f.funding_status,"
                    // [④ 서포터·배송지] 메이커 본인 프로젝트(위 project 검사)에서만 서포터 이름과 배송지를 보여 준다.
                    +"su.name AS supporter_name,COALESCE(a.recipient_name,'') AS recipient_name,COALESCE(a.recipient_phone,'') AS recipient_phone,"
                    +"COALESCE(CONCAT('(',a.postal_code,') ',a.base_address,' ',a.detail_address),'배송지 미등록') AS shipping_address "
                    +"FROM funding f JOIN users su ON su.id=f.supporter_id LEFT JOIN reward r ON r.reward_id=f.reward_id LEFT JOIN shipping_address a ON a.address_id=f.address_id WHERE f.project_id=? ORDER BY f.funding_id DESC LIMIT 50",id);}
            case 13:{arity(f,3);int id=positive(f[0]);String action=f[1];require(action.equals("승인")||action.equals("거절"),INVALID_INPUT,"승인 또는 거절을 입력하세요.");
                if(action.equals("거절"))text(f[2]);
                require(exists(c,"SELECT 1 FROM project WHERE project_id=? AND project_status='대기' FOR UPDATE",id),INVALID_STATE,"승인 대기 프로젝트가 아닙니다.");
                String last=MakerService.findLastApprovalAction(c,id);require("신청".equals(last)||"재신청".equals(last),INVALID_STATE,"미신청 또는 이미 처리된 프로젝트입니다.");
                // 종료일이 이미 지난 프로젝트는 승인할 수 없다. (거절 후 메이커가 기간을 고쳐 재신청)
                if(action.equals("승인"))require(exists(c,"SELECT 1 FROM project WHERE project_id=? AND end_date>=CURRENT_DATE",id),INVALID_STATE,"종료일이 지난 프로젝트는 승인할 수 없습니다. 거절한 뒤 메이커가 기간을 수정해 다시 신청해야 합니다.");
                // [W1 메이커②] 정지·탈퇴된 메이커의 프로젝트는 승인할 수 없다. (거절은 가능)
                if(action.equals("승인"))require(exists(c,"SELECT 1 FROM project p JOIN users m ON m.id=p.maker_id WHERE p.project_id=? AND m.status='ACTIVE'",id),INVALID_STATE,"탈퇴·정지된 메이커의 프로젝트는 승인할 수 없습니다. 거절하거나 정지 해제 후 승인하세요.");
                if(action.equals("승인"))update(c,"UPDATE project SET project_status='진행중' WHERE project_id=?",id);
                update(c,"INSERT INTO approval_history(project_id,actor_id,action,reason) VALUES (?,?,?,?)",id,uid,action,action.equals("거절")?f[2]:null);return action+" 완료";}
            case 14:{if(f.length==0)return summary(c," WHERE NOT EXISTS (SELECT 1 FROM project_deletion_history dh WHERE dh.project_id=p.project_id AND dh.state='삭제 완료')",new Object[0]);arity(f,1);int id=positive(f[0]);return summary(c," WHERE p.project_id=?",id)+"\n\n"+rows(c,"SELECT f.funding_id,u.id,u.login_id,u.name,f.quantity,f.funding_amount,f.funding_status FROM funding f JOIN users u ON u.id=f.supporter_id WHERE f.project_id=? ORDER BY f.funding_id DESC LIMIT 50",id);}
            case 15:{arity(f,0);
                // [④ 서포터·배송지] 기본 배송지 5칸을 맨 뒤에 붙인다. (없으면 빈 칸, 기존 6칸 화면은 그대로 동작)
                return rows(c,"SELECT u.id,u.login_id,u.name,u.role,u.phone_number,u.bio,a.recipient_name,a.recipient_phone,a.postal_code,a.base_address,a.detail_address FROM users u LEFT JOIN shipping_address a ON a.address_id=(SELECT MIN(d.address_id) FROM shipping_address d WHERE d.user_id=u.id AND d.is_default=TRUE) WHERE u.id=?",uid);}
            case 17:{arity(f,2);int id=positive(f[0]), rid=positive(f[1]);
                if(u==null){require(exists(c,"SELECT 1 FROM project WHERE project_id=? AND NOT EXISTS (SELECT 1 FROM project_deletion_history dh WHERE dh.project_id=project.project_id AND dh.state='삭제 완료') AND project_status IN ('진행중','성공','종료','실패')",id),PERMISSION_DENIED,"공개된 프로젝트가 아닙니다.");}
                else if(!"ADMIN".equals(u.getRole()))project(c,id,u,false,false);
                String stored;
                try(var stmt=stmt(c,"SELECT image_path FROM reward WHERE project_id=? AND reward_id=?",id,rid);var rs=stmt.executeQuery()){
                    require(rs.next(),NOT_FOUND,"리워드 없음");stored=rs.getString(1);
                }
                if(stored!=null&&!stored.isBlank()){
                    require(stored.matches("reward-images/[A-Za-z0-9_-]+[.](jpg|png)"),NOT_FOUND,"리워드 사진 경로 오류");
                    var path=java.nio.file.Path.of(stored);
                    require(java.nio.file.Files.isRegularFile(path,java.nio.file.LinkOption.NOFOLLOW_LINKS),NOT_FOUND,"리워드 사진 파일 없음");
                    try(var input=java.nio.file.Files.newInputStream(path,java.nio.file.LinkOption.NOFOLLOW_LINKS)){
                        byte[] bytes=input.readNBytes(2 * 1024 * 1024 + 1);
                        require(bytes.length<=2 * 1024 * 1024,INVALID_INPUT,"리워드 사진 크기 초과");
                        return java.util.Base64.getEncoder().encodeToString(bytes);
                    }
                }
                require(exists(c,"SELECT 1 FROM reward WHERE project_id=? AND reward_id=?",id,rid),NOT_FOUND,"리워드 없음");
                for(String ext:new String[]{".jpg",".png"}){
                    var path=java.nio.file.Path.of("reward-images",rid+ext);
                    if(java.nio.file.Files.isRegularFile(path))try(var image=java.nio.file.Files.newInputStream(path)){
                        byte[] data=image.readNBytes(48001);require(data.length<=48000,INVALID_INPUT,"리워드 사진은 48 KB 이하로 저장하세요.");
                        return java.util.Base64.getEncoder().encodeToString(data);
                    }
                }throw new Failure(NOT_FOUND,"등록된 리워드 사진이 없습니다.");}
            case 18:{arity(f,1);int id=positive(f[0]);
                if(u==null){require(exists(c,"SELECT 1 FROM project WHERE project_id=? AND NOT EXISTS (SELECT 1 FROM project_deletion_history dh WHERE dh.project_id=project.project_id AND dh.state='삭제 완료') AND project_status IN ('진행중','성공','종료','실패')",id),PERMISSION_DENIED,"공개된 프로젝트가 아닙니다.");}
                else if(!"ADMIN".equals(u.getRole()))project(c,id,u,false,false);
                String path;try(var p=stmt(c,"SELECT image_path FROM project WHERE project_id=?",id);var r=p.executeQuery()){require(r.next(),NOT_FOUND,"프로젝트 없음");path=r.getString(1);}
                require(path!=null&&path.matches("project-images/[A-Za-z0-9_-]+[.](jpg|png)"),NOT_FOUND,"등록된 대표 사진이 없습니다.");
                var file=java.nio.file.Path.of(path);require(java.nio.file.Files.isRegularFile(file,java.nio.file.LinkOption.NOFOLLOW_LINKS),NOT_FOUND,"사진 파일 없음");
                try(var in=java.nio.file.Files.newInputStream(file,java.nio.file.LinkOption.NOFOLLOW_LINKS)){byte[] bytes=in.readNBytes(10 * 1024 * 1024 + 1);require(bytes.length<=10 * 1024 * 1024,INVALID_INPUT,"사진 크기 초과");return java.util.Base64.getEncoder().encodeToString(bytes);}
            }
            case 23:{arity(f,1);int id=positive(f[0]);
                // 프로젝트 상세 화면의 평균 별점과 리뷰 목록. 권한은 상세 조회(TYPE 3)와 같다. (비로그인은 공개 프로젝트만)
                if(u==null){require(exists(c,"SELECT 1 FROM project WHERE project_id=? AND NOT EXISTS (SELECT 1 FROM project_deletion_history dh WHERE dh.project_id=project.project_id AND dh.state='삭제 완료') AND project_status IN ('진행중','성공','종료','실패')",id),PERMISSION_DENIED,"공개된 프로젝트가 아닙니다.");}
                else if(!"ADMIN".equals(u.getRole()))project(c,id,u,false,false);
                else require(exists(c,"SELECT 1 FROM project WHERE project_id=? AND NOT EXISTS (SELECT 1 FROM project_deletion_history dh WHERE dh.project_id=project.project_id AND dh.state='삭제 완료')",id),NOT_FOUND,"프로젝트 없음"); // [#13]
                // 작성자 이름은 첫 글자와 마지막 글자만 남기고 가운데를 *로 가린다. (예: 이서포터 → 이**터, 홍길 → 홍*)
                String masked="CASE WHEN CHAR_LENGTH(u.name)<=1 THEN u.name WHEN CHAR_LENGTH(u.name)=2 THEN CONCAT(LEFT(u.name,1),'*') ELSE CONCAT(LEFT(u.name,1),REPEAT('*',CHAR_LENGTH(u.name)-2),RIGHT(u.name,1)) END";
                return rows(c,"SELECT ROUND(AVG(rating),1) AS avg_rating,COUNT(*) AS review_count FROM project_review WHERE project_id=?",id)
                        +"\n\n"+rows(c,"SELECT "+masked+" AS 작성자,rv.rating AS 별점,rv.content AS 내용,DATE_FORMAT(rv.created_at,'%Y-%m-%d') AS 작성일 FROM project_review rv JOIN users u ON u.id=rv.supporter_id WHERE rv.project_id=? ORDER BY rv.review_id DESC LIMIT 50",id);
            }
            case 19:{
                // [④ 서포터·배송지] 서포터는 배송지 5칸을 더 보낼 수 있다. (6칸 = 배송지 변경 없음, 11칸 = 배송지 포함)
                require(f.length==6||(f.length==11&&"SUPPORTER".equals(u.getRole())),FORMAT_ERROR,"필드 개수 오류");
                String newName=text(f[0]).trim();
                String phone=text(f[1]).trim();
                String bio=f[2].trim();
                String currentPassword=f[3];
                String newPassword=f[4];
                String confirmPassword=f[5];

                require(newName.length()<=50,INVALID_INPUT,"이름은 50자 이하로 입력하세요.");
                String digits=phone.replaceAll("[- ]","");
                require(digits.matches("[0-9]{10,11}"),INVALID_INPUT,"전화번호는 숫자 10~11자리로 입력하세요.");
                if(digits.length()==11) phone=digits.substring(0,3)+"-"+digits.substring(3,7)+"-"+digits.substring(7);
                else phone=digits.substring(0,3)+"-"+digits.substring(3,6)+"-"+digits.substring(6);
                require(bio.length()<=500,INVALID_INPUT,"자기소개는 500자 이하로 입력하세요.");
                require(!exists(c,"SELECT 1 FROM users WHERE REPLACE(REPLACE(phone_number,'-',''),' ','')=? AND id<>?",digits,uid),INVALID_INPUT,"이미 사용 중인 전화번호입니다.");

                boolean changingPassword=!currentPassword.isEmpty()||!newPassword.isEmpty()||!confirmPassword.isEmpty();
                if(changingPassword){
                    require(!currentPassword.isBlank()&&!newPassword.isBlank()&&!confirmPassword.isBlank(),INVALID_INPUT,"비밀번호를 변경하려면 현재 비밀번호, 새 비밀번호, 새 비밀번호 확인을 모두 입력하세요.");
                    require(newPassword.equals(confirmPassword),INVALID_INPUT,"새 비밀번호와 비밀번호 확인이 일치하지 않습니다.");
                    require(newPassword.length()>=8&&newPassword.length()<=72,INVALID_INPUT,"새 비밀번호는 8~72자로 입력하세요.");
                    // [#5] "현재 비밀번호가 일치하지 않습니다." 같은 실패 이유를 그대로 알려 준다. (회원가입 t==11과 같은 방식)
                    try{AuthService.changePassword(c,uid,currentPassword,newPassword);}
                    catch(NumberFormatException e){throw e;}
                    catch(IllegalArgumentException e){throw new Failure(INVALID_INPUT,e.getMessage()==null||e.getMessage().isBlank()?"입력값을 확인하세요.":e.getMessage());}
                }

                int changed=update(c,"UPDATE users SET name=?, phone_number=?, bio=? WHERE id=?",newName,phone,bio,uid);
                require(changed==1,NOT_FOUND,"회원정보를 찾을 수 없습니다.");
                if(f.length==11)saveDefaultAddress(c,uid,f);
                return changingPassword?"개인정보와 비밀번호가 수정되었습니다.":"개인정보 수정 완료";
            }
            default:throw new Failure(FORMAT_ERROR,"지원하지 않는 TYPE");
        }
    }
}
