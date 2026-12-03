# DB 리팩토링 안내

- 콘솔 필터, 소켓 TYPE 3 검색, 프로젝트 접근/잠금, 프로젝트 요약 조건을 MyBatis XML로 이동.
- 기존 TYPE 16 검색도 ProjectDAO를 통해 호출.
- JDBC 트랜잭션 내 조회는 ManagedTransaction(closeConnection=false)을 사용하여 기존 연결의 커밋/롤백/종료 권한을 호출자에게 유지.
- JDBC 공통 실행 도구는 JdbcDAO로 분리. 정적 SQL 및 업무 로직의 전체 DAO/Service 분리는 아직 남아 있음.
- 기존 GUI, 프로토콜, DB 설정, 이미지, Gradle wrapper 유지.
- 제거: .git (배포용 복사본만), .gradle, .idea, build, 소스 없는 client/server/shared 빌드 디렉터리, .DS_Store, __MACOSX.
- 검증: XML 파싱, Mapper ID 확인, JdbcDAO Java 17 컴파일. 전체 Gradle 빌드 및 DB 통합 테스트는 의존성 다운로드 불가로 미실행.

실행: `./gradlew check`, `./gradlew socketServer`, 별도 터미널에서 `./gradlew socketGui`.
협업 저장소에는 기존 .git을 유지하고 수정 파일을 복사한 뒤 git diff로 검토할 것.
