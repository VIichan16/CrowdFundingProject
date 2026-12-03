package org.example.persistence.DAO;
import java.sql.Connection;
import java.util.List;
import java.util.Map;
import org.example.persistence.MyBatisConnectionFactory;
import org.example.persistence.mapper.ProjectMapper;
import org.example.persistence.DTO.ProjectFilterDTO;

public final class ProjectDAO {
    private ProjectDAO() {}
    public static List<Map<String,Object>> search(ProjectFilterDTO filter) {
        try (var s = MyBatisConnectionFactory.openSession()) { return s.getMapper(ProjectMapper.class).searchProjects(filter); }
    }
    public static List<Map<String,Object>> console(String category,String state,String keyword) {
        try (var s = MyBatisConnectionFactory.openSession()) { return s.getMapper(ProjectMapper.class).consoleProjects(category,state,keyword); }
    }
    public static List<Map<String,Object>> socket(Connection c,long viewer,String field,String keyword) {
        try (var s = MyBatisConnectionFactory.openBorrowedSession(c)) { return s.getMapper(ProjectMapper.class).socketProjects(viewer,field,keyword); }
    }
    public static Map<String,Object> access(Connection c,int id,boolean lock) {
        try (var s = MyBatisConnectionFactory.openBorrowedSession(c)) { return s.getMapper(ProjectMapper.class).projectAccess(id,lock); }
    }
    public static List<Map<String,Object>> summary(Connection c,Integer id) {
        try (var s = MyBatisConnectionFactory.openBorrowedSession(c)) { return s.getMapper(ProjectMapper.class).projectSummary(id); }
    }
}
