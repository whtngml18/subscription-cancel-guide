# OpenSearch 서비스 검색 구현 계획

> **구현자 안내:** 승인 후 `superpowers:executing-plans`를 사용해 작업을 단계별로 진행한다. 각 작업은 체크박스로 추적한다.

**목표:** OpenSearch로 한글·영문 서비스 이름 검색, 짧은 접두어 자동완성, 제한된 오타·두벌식 자판 보정을 제공하고 서버 장애 때 기존 MySQL 검색을 유지한다.

**구조:** MySQL을 원본으로 유지하고 OpenSearch에 서비스 이름 문서를 색인한다. 전용 검색 서비스가 검색 결과 ID와 순위를 반환하고, 화면용 구독 정보는 MySQL에서 읽는다. 관리자 저장·삭제와 앱 시작 시 색인을 동기화하고, 연결 실패는 기존 MySQL 검색으로 폴백한다.

**기술:** Java 21, Spring Boot 4.1.2, OpenSearch Java Client 3.10.0, Thymeleaf, 바닐라 JavaScript, JUnit.

**설계:** `docs/superpowers/specs/2026-11-25-opensearch-service-search-design.md`

## 전체 제약

- OpenSearch 자격 증명과 서버 주소는 환경변수에서만 읽고 브라우저에 보내지 않는다.
- 서비스 원본은 MySQL이며 OpenSearch 장애가 관리자 저장·수정을 되돌리면 안 된다.
- 검색 결과에서는 정확 일치, 접두어, 부분 일치, 제한된 오타·자판 보정 순으로 우선한다.
- 검색 결과 화면, 페이지네이션, 검색 실패 시 제보 이동 흐름을 보존한다.
- 외부 OpenSearch 서버 배포와 비용이 발생하는 생성 작업은 코드 구현과 분리하고, 실제 배포 전에 별도 승인을 받는다.
- 확인 명령은 `gradlew.bat test --no-daemon`이다. 커밋, push, PR, merge 전에 각각 별도 승인을 받는다.

## 검토 중 특히 확인할 입력

- 한 글자 `유`: 결과 페이지에서는 허용하고 자동완성은 최대 8개로 제한한다.
- 한글 오타 `우투브`는 편집 거리 보정으로, 영문 자판 `dbxbqm`은 두벌식 변환 후보 `유튜브`로 찾는다. 원 입력은 보존하고 보정 결과를 낮은 점수로 검색한다.
- 영문 이름의 대소문자, 공백 및 하이픈: `NETFLIX`, `disney plus`, slug `disney-plus`가 동일 서비스로 이어진다.
- 아주 짧은 오타와 긴 오타: 짧은 검색어에서 편집 거리 보정으로 무관한 서비스가 쏟아지지 않는다.
- OpenSearch 미연결, 시간 초과, 검색 결과에 없는 DB ID: 공개 검색이 오류 화면을 내지 않고 유효한 결과만 표시한다.

---

### Task 1: OpenSearch 연결 설정과 색인 문서

**파일:**
- 수정: `build.gradle`
- 수정: `src/main/resources/application.yaml`
- 수정: `src/main/resources/application-prod.yaml`
- 생성: `src/main/java/com/whtngml/subscription_cancel_guide/config/OpenSearchProperties.java`
- 생성: `src/main/java/com/whtngml/subscription_cancel_guide/config/OpenSearchConfig.java`
- 생성: `src/main/java/com/whtngml/subscription_cancel_guide/search/SubscriptionSearchDocument.java`
- 생성: `src/main/java/com/whtngml/subscription_cancel_guide/search/SubscriptionSearchIndex.java`
- 테스트: `src/test/java/com/whtngml/subscription_cancel_guide/search/SubscriptionSearchIndexTest.java`

