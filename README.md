# OneTouchTranslator (베트남 여행 오프라인 상품 번역 + 메뉴판 자동 계산서 + 음성 통역)

베트남 여행 중 오프라인/온라인 환경 모두에서 사용할 수 있도록 설계된 **안드로이드용 [오프라인 상품 번역 + 하이브리드 메뉴판 자동 계산서 + 한↔베 원터치 음성 통역] 앱**입니다.

---

## ⚡ 고속 파이프라인 (기본값)

모든 기능의 체감 속도를 높이기 위해 "이미지를 통째로 LLM에 넣는" 구조를 **OCR → 경량 텍스트 LLM** 구조로 바꿨습니다. 기존 방식은 **설정 → 사진 분석 방식**에서 그대로 선택할 수 있습니다.

| 기능 | 기존 | 고속 (기본) |
| --- | --- | --- |
| 메뉴 계산서 | Gemini/Gemma VLM이 이미지 전체를 JSON으로 추출 | ML Kit OCR(온디바이스, 수십~수백 ms) + 규칙 기반 가격 파서 → 행을 **즉시 표시**, 메뉴명은 내장 사전(약 100개 요리) → 나머지만 Solar/Gemma로 30개씩 배치 번역. 여러 장은 병렬 처리. 실패 시 기존 VLM 경로로 자동 폴백 |
| 상품 번역 | Gemma 4 E4B 이미지 프리필(수천 토큰) + JSON 이중 추론 | OCR 텍스트만 Solar(온라인) 또는 Gemma 텍스트 모드로 요약. 글자가 거의 없으면 VLM 폴백 |
| 텍스트/음성 번역 | JSON 스키마 강제 + 원문 재출력 | 평문 단일 패스(출력 토큰 절반 이하), Solar Mini 기본, 영구 LRU 캐시(300건)+회화집 즉시 응답 |
| Gemini Vision | thinking 기본 활성 | `thinkingBudget: 0`, `gemini-2.5-flash-lite` 선택 가능 |
| Gemma 초기화 | 매번 GPU→하이브리드→CPU 순차 시도 | 성공한 백엔드를 기억(3일)해 실패 경로 건너뜀, 앱 실행 직후 백그라운드 미리 로드(설정에서 끌 수 있음) |
| 네트워크 | 요청마다 새 연결 | 공유 OkHttp 커넥션 풀 + 온라인 전환 시 TLS 사전 연결 |

**OCR 후 번역·정리 모델 선택** (설정 → 사진 분석 방식): `자동 (Solar → Gemma)`(기본) / `Upstage Solar` / `Gemma 4 온디바이스` / `Gemini (텍스트 전용)`. 선택한 클라우드 모델이 오프라인·키 없음·오류이면 Gemma 온디바이스로 대체합니다. Gemini를 고르지 않으면 OCR 실패 시에도 Gemini 이미지 분석으로 넘어가지 않고 크롭 + Gemma로 처리해 Gemini 크레딧을 쓰지 않습니다(정밀 모드를 직접 고르거나 상품 탭의 클라우드 재시도를 누를 때만 사용).

> 실제 배속은 기기·네트워크에 따라 다릅니다. 이미지 기반 기능(OCR 경로)과 캐시 적중 번역에서 가장 큰 개선(10배 이상)이 나며, 순수 LLM 번역은 2~5배 수준입니다. 더 빠른 온디바이스 추론이 필요하면 `gemma*.litertlm` 형식의 Gemma E2B 모델 파일을 **파일 가져오기**로 설치할 수 있습니다.

---

## 주요 화면 및 모드 구성 (하단 고정 4탭 전환 + TDS Mobile)

화면 하단 고정 4탭 내비게이션 바(**`상품 번역` / `메뉴 계산서` / `번역` / `잔돈 계산`**)와 `HorizontalPager` 스와이프 전환으로 한 손에서도 즉시 오갈 수 있습니다(이미지 크롭·카메라·음성 녹음 중에는 스와이프 충돌을 자동 차단).
UI 전체는 **TDS Mobile 디자인 시스템**(`ui/theme/TdsTokens.kt`, `ui/theme/TdsTheme.kt`)을 따르며, 상단 배지에서 실시간 **네트워크 상태(`온라인` / `오프라인`)** 와 현재 탭의 활성 엔진(**`Gemma 4 (온디바이스 VLM)`** / **`Gemini Vision · 온라인 메뉴 파싱`** / **`Upstage Solar (온라인 번역)`** / **`VND 지갑 · 오프라인 잔돈 계산`**)을 바로 확인할 수 있습니다.

