package org.example.socket;
import java.sql.*;
import org.example.dto.LoginUser;
import static org.example.socket.Operations.*;
import static org.example.socket.Packet.*;

public final class ProjectDeletion {
    public static void ensureTable(Connection c) throws SQLException {
        try (var st=c.createStatement()) {
            st.executeUpdate("CREATE TABLE IF NOT EXISTS project_deletion_history (request_id BIGINT AUTO_INCREMENT PRIMARY KEY, project_id BIGINT NOT NULL, maker_id BIGINT NOT NULL, project_name VARCHAR(200) NOT NULL, request_reason VARCHAR(500), decision_reason VARCHAR(500), state VARCHAR(20) NOT NULL, admin_id BIGINT, created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, decided_at TIMESTAMP NULL, INDEX(maker_id), INDEX(project_id,state)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
        }
    }
    static String execute(Connection c,int t,String[] f,LoginUser u) throws Exception {
        long uid=u.getId();
        if(t==28 || t==29) {
            arity(f,0);
            return rows(c,"SELECT request_id AS 요청번호,project_id AS 프로젝트번호,project_name AS 프로젝트, state AS 상태,COALESCE(request_reason,'') AS 요청사유,COALESCE(decision_reason,'') AS 처리사유,created_at AS 요청일,decided_at AS 처리일 FROM project_deletion_history WHERE "+(t==28?"maker_id=?":"state='대기'")+" ORDER BY request_id DESC",t==28?new Object[]{uid}:new Object[0]);
        }
        arity(f,t==27?2:3);
        int id=positive(f[0]);
        String reason=text(f[t==27?1:2].strip(),500,"삭제 사유");
        String action=t==27?"요청":f[1];
        require(action.equals("요청")||action.equals("삭제")||action.equals("승인")||action.equals("거절"),INVALID_INPUT,"잘못된 처리 방식");
        long maker; String title;
        try(var ps=stmt(c,"SELECT maker_id,project_name FROM project WHERE project_id=? FOR UPDATE",id);var rs=ps.executeQuery()) {
            require(rs.next(),NOT_FOUND,"프로젝트가 존재하지 않습니다."); maker=rs.getLong(1); title=rs.getString(2);
        }
        require(!exists(c,"SELECT 1 FROM project_deletion_history WHERE project_id=? AND state='삭제 완료' FOR UPDATE",id),INVALID_STATE,"이미 삭제된 프로젝트입니다.");
        boolean pending=exists(c,"SELECT 1 FROM project_deletion_history WHERE project_id=? AND state='대기'",id);
        if(t==27) {
            require(maker==uid,PERMISSION_DENIED,"본인 프로젝트만 삭제 요청할 수 있습니다.");
            require(!pending,INVALID_STATE,"이미 삭제 요청이 접수되었습니다.");
        } else {
            require(!action.equals("요청"),INVALID_INPUT,"관리자 처리 방식 오류");
            if(!action.equals("삭제")) require(pending,INVALID_STATE,"대기 중인 삭제 요청이 없습니다.");
        }
        if(t==27) {
            update(c,"INSERT INTO project_deletion_history(project_id,maker_id,project_name,request_reason,state) VALUES (?,?,?,?,'대기')",id,maker,title,reason);
            return "삭제 요청이 접수되었습니다.";
        }
        String state=action.equals("거절")?"거절":"삭제 완료";
        if(pending) update(c,"UPDATE project_deletion_history SET state=?,decision_reason=?,admin_id=?,decided_at=CURRENT_TIMESTAMP WHERE project_id=? AND state='대기'",state,reason,uid,id);
        else update(c,"INSERT INTO project_deletion_history(project_id,maker_id,project_name,state,decision_reason,admin_id,decided_at) VALUES (?,?,?,?,?,?,CURRENT_TIMESTAMP)",id,maker,title,state,reason,uid);
        if(!action.equals("거절")) {
            // 후원 기록과 리워드 참조를 보존하고 삭제 이력으로 공개 목록에서 제외한다.
            if(exists(c,"SELECT 1 FROM funding WHERE project_id=? FOR UPDATE",id)) {
                // 기존 프로젝트 행 잠금과 동일한 잠금 순서로 신규 후원을 차단한다.
                update(c,"UPDATE funding f JOIN project p ON p.project_id=f.project_id SET f.funding_status='취소',f.canceled_at=CURRENT_TIMESTAMP WHERE f.project_id=? AND p.project_status='진행중' AND f.funding_status='후원완료'",id);
                update(c,"UPDATE project SET project_status='실패' WHERE project_id=?",id);
                return state+" · 후원 기록 보존 · 메이커에게 처리 사유가 전달되었습니다.";
            }
            update(c,"DELETE FROM approval_history WHERE project_id=?",id);
            update(c,"DELETE FROM reward WHERE project_id=?",id);
            update(c,"DELETE FROM project WHERE project_id=?",id);
        }
        return state+" · 메이커에게 처리 사유가 전달되었습니다.";
    }
}
