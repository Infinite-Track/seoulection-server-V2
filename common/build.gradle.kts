// 순수 Java 공통 코드 — 응답 봉투(ApiResponse)·에러 코드(ErrorStatus)·도메인 예외(DomainException).
//
// 🔴 의존성을 두지 않는다. Spring·JPA·Jackson 어느 것도 안 된다 — 이 모듈은 도메인 계층이 import 해도 되는
//    유일한 공유 코드다. 기술 의존이 필요한 공통 코드는 configuration/* 로 간다.
//    (의존성이 비어 있어서 컴파일이 이 규칙을 강제한다.)
plugins { `java-library` }