### 모드 1: 상품 번역 (오프라인 기본)
1. **CameraX 촬영 / 갤러리 선택 + 커스텀 크롭:** 베트남어 성조(dấu)가 뭉개지지 않도록 사용자가 번역할 영역만 드래그·확대·90° 회전해 크롭합니다.
2. **온디바이스 VLM (`LiteRT-LM` + `Gemma 4 E4B`):** 크롭 이미지를 긴 변 최대 `1024px`로 리사이징해 로컬 `Gemma 4 E4B`에 전달합니다 (`Backend.GPU()` OpenCL 우선 적용, 초기화/추론 실패 시 `Backend.CPU()` 자동 폴백).
3. **환각 방지 3항목 요약 카드 + 번역 탭 연동:**
   - **상품명 및 종류** (원문 텍스트 보조 표시)
   - **핵심 특징·맛·용도** (1~2줄)
   - **주의사항** (알레르기 유발 성분, 고수(`rau mùi` / `ngò`) 포함 여부, 사용법 등 — 감지 시 강조 표시)
   - **`번역 탭으로 보내기`**: 읽힌 원문(또는 상품명)을 `번역` 탭으로 넘겨 온라인 시 `Upstage Solar`(`UPSTAGE_API_KEY`)로 바로 재번역합니다.

### 모드 2: 메뉴 계산서 (하이브리드)
1. **이미지 입력:** 메뉴판 1장 이상 CameraX 연속 촬영 또는 갤러리 다중 업로드 (`1536px` 긴 변 리사이징, **JPEG 80%** 압축).
2. **하이브리드 메뉴 파싱:**
   - **[온라인]** `Gemini Vision` (`gemini-2.5-flash`, `responseMimeType = "application/json"`, `responseSchema` Structured Output)로 전체 메뉴를 한 번에 추출합니다.
   - **[오프라인 폴백]** 네트워크가 없거나 온라인 호출이 실패하면 안내 토스트를 띄우고, 영역 크롭 후 온디바이스 `Gemma 4 E4B`로 **3~5개 항목씩 부분 추출**해 리스트에 누적 추가(**`+ 메뉴 더 찍기`**)할 수 있습니다.
3. **JSON 데이터 스키마:**
   ```json
   {
     "currency": "VND",
     "items": [
       {
         "id": "item_1",
         "category": "음료",
         "original_name": "Cà phê sữa đá",
         "translated_name": "연유 아이스 커피",
         "price": 35000,
         "needs_review": false
       }
     ]
   }
   ```
4. **자동 계산서 편의 기능:** 하단 `메뉴 계산서` 탭 배지(담은 주문 수 또는 인식 항목 수 표시), 카테고리 필터(`TdsFilterChip`), 가격 확인 필요(`needs_review`) 배지 및 항목 직접 수정, 수량 스테퍼, 실시간 VND 합계/예상 원화 환산(오프라인 환율 커스텀 설정), 1/N 더치페이 계산, 베트남어 주문 카드(`180° 뒤집기` + TTS 읽어주기), 개별 메뉴·주문 문구 **`번역 탭으로 보내기`**.

### 모드 3: 번역 (음성/텍스트 통역 · Upstage Solar + Gemma 4 온디바이스)
- **Upstage Solar(`solar-pro-4` / `solar-mini-4-5`, `UPSTAGE_API_KEY`) + Gemma 4 E4B 온디바이스(`KO ↔ VI`)** 양방향 하이브리드 통역, 직접 입력, 여행 회화집, 최근 기록(30건), 문장 수정, 180° 뒤집기, 수동 TTS 재생을 지원합니다 (ML Kit 미사용 · 비전 탭과 동일한 단일 Gemma 4 엔진 공유).
- `직접 입력` / `회화집` / `기록` 버튼은 `번역` 탭 내부 상단으로, `설정` 버튼은 앱 공통 상단 바 우측으로 재배치해 하단 3탭 바와 중복되지 않도록 정리했습니다.
- 음성 자동 녹음은 **번역 탭** 진입 시에만 동작하며, 다른 탭으로 이동하거나 스와이프하면 마이크를 즉시 해제합니다(`cancelListeningToIdle()`).

