# 데스크톱 클라이언트 리팩토링

기존 SocketDesktop 진입점과 Gradle 실행 명령은 유지합니다.

- SocketDesktop: 프로그램 시작 및 메인 프레임 구성
- DesktopFrame: 공통 UI 상태와 모듈 간 메서드 계약
- DesktopCatalog: 프로젝트 목록, 필터, 정렬
- DesktopNavigation: 메뉴, 로그인, 공통 입력 행
- DesktopAccount: 마이페이지, 주소, 리뷰
- DesktopForms: 페이지 입력 폼과 요청 데이터 생성
- DesktopRequests: SwingWorker 요청 처리, 목록 갱신
- DesktopConnection: TCP 연결, 패킷 송수신, 연결 종료
- DesktopAdmin / DesktopAdminActions: 관리자 화면과 승인/펀딩 처리
- DesktopProjectDetails: 상세 화면, 리워드, 리뷰 및 이미지
- DesktopResults / DesktopMaker: 후원 내역, 메이커 조회, 응답 렌더링
- DesktopPages: 페이지 제목과 필드 정의
- DesktopWidgets / ModernUi: 공통 컴포넌트와 색상

실행: 기존과 동일하게 `./gradlew socketServer`, 별도 터미널에서 `./gradlew socketGui`.
