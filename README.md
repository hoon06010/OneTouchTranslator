# OneTouchTranslator (원터치 베트남어 통역)

해외 여행 중 네트워크가 불안정하거나 완전히 끊기는 환경에서도 끊김 없이 소통할 수 있도록 설계된 **Upstage Solar 클라우드 + 온디바이스 오프라인 하이브리드 한↔베 통역 앱**입니다.

핵심 UX인 **앱 실행 시 0클릭 즉시 음성 인식 시작 + 1.2초 무음 감지 자동 종료 + 큰 글씨 + 원할 때만 듣는 수동 TTS 재생**을 유지하면서, Upstage Solar 모델 선택(`solar-pro-4` / `solar-mini-4-5`), 오프라인 자동 폴백, 직접 입력 번역, 여행 회화집, 번역 기록, 인앱 설정을 제공합니다.

---

## 하이브리드 동작 방식 (자동 폴백)

상단 배지에서 실시간 네트워크 상태(`온라인` / `오프라인`)와 현재 선택된 엔진(`자동 · Solar Pro 4`, `자동 · Solar Mini 4.5`, `자동 · 온디바이스`, `Solar Pro 4`, `온디바이스 전용`)을 바로 확인할 수 있습니다.

| 모드 | 동작 방식 | 추천 상황 |
| --- | --- | --- |
| **자동 (추천)** | 인터넷 연결 + API 키 설정 시 **Android 음성인식(STT) → Upstage Solar 번역** 우선 호출 → 오프라인·API 키 미설정·클라우드 오류 시 **온디바이스 ML Kit(`KO ↔ VI`)** 자동 전환 | 일반 여행 환경 (기본값) |
| **온라인 전용 (Upstage Solar)** | Upstage Solar 클라우드 번역만 사용 (`solar-pro-4` 또는 `solar-mini-4-5`) | Wi-Fi/로밍이 안정적인 환경 |
| **오프라인 전용 (온디바이스)** | 인터넷·API 키 없이 기기 내 오프라인 STT + Google ML Kit(`KO ↔ VI`) 번역 사용 | 비행기 모드, 지하, 데이터 절약 시 |

### 지원 Upstage Solar 모델 (`https://api.upstage.ai/v1/chat/completions`)
- **`solar-pro-4` (추천, 기본값)**: 여행 회화 뉘앙스와 자연스러운 구어체 번역 품질 최적화 (`reasoning_effort: "none"`, `json_schema` strict 구조화 출력)
- **`solar-mini-4-5` (초고속)**: 빠른 응답 속도와 가벼운 비용에 최적화된 실시간 통역 모델

### 음성 실패 / 타임아웃 시 무손실(재발화 불필요) 폴백 UX
Upstage Solar는 텍스트 기반 LLM이므로 모든 음성 입력은 Android `SpeechRecognizer`를 통해 텍스트로 인식됩니다.
자동 모드에서 Upstage Solar 호출이 실패(오프라인·타임아웃·429·5xx 등)하면 **이미 인식된 텍스트를 ML Kit 온디바이스 번역으로 즉시 자동 폴백**합니다. ML Kit 모델이 미설치되었거나 온라인 전용 모드에서 실패한 경우에도 인식된 문장이 안전하게 보관되므로 다시 말하지 않고 아래 대안을 즉시 선택할 수 있습니다.
1. **인식된 문장 재전송** (다시 말할 필요 없이 네트워크 복구 후 즉시 재전송)
2. **온디바이스 모드로 바로 다시 말하기**
3. **텍스트 직접 입력하여 즉시 번역** (오류 화면에서 열면 인식된 문장이 자동 입력되어 바로 수정·번역 가능)

### 주요 여행 편의 기능
- **양방향 번역 전환**: 상단 바 원탭 버튼으로 `KO → VI` / `VI → KO` 즉시 전환 (중앙 전체 화면 탭 제스처와 분리)
- **결과 화면 강화**: 사용된 엔진/모델 배지(`Solar Pro 4` / `Solar Mini 4.5` / `온디바이스` / `회화집`), 번역문 복사, 원할 때만 재생하는 음성 듣기/중지, **180° 화면 뒤집기** (현지인에게 바로 보여주기)
- **최근 번역 기록 (최대 30건)**: 다시 듣기, 복사, 결과 화면 다시 보기, 개별/전체 삭제 (`SharedPreferences` + `kotlinx.serialization`)
- **오프라인 여행 회화집**: 네트워크·ML Kit 모델·API 키가 전혀 없어도 즉시 사용 가능 (식당/카페, 택시/이동, 쇼핑/흥정, 호텔/긴급)
- **인앱 설정**: Upstage API 키 저장/삭제(마스킹 표시), Solar 모델 선택(`Solar Pro 4` / `Solar Mini 4.5`), 번역 모드, 0클릭 자동 녹음 ON/OFF, 번역 후 자동 음성 출력 ON/OFF(기본 OFF), TTS 속도(`0.75x` / `0.95x` / `1.15x`), ML Kit 모델 다운로드/삭제, 오프라인 TTS·STT 설정 바로가기

