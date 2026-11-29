# LastEat 손님 UI 미리보기

Figma의 **주변 탐색 / 지도·목록 결과 / 저장 / 식당 상세** 네 화면을 Kotlin · Jetpack Compose로 구현한 독립 실행 프로젝트입니다.

기존 `backend/`, `Owner/` 및 `MainUi` 브랜치의 `frontend/` 파일을 수정하거나 의존하지 않습니다.
원본 사진과 SVG 아이콘은 `app/src/main/assets/figma/`에 포함되어 오프라인으로 표시됩니다.

## 실행

Android Studio에서 **이 android-preview 폴더 자체를 Open**하고 Gradle Sync 후 `app`을 실행하세요.
JDK 17 또는 21, Android SDK 36, Android 8.0(API 26) 이상이 필요합니다.
Java 25를 쓰는 경우 Settings → Build Tools → Gradle에서 Gradle JDK를 21로 선택하세요.

```powershell
.\gradlew.bat :app:assembleDebug :app:lintDebug
```

## UI에서 확인 가능한 동작

- 주변 탐색 → 지도 마커 또는 식당 목록 → 식당 상세 → 뒤로 이동
- 검색창에서 검색어 입력 후 키보드 검색 / 화살표 버튼
- 카테고리 선택, 혜택 필터, 지도·목록 전환과 검색 결과 없음
- 저장 탭과 식당 상세에서 저장·해제 상태 공유, 컬렉션 필터와 빈 목록
- 상세 정보·메뉴·혜택 탭

데이터는 샘플이며 앱 재시작 시 초기화됩니다. 카카오 지도 SDK, 실시간 위치, API,
인증, 영구 저장, 전화·공유·길찾기 실행은 포함하지 않습니다. 지도 영역은 Figma 원본 벡터를
표시하는 정적인 UI입니다. 전화·공유·길찾기는 정보 안내창만 열립니다.
하단의 혜택·이벤트와 My 탭, 새 컬렉션 생성은 이번 작업 범위 밖이며 레이아웃만 제공합니다.
별점과 10월 혜택 문구는 Figma 시안의 샘플 표현입니다.

## 파일 구성

- `CustomerApp.kt`: UI 상태, 주변 탐색, 검색 결과, 저장 화면
- `CustomerComponents.kt`: 헤더, 식당 카드, 칩, 하단 내비게이션
- `RestaurantDetail.kt`: 상세 화면
- `PreviewMap.kt`: 정적인 Figma 지도 일러스트
- `CustomerTheme.kt`, `CustomerData.kt`: 시안 색상과 샘플 데이터
- `FigmaImage.kt`, `FigmaAssets.kt`: 로컬 원본 에셋 표시 및 슬롯 매핑

## 디자인 출처