**인터페이스:**
- 제공: `SubscriptionSearchIndex.isEnabled()`, `ensureIndex()`, `upsert(SubscriptionSearchDocument)`, `delete(Long)`, `search(List<SearchCandidate>, int, int)`, `suggest(List<SearchCandidate>, int)`. 전체 재색인은 동기화 서비스 `rebuild()`가 담당한다.
- 문서 필드: `id`, `name`, `slug`, `categoryName`, 정규화 `englishName`, 검색 별칭 `aliases`.
- 클라이언트 연결 속성은 `OPENSEARCH_URL`, `OPENSEARCH_USERNAME`, `OPENSEARCH_PASSWORD`, `OPENSEARCH_INDEX` 환경변수를 사용한다. 로컬 미설정 때 앱 시작을 막지 않는다.

- [x] **1단계: 검색 색인 어댑터의 매핑·요청 테스트를 먼저 작성한다.** `ensureIndex`가 이름과 별칭의 검색 필드, 정규화된 영문 이름, 서비스 ID를 정의하며 반복 실행에 안전한지 확인한다.
- [x] **2단계: 실패를 확인한다.** `gradlew.bat test --tests "*SubscriptionSearchIndexTest" --no-daemon` 실행에서 아직 구현되지 않은 동작으로 실패해야 한다.
- [x] **3단계: OpenSearch Java Client와 설정을 연결한다.** 공식 클라이언트의 비동기/동기 호출 중 동기 호출을 사용하고 연결·응답 제한 시간을 둔다. URL 또는 인증이 없으면 비활성 클라이언트로 시작한다.
- [x] **4단계: 검색 문서와 색인 인터페이스를 구현한다.** `englishName`은 slug의 하이픈을 공백으로 바꾸고 소문자로 정규화한다. `app.opensearch.aliases`에서 서비스 slug별 별칭을 설정해 표시 이름과 MySQL 원본 값을 바꾸지 않는다.
- [x] **5단계: 어댑터 테스트를 통과시킨다.** 매핑, upsert/delete의 문서 ID, 빈 설정과 연결 오류 처리를 테스트한다.

### Task 2: 검색어 보정·순위와 MySQL 폴백

**파일:**
- 생성: `src/main/java/com/whtngml/subscription_cancel_guide/search/SearchQueryNormalizer.java`
- 생성: `src/main/java/com/whtngml/subscription_cancel_guide/search/ServiceSearchService.java`
- 수정: `src/main/java/com/whtngml/subscription_cancel_guide/repository/SubscriptionRepository.java`
- 테스트: `src/test/java/com/whtngml/subscription_cancel_guide/search/SearchQueryNormalizerTest.java`
- 테스트: `src/test/java/com/whtngml/subscription_cancel_guide/search/ServiceSearchServiceTest.java`

**인터페이스:**
- `SearchQueryNormalizer.candidates(String) -> List<SearchCandidate>`는 원 입력과 한글 두벌식 변환 후보를 점수 목적과 함께 반환한다.
- `ServiceSearchService.search(String, Pageable) -> Page<Subscription>`와 `suggest(String, int) -> List<Subscription>`를 제공한다.
- `SubscriptionSearchIndex.search(List<SearchCandidate>, int, int)`는 점수순 ID 목록과 전체 일치 수를 반환한다. `suggest(List<SearchCandidate>, int)`는 ID 목록을 반환한다.

- [ ] **1단계: 변환 규칙 테스트를 작성한다.** `dbxbqm` → `유튜브` 후보를 확인하고 숫자·기호만 있는 입력은 원문 하나만 반환하는지 확인한다. `우투브` → `유튜브`는 OpenSearch의 편집 거리 보정 검색 테스트에서 확인한다.
- [ ] **2단계: 서비스 검색 테스트를 작성한다.** 원문 정확 일치가 변환·오타 후보보다 앞서고, 영문 입력 대소문자와 한글 부분 일치가 지원되며, OpenSearch 실패 시 Repository 검색으로 넘어가는지 확인한다.
- [ ] **3단계: 테스트가 실패하는지 확인한다.** `gradlew.bat test --tests "*SearchQueryNormalizerTest" --tests "*ServiceSearchServiceTest" --no-daemon`을 실행한다.
- [ ] **4단계: 정규화와 순위 쿼리를 구현한다.** 한글 이름, 영문 이름·별칭, slug에 구조화한 검색 절을 적용하고 짧은 검색어에는 fuzzy 절을 넣지 않는다.
- [ ] **5단계: 검색 결과를 MySQL 데이터와 결합한다.** OpenSearch ID 순서를 보존해 페이지 결과를 구성하고 삭제된 ID는 제외한다. 폴백에는 현재 `name`·`slug` 포함 검색을 사용한다.
- [ ] **6단계: 검색 테스트를 통과시킨다.** 정상·폴백·중복 ID 제거·순위와 페이지 경계 결과를 검증한다.

