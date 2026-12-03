package org.example.persistence.mapper;

import org.example.persistence.DTO.ProjectFilterDTO;

import org.apache.ibatis.annotations.Param;
import java.util.List;
import java.util.Map;

/** [N3] resources/mapper/ProjectMapper.xml 과 연결되는 MyBatis 매퍼 */
public interface ProjectMapper {
    /** 필터·정렬 조건에 맞는 프로젝트 목록. 각 행은 열 순서가 유지되는 Map */
    List<Map<String, Object>> searchProjects(ProjectFilterDTO filter);
    List<Map<String,Object>> consoleProjects(@Param("category") String category, @Param("state") String state, @Param("keyword") String keyword);
    List<Map<String,Object>> socketProjects(@Param("viewerId") long viewerId, @Param("field") String field, @Param("keyword") String keyword);
    Map<String,Object> projectAccess(@Param("id") int id, @Param("lock") boolean lock);
    List<Map<String,Object>> projectSummary(@Param("id") Integer id);
}