### 모드 4: 잔돈 계산 (오프라인 VND 지갑)
- **권종별 보유 지폐 저장:** 베트남 동 10종(폴리머 `10k~500k`, 면 소액권 `500~5k`)의 남은 장수를 로컬에 영구 저장하며, 스테퍼(`-`/`+`)와 직접 입력 다이얼로그로 쉽게 수정할 수 있습니다.
- **5가지 지불 목표 최적화:** **`깔끔하게`**, **`잔돈 털기`**, **`거스름돈 최소`**, **`최소 장수`**, **`고액권 깨기`** 중 원하는 목표를 고르면 현재 지갑에서 중복·불필요한 과다 지불이 없는 최적 조합과 다른 목표 추천을 비교해 보여줍니다.
- **지불 반영 및 되돌리기:** 추천 조합을 누르면 낸 지폐는 빼고 예상 거스름돈은 더해 지갑을 즉시 갱신하며, 직전 상태 1단계 **되돌리기**와 **2만동·50만동 색상 혼동 주의** 배지를 제공합니다. **메뉴 계산서**의 주문서 시트에서 합계/1인 금액을 바로 넘겨 계산할 수도 있습니다.

---

## 모델 및 API 키 설정 가이드

### 1. 온디바이스 `Gemma 4 E4B` (`.litertlm`, 약 3.49GB) 설치 및 보존
`Gemma 4 E4B` 하나만 설치하면 **`GEMINI_API_KEY`·`UPSTAGE_API_KEY`나 인터넷 연결 없이 온디바이스 단독으로 ① 한↔베 음성/텍스트 번역, ② 상품 사진 번역, ③ 메뉴판 크롭 분석이 모두 동작**합니다.
1. **인앱 다운로드 (DoH DNS 폴백 + 자동 이어받기):** 우상단 **설정** → **`Wi-Fi에서 Gemma 4 E4B 다운로드`**. 시스템 DNS가 `huggingface.co`를 찾지 못할 때 Cloudflare(`1.1.1.1`)/Google(`8.8.8.8`) DoH로 자동 우회하며, 네트워크 일시 끊김 시 `.part` 이어받기를 자동 재시도합니다.
2. **브라우저 다운로드 / 기기 파일 불러오기 (오프라인):** **설정** → **`브라우저로 다운로드`**(또는 PC/SD카드 복사)로 `Download` 폴더에 받은 `.litertlm` 파일을 **`기기 파일에서 불러오기 (.litertlm)`** 로 선택하면 진행률 표시와 함께 등록됩니다.
3. **앱 삭제 대비 영구 백업 & 덮어쓰기 업데이트:**
   - 설치 후 **`Download 폴더에 영구 백업`** 을 누르면 `내 파일 → 다운로드(Download) → OneTouchTranslator/gemma-4-E4B-it.litertlm`에 보관되어 앱을 삭제해도 파일이 유지됩니다.
   - 고정 디버그 서명키(`app/debug.keystore`)가 적용되어 새 APK 설치 시 앱 삭제 없이 그대로 덮어쓰기 업데이트(모델·설정 유지)할 수 있습니다.
4. **개발용 `adb push`:**
   ```bash
   adb push gemma-4-E4B-it.litertlm /data/local/tmp/gemma-4-E4B-it.litertlm
   adb shell run-as com.onetouch.translator mkdir -p files/models
   adb shell run-as com.onetouch.translator cp /data/local/tmp/gemma-4-E4B-it.litertlm files/models/
   adb shell rm /data/local/tmp/gemma-4-E4B-it.litertlm
   ```

### 2. API 키 설정
- **Gemini 2.5 Flash API 키 (`GEMINI_API_KEY`):** 온라인 메뉴판 전체 자동 파싱에 사용. 앱 내 **설정** → **Gemini Vision**에서 저장하거나, 빌드 시 `local.properties` / 환경변수 `GEMINI_API_KEY`로 주입할 수 있습니다.
- **Upstage Solar API 키 (`UPSTAGE_API_KEY`):** 음성 통역 탭 클라우드 번역에 사용. 앱 내 **설정** 또는 `local.properties` / 환경변수 `UPSTAGE_API_KEY`로 설정할 수 있습니다.

---

## 로컬 빌드 및 테스트

```bash
./gradlew testDebugUnitTest assembleDebug --no-daemon
```

- 산출물: `app/build/outputs/apk/debug/app-debug.apk`
- 테스트 리포트: `app/build/reports/tests/testDebugUnitTest/index.html`
- 주요 기술 스택: Kotlin `2.4.21`, Jetpack Compose (BOM `2024.10.01`), Material 3, MVVM, CameraX `1.4.1`, `ExifInterface 1.3.7`, Google AI Edge `LiteRT-LM` (`litertlm-android:0.21.0`), Gemini 2.5 Flash REST API, Upstage Solar API, `kotlinx-serialization-json 1.7.3`, OkHttp `4.12.0`, compileSdk/targetSdk `35`, minSdk `26`.
