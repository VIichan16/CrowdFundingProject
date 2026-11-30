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

UI 모듈은 기존 JFrame 상태 및 이벤트 콜백의 동작을 보존하기 위해 단계적 상속 구조를 사용합니다. TCP 연결은 별도 객체로 분리했습니다. 상세 화면과 마이페이지 내부의 큰 메서드는 후속 리팩토링 대상으로 남겨두었습니다. 모든 색상 및 숫자 상수를 외부 설정으로 이동한 것은 아닙니다.

검증: Java 17 대상 전체 main/test 소스 컴파일 및 PacketCheck 통과. 실제 MySQL 서버 연결과 GUI 상호작용은 이 환경에서 검증하지 않았습니다.

실행: 기존과 동일하게 `./gradlew socketServer`, 별도 터미널에서 `./gradlew socketGui`.
