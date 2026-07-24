# 내 위치 지도 (Naver Map Current Location App)

NAVER Map SDK(Android)를 사용해 지도 위에 사용자의 현재 위치를 표시하는 앱입니다.

## 기능

- 앱 실행 시 위치 권한(정확한 위치 / 대략적인 위치)을 요청합니다.
- 권한이 허용되면 네이버 지도 위에 현재 위치 아이콘을 표시하고, 위치가 갱신될 때마다 카메라가 따라 이동합니다(`LocationTrackingMode.Follow`).
- 우측 하단 버튼으로 언제든 현재 위치로 다시 이동할 수 있습니다.
- 권한이 거부된 경우 상태 문구를 안내하고, 설정 화면으로 바로 이동할 수 있는 다이얼로그를 제공합니다.

## 사전 준비: NAVER Cloud Platform Client ID 발급

1. [NAVER Cloud Platform 콘솔](https://console.ncloud.com)에 가입/로그인합니다.
2. **AI·Application Service > Maps** 를 신청합니다.
3. **Application 등록**에서 `Mobile Dynamic Map` 서비스를 선택하고, 앱의 패키지명(`com.navermap.locationapp`)과 서명 키(SHA-1) 를 등록합니다.
4. 발급된 **Client ID** 를 프로젝트 루트의 `local.properties` 파일에 아래와 같이 추가합니다. (`local.properties` 는 `.gitignore` 에 포함되어 저장소에 커밋되지 않습니다.)

```properties
NAVER_MAP_CLIENT_ID=발급받은_클라이언트_ID
```

이 값은 빌드 시 `AndroidManifest.xml` 의 `com.naver.maps.map.CLIENT_ID` 메타데이터로 자동 주입됩니다 (`app/build.gradle.kts` 참고).

## 빌드 방법

요구 사항:
- Android Studio (Hedgehog 이상 권장)
- JDK 17
- Android SDK 34, build-tools 34.x

```bash
./gradlew assembleDebug
```

생성된 APK: `app/build/outputs/apk/debug/app-debug.apk`

## 구조

- `app/src/main/java/com/navermap/locationapp/MainActivity.kt` — 지도 초기화, 위치 권한 요청, 현재 위치 추적/표시 로직
- `app/src/main/res/layout/activity_main.xml` — `MapFragment` + 상태 텍스트 + 현재 위치 이동 버튼 UI
- `app/build.gradle.kts` — NAVER Map SDK(`com.naver.maps:map-sdk`), `play-services-location` 의존성 및 `local.properties` 기반 Client ID 주입

## 참고

- 위치 소스는 NAVER Map SDK 가 제공하는 `FusedLocationSource` (내부적으로 Google Play services 위치 API 사용)를 사용합니다.
- 실기기 또는 Google Play services 가 설치된 에뮬레이터에서 테스트해야 위치가 정상적으로 갱신됩니다.
