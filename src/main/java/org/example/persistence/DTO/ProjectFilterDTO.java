package org.example.persistence.DTO;

/**
 * [N3] 프로젝트 목록 동적 쿼리 조건 (TYPE 16)
 * 빈 문자열이면 해당 조건을 쓰지 않는다.
 */
public class ProjectFilterDTO {
    private final long viewerId;   // 로그인한 사용자 ID (비로그인 -1) - 메이커 본인 프로젝트 포함용
    private final String category; // 카테고리
    private final String state;    // 진행중·성공·실패·종료·대기 또는 '마감'(성공·실패·종료)
    private final String keyword;  // 프로젝트명 검색어
    private final String sort;     // id_asc, id_desc, name, category, status, amount, deadline, like

    public ProjectFilterDTO(long viewerId, String category, String state, String keyword, String sort) {
        this.viewerId = viewerId;
        this.category = category;
        this.state = state;
        this.keyword = keyword;
        this.sort = sort;
    }

    public long getViewerId() { return viewerId; }
    public String getCategory() { return category; }
    public String getState() { return state; }
    public String getKeyword() { return keyword; }
    public String getSort() { return sort; }
}