---

## 출국 전 Wi-Fi에서 꼭 해둘 3가지 필수 체크리스트

출국 전 집이나 공항 Wi-Fi 환경에서 아래 3가지를 완료해 두면 현지에서 데이터 없이도 음성 통역과 TTS가 안정적으로 동작합니다.

1. **앱 내 ML Kit 오프라인 번역 모델 다운로드 (`KO ↔ VI`)**
   - 앱 실행 → 하단 **설정** → **온디바이스 번역 모델 (ML Kit · KO ↔ VI)** → **`Wi-Fi에서 미리 다운로드`** 클릭
   - 상태가 **`준비 완료 (오프라인 즉시 번역 가능)`** 로 바뀌는지 확인
2. **기기 오프라인 음성 인식(STT) 팩 설치 (`한국어` / `베트남어`)**
   - 앱 **설정** → **`오프라인 음성팩`** 버튼으로 기기 음성 설정 이동
   - **오프라인 음성 인식** 목록에서 `한국어(대한민국)` 및 `베트남어(베트남)` 다운로드
3. **베트남어/한국어 오프라인 TTS 음성팩 설치 확인**
   - 앱 **설정** → **`TTS 설정 열기`** 버튼 이동 (Google 음성 서비스 권장)
   - `베트남어` 및 `한국어` 음성 데이터 다운로드 후, 앱 설정 화면으로 돌아와 **`오프라인 음성 설치됨`** 상태 확인

> 팁: 위 3가지가 미설치된 상태에서도 **오프라인 여행 회화집**은 앱에 내장되어 있어 즉시 사용할 수 있습니다.

---

## APK 설치 방법

1. 안드로이드 스마트폰으로 `app-debug.apk` 파일을 다운로드하거나 전송합니다.
2. 파일 앱에서 APK를 탭하고, 안내가 나오면 **출처를 알 수 없는 앱 설치 허용**을 켭니다.
3. 설치 완료 후 앱을 실행하고 **마이크 권한**을 허용합니다.

## 인앱 Upstage Solar API 키 설정 방법

APK에는 개인 API 키를 넣지 않아도 빌드·배포할 수 있으며, 앱 안에서 직접 입력해 저장할 수 있습니다.
1. [Upstage Console](https://console.upstage.ai)에 로그인 후 API 키(`up_...`)를 발급받습니다.
2. 앱 하단 **설정** → **Upstage Solar API 키 (`UPSTAGE_API_KEY`)** 입력란에 붙여넣고 **`키 저장`** 을 누릅니다.
3. 저장된 키는 마스킹 표시(`up_A••••••••7890`)되며 `SharedPreferences`에 보관됩니다.
4. (선택) 개발 빌드 시 `local.properties` 또는 환경변수 `UPSTAGE_API_KEY`에 넣어두면 fallback 기본값으로 사용됩니다.

---

## GitHub Actions로 APK 다운로드하는 방법

저장소에 코드가 `push` 되거나 PR이 열릴 때마다 `.github/workflows/android-apk.yml` 워크플로우가 JVM 단위 테스트와 `app-debug.apk` 빌드를 자동으로 수행합니다.

1. GitHub 저장소 상단의 **`Actions`** 탭을 엽니다.
2. 가장 최근 성공한 **`Android Debug APK Build & Test`** 실행 항목을 클릭합니다.
3. 하단 **Artifacts** 섹션에서 **`OneTouchTranslator-debug-apk`** 를 클릭해 압축 파일을 다운로드하고 압축을 풀면 `app-debug.apk`를 얻을 수 있습니다.
4. `v*` 태그(예: `v1.0.0`)를 푸시하면 **Releases** 페이지에도 APK가 자동으로 첨부됩니다.

---

## 로컬 빌드 및 테스트

```bash
./gradlew testDebugUnitTest assembleDebug --no-daemon
```

- 산출물: `app/build/outputs/apk/debug/app-debug.apk`
- 테스트 리포트: `app/build/reports/tests/testDebugUnitTest/index.html`
- 기술 스택: Kotlin 2.0.21, Jetpack Compose (BOM 2024.10.01), Material 3, OkHttp 4.12.0, `kotlinx-serialization-json` 1.7.3, Upstage Solar API (`solar-pro-4` / `solar-mini-4-5`), ML Kit Translate 17.0.3, compileSdk/targetSdk 35, minSdk 26