### Task 3: 관리자 변경과 시작 시 색인 동기화

**파일:**
- 수정: `src/main/java/com/whtngml/subscription_cancel_guide/service/GuideAdminService.java`
- 생성: `src/main/java/com/whtngml/subscription_cancel_guide/search/SubscriptionIndexSyncService.java`
- 수정: `src/main/java/com/whtngml/subscription_cancel_guide/SubscriptionCancelGuideApplication.java` 또는 전용 시작 이벤트 리스너
- 테스트: `src/test/java/com/whtngml/subscription_cancel_guide/service/SubscriptionIndexSyncTest.java`
- 테스트: `src/test/java/com/whtngml/subscription_cancel_guide/service/GuideAdminSearchSyncTest.java`

**인터페이스:**
- 동기화는 `index(Subscription)`, `remove(Long)`, `rebuild()`로 제공한다. 관리자 트랜잭션 커밋 뒤 동기화 이벤트를 처리한다.
- `rebuild()`는 MySQL 전체 서비스로 문서를 upsert하고 색인에만 남은 문서를 제거한다.

- [ ] **1단계: 생성·수정·삭제 동기화 테스트를 작성한다.** 각 동작 뒤 OpenSearch 문서가 최신 상태이며 색인 오류가 관리자 DB 변경을 실패시키지 않는지 확인한다.
- [ ] **2단계: 시작 재구성 테스트를 작성한다.** 앱 시작 이벤트가 MySQL 기준 재색인을 호출하고, 재색인 오류가 앱을 종료시키지 않는지 확인한다.
- [ ] **3단계: 테스트가 실패하는지 확인한다.** 두 테스트 클래스만 Gradle로 실행한다.
- [ ] **4단계: 관리자 서비스 변경에 동기화를 연결한다.** 트랜잭션 커밋 뒤 저장된 구독 문서를 upsert하고 삭제 ID를 제거한다. 색인 실패는 로그에 기록한다.
- [ ] **5단계: 시작 시 재색인을 연결한다.** 앱 시작 후 OpenSearch가 활성화된 경우 인덱스를 준비하고 원본 문서와 대조한다.
- [ ] **6단계: 동기화 테스트를 통과시킨다.** 생성·수정·삭제·누락·초과 문서·OpenSearch 장애 사례를 검증한다.

### Task 4: 결과 페이지와 자동완성 화면

**파일:**
- 수정: `src/main/java/com/whtngml/subscription_cancel_guide/controller/SearchController.java`
- 생성: `src/main/java/com/whtngml/subscription_cancel_guide/controller/SearchSuggestionController.java`
- 수정: `src/main/resources/templates/index.html`
- 수정: `src/main/resources/templates/fragments/layout.html`
- 수정: `src/main/resources/templates/search.html`
- 생성: `src/main/resources/static/js/search-autocomplete.js`
- 수정: `src/main/resources/static/css/site.css`
- 수정: `src/main/resources/static/service-worker.js`
- 테스트: `src/test/java/com/whtngml/subscription_cancel_guide/web/SearchControllerTest.java`
- 테스트: `src/test/java/com/whtngml/subscription_cancel_guide/web/SearchSuggestionControllerTest.java`

**인터페이스:**
- `GET /search/suggest?q=...`는 `[{"name":"...","url":"/guide/..."}]` 형식으로 최대 8개를 반환한다.
- 검색 페이지는 `ServiceSearchService.search`를 사용하고 현재 Thymeleaf 페이지네이션 모델을 유지한다.