- [주변 탐색](https://www.figma.com/design/hmz0qVz7iPf2pfz5v8Zry0?node-id=2-3709)
- [지도·목록 결과](https://www.figma.com/design/hmz0qVz7iPf2pfz5v8Zry0?node-id=2-3851)
- [저장](https://www.figma.com/design/hmz0qVz7iPf2pfz5v8Zry0?node-id=2005-315)
- [식당 상세](https://www.figma.com/design/hmz0qVz7iPf2pfz5v8Zry0?node-id=2-3989)

상태 표시줄과 시스템 내비게이션은 가짜 시계·아이콘 대신 실제 Android 시스템 UI를 사용합니다.
기기 높이가 작으면 본문을 스크롤할 수 있고 하단 내비게이션은 고정됩니다.
SVG 표시는 Apache-2.0 라이선스의 [AndroidSVG](https://bigbadaboom.github.io/androidsvg/) 1.4를 사용합니다.

## 온보딩 · 손님 탭 통합 (MainUi → android-preview)

앱을 켜면 **스플래시 → 역할 선택**부터 시작하고, 온보딩이 끝나면 기존 손님 앱(`CustomerPreviewApp`)이나
사장님 앱(`OwnerPreviewApp`)으로 이어집니다. 진입점은 `AppRoot.kt`입니다.

```
스플래시 → 역할 선택
 ├ 동네 주민: 로그인 선택 ─┬ 카카오 로그인 → (첫 로그인) 약관 ┐
 │                      └ 둘러보기(비로그인) ──────────────┤
 │       위치 권한 안내 ─ 허용 → 손님 앱                       ◀┘
 │                    └ 거부/직접 선택 → 동네 선택 → 손님 앱
 └ 사장님: 카카오 로그인 ─ 이미 사장님 → 사장님 앱
                       └ 손님 계정 → 약관 → 가게 정보 → 사업자 인증(국세청)
                         → POST /owner/registration → 등록 완료 → 사장님 앱
```

- **카카오 로그인·토큰**: 기존 `OwnerSessionViewModel`을 그대로 씁니다. 손님 계정 토큰을 남겨 두고(`memberTokens`)
  사장님 등록에 쓰도록 `registerOwner()`, `signOut()`만 추가했습니다.
- **사장님 등록**: API 명세 `POST /owner/registration`(사업자번호·개업일·대표자·가게 이름·업종·주소·좌표·전화) 연결.
  국세청 결과 에러 코드별 안내 문구 포함. 성공 시 새 토큰으로 바로 사장님 앱 진입.
  좌표는 지도 SDK 전까지 동네 대표 좌표를 씁니다 (`OnboardingSamples.approximateLocation`).
- **손님 앱**: 혜택·이벤트, My 탭을 채우고 하단 탭 4개를 모두 활성화. 상단 동네 버튼 → 동네 선택.
  비로그인은 저장 대신 로그인 안내, 저장 탭은 로그인 안내 화면.
- **시연 모드**: `KAKAO_NATIVE_APP_KEY`가 없는 빌드는 서버 없이 같은 흐름을 확인할 수 있습니다.
  (카카오 버튼 → 로그인된 것으로 처리, 사장님 등록 → 메모리 상태 `DemoOwnerHost`로 사장님 화면 표시)
- **처음 화면 다시 보기**: My 탭 맨 아래 (시연용, 출시 전 삭제)

| 파일 | 역할 |
|---|---|
| `AppRoot.kt` | 화면 단계·뒤로가기, 로그인 결과 연결, 손님/사장님 앱 진입 |
| `onboarding/CommonOnboarding.kt` | 스플래시, 역할 선택, 약관 |
| `onboarding/CustomerOnboarding.kt` | 주민 로그인 선택, 카카오, 위치 권한, 동네 선택 |
| `onboarding/OwnerOnboarding.kt` | 사장님 카카오, 가게 정보, 사업자 인증, 등록 완료 |
| `onboarding/OnboardingParts.kt`, `OnbBasics.kt`, `OnbIcons.kt` | 공통 부품·일러스트·아이콘 |
| `onboarding/OnbData.kt` | 동네·업종 데이터, 등록 입력값, 선택값 저장(`AppPrefs`) |
| `onboarding/DemoOwnerHost.kt` | 시연 모드 사장님 화면 상태 |
| `ui/customer/CustomerPages.kt` | 혜택·이벤트, My, 비로그인 저장 화면 |

### 카카오맵 (지도)

- **카카오맵 SDK v2** (`com.kakao.maps.open:android:2.12.18`)를 카카오 로그인과 **같은 네이티브 앱 키**로 씁니다.
  키가 있으면 주변 탐색·검색 결과에 실제 지도와 식당 마커가, 없으면 기존 Figma 정적 지도가 나옵니다 (`NeighborhoodMap.kt`).
- 마커를 누르면 식당이 선택되고, 동네를 바꾸면 지도 중심이 이동합니다.
- **카카오 개발자 콘솔 설정 필요**: 내 애플리케이션 → 플랫폼 → Android에 패키지명 `com.lasteat.preview`와 **키 해시** 등록,
  카카오맵 사용 설정 ON. 안 되어 있으면 지도 대신 정적 지도로 자동 대체됩니다.
- **현재 위치 → 동네**, **가게 주소 → 좌표**는 Android 기본 `LocationManager`·`Geocoder`로 처리합니다 (`LocationHelper.kt`).
  못 찾으면 동네 직접 선택 / 동네 대표 좌표로 대체합니다.
- 샘플 식당 좌표는 `PreviewRestaurantPositions`에 있고, API 연동 시 `GET /stores`의 좌표로 바꿉니다.

남은 일: 주소 검색 화면(카카오 로컬 API), 손님 화면 API 연결(가게·할인 공지·저장),
마감할인·예약 화면, 약관 전문 링크, 시연용 기능 정리.
