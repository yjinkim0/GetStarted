# 매장문 열기 (Cobopay Partner Door Opener)

Android 앱입니다. `partner.cobopay.co.kr` 에 로그인하여 우측 상단 사용자 메뉴 → **매장문 열기** → 출입문 선택 → **출입문 열기** 흐름을 자동화합니다.

## 흐름

1. 앱 실행 후 **매장문 열기** 버튼을 누르면 `partner.cobopay.co.kr` 로 이동합니다.
2. 저장된 계정 (`rowell02b` / `rowell02b7456`) 으로 자동 로그인합니다.
3. **인증코드가 요구되면** 다이얼로그가 떠서 코드를 직접 입력합니다. (요구되지 않으면 그대로 진행)
4. 로그인 완료 후 우측 상단 사용자 칩(이름/아바타) 을 자동으로 클릭하여 메뉴를 엽니다.
5. 메뉴 안의 **매장문 열기** 항목을 자동 클릭합니다.
6. 다이얼로그에서 **출입문1 / 출입문2** 를 사용자가 선택합니다.
7. 선택된 출입문이 자동으로 드롭다운에 설정되고 **출입문 열기** 버튼이 클릭됩니다.
8. 상태 표시줄이 결과를 보여줍니다.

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

- `app/src/main/java/com/cobopay/doorapp/MainActivity.kt` — WebView 호스팅 + 상태 머신 (로그인 → OTP → 메뉴 → 출입문 선택 → 열기)
- `app/src/main/assets/automation.js` — DOM 자동화 헬퍼 (입력 채우기, 텍스트로 클릭 가능 요소 찾기, 드롭다운 처리)
- `app/src/main/res/layout/activity_main.xml` — 상태 표시줄 + WebView + 버튼 UI

## 동작 메모

웹사이트의 정확한 DOM 구조는 알 수 없기 때문에 자동화 스크립트는 **표시 텍스트 기반 휴리스틱** 으로 동작합니다:
- 로그인 필드는 `type=password` 와 그 외 가시적 텍스트 입력으로 식별
- 사용자 메뉴 칩은 화면 우측 상단 영역의 클릭 가능한 요소 중 `(이름)` 패턴/아바타 후보로 선택
- 메뉴 항목과 버튼은 정확/부분 텍스트 매칭으로 식별
- 드롭다운은 네이티브 `<select>` 우선, 실패 시 클릭형 커스텀 드롭다운 + 옵션 텍스트 매칭 폴백

사이트 UI 가 변경되면 `automation.js` 의 셀렉터 / 휴리스틱을 조정해야 할 수 있습니다.

## 보안 메모

자격 증명이 소스 코드에 하드코딩되어 있습니다. 운영용으로는 안드로이드 `EncryptedSharedPreferences` 또는 Keystore 기반 보관으로 옮기는 것을 권장합니다.