- [ ] **1단계: 검색 컨트롤러 테스트를 작성한다.** 페이지 정렬 순서, 빈 검색어 redirect, suggest 응답 한도, 쿼리 길이 제한과 예외 시 빈 배열 응답을 고정한다.
- [ ] **2단계: 접근성 동작 테스트를 작성한다.** 검색 입력과 제안 목록의 ARIA 관계, 키보드 이동/선택, Escape 닫기, 포커스 보존 동작을 브라우저 테스트에 추가한다.
- [ ] **3단계: 테스트가 실패하는지 확인한다.** 컨트롤러 테스트와 검색 UI Playwright 테스트를 각각 실행한다.
- [ ] **4단계: 컨트롤러와 자동완성 UI를 연결한다.** 입력 debounce, 최대 8개, 마우스·키보드 선택, 빈 결과와 요청 실패 처리를 구현한다. 결과 페이지 및 제보 이동은 기존 링크를 유지한다.
- [ ] **5단계: CSS와 서비스 워커 캐시를 갱신한다.** 375px 화면에서 제안 목록이 잘리지 않게 스타일을 추가하고 `CACHE_NAME`을 `cancel-guide-v5`로 올린다.
- [ ] **6단계: 검색 화면 테스트를 통과시킨다.** `유`, `우투브`, `dbxbqm`, `NETFLIX`, 키보드 동작, 좁은 화면, 기존 검색 결과와 페이지 이동을 확인한다.

### Task 5: 로컬 OpenSearch 실행과 운영 문서

**파일:**
- 생성: `compose.yaml`
- 수정: `.env.example` (존재 여부 확인 후 비밀 값 없이 변수 이름과 예시 로컬 주소만 추가)
- 수정: `README.md` 또는 기존 배포 안내 문서
- 테스트: `src/test/java/com/whtngml/subscription_cancel_guide/search/OpenSearchIntegrationTest.java`

**인터페이스:**
- 로컬 컨테이너는 애플리케이션 변수 `OPENSEARCH_URL`, 사용자 이름, 비밀번호 및 색인 이름과 연결한다.
- 프로덕션은 같은 변수를 호스팅 환경에서 설정하며 OpenSearch 비밀번호를 Git에 기록하지 않는다.

- [ ] **1단계: 실제 OpenSearch 호환 통합 테스트를 작성한다.** 컨테이너에서 접두어, 영문, 오타 검색과 upsert/delete 결과를 확인한다.
- [ ] **2단계: 컨테이너 테스트 의존성을 추가한다.** 프로젝트에서 이미 사용하는 테스트 도구 패턴을 따라 컨테이너가 없을 때 일반 단위 테스트를 막지 않게 구성한다.
- [ ] **3단계: 로컬 실행 문서를 작성한다.** OpenSearch 시작·중지, 앱 환경변수, 색인 생성과 재색인 방법을 적는다.
- [ ] **4단계: 전체 검증을 실행한다.** `gradlew.bat test --no-daemon` 및 OpenSearch 통합 테스트를 실행해 전체 흐름을 확인한다.
- [ ] **5단계: 운영 연결 조건을 확인한다.** Railway 등 선택 호스팅에서 별도 서버를 붙이는 방법과 월 비용을 사용자 계정에서 검토할 수 있도록 필요한 변수와 자원 요구량을 문서화한다. 실제 서버 생성이나 유료 배포는 별도 승인을 받은 후 진행한다.

## 자체 점검

- 설계 범위: 한글 접두어·부분 검색, 영문 이름·별칭, 두벌식 자판 변환, 일반 오타, 순위, 자동완성, 페이지네이션, 저장·수정·삭제 동기화, 시작 재색인, 장애 폴백, 보안과 접근성 작업을 포함했다.
- 통합 단계에서 `SearchController`는 `ServiceSearchService`를 사용하고, 템플릿은 기존 `page` 계약을 유지한다.
- 외부 서버 비용과 사용자 계정 변경은 실제 운영 배포 전에 별도 승인을 받도록 했다.
