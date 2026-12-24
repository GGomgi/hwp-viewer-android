# 한눈 HWP

광고 없이 HWP 5와 HWPX를 읽는 Android 앱입니다. 문서 열기와 변환은 기기 안에서 처리합니다.

**[최신 APK 받기](https://github.com/GGomgi/hwp-viewer-android/releases/latest)** · [버전별 다운로드](https://github.com/GGomgi/hwp-viewer-android/releases)

Android 9 이상과 최신 Android System WebView를 권장합니다. 첫 설치 때 브라우저 또는 파일 관리자의 앱 설치 허용을 요청받을 수 있습니다.

## 사용법

| 메뉴 | 기능 |
| --- | --- |
| 열기 | 시스템 파일 선택기에 HWP·HWPX 형식을 요청합니다. 확대는 두 손가락으로, 쪽 이동은 위아래로 합니다. |
| 열기 길게 누르기 | 선택한 폴더에서 확장자로 찾거나, 형식이 잘못 분류된 문서를 직접 고릅니다. |
| 공유 | 원본 파일 한 개를 Android 공유 화면으로 보냅니다. |
| ⋯ → PDF로 저장 | 모든 쪽을 이미지 기반 PDF 하나로 저장합니다. 문자 검색은 지원하지 않습니다. |
| ⋯ → JPG / PNG로 저장 | 현재 쪽 또는 모든 쪽을 각각의 이미지로 저장합니다. |
| ⋯ → 업데이트 확인 | 공개 GitHub Releases의 최신 정식 버전을 확인합니다. 새 버전이 있으면 다운로드와 검증 후 Android 설치 화면을 엽니다. |
| ⋯ → 정보 | 버전과 오픈소스 고지를 표시합니다. |

일부 파일 앱은 관련 없는 파일도 회색으로 표시하거나 HWPX를 일반 데이터 또는 ZIP으로 잘못 분류합니다. 이때 **파일이 보이지 않나요? → 형식 미지정 파일에서 찾기**를 이용하세요. 확장자와 헤더를 모두 확인합니다.

## 범위와 개인정보

- 문서마다 최대 64 MiB, 3,000쪽입니다. HWP 3, 암호가 걸린 문서와 일부 배포용 문서는 지원하지 않습니다. 글꼴, 표, 수식, 그림 배치가 원본과 다를 수 있습니다. 대형 문서는 메모리 부족으로 처리에 실패할 수 있습니다.
- 전체 저장소 접근 권한을 요청하지 않습니다. 공유를 위해 선택된 원본 사본을 앱 전용 캐시에 둡니다. 24시간이 지난 캐시 파일은 다음 실행 시 정리합니다. Android 설정에서 캐시를 지워도 됩니다.
- 문서 렌더러는 앱 내부 자원만 읽고 SVG는 이미지로 표시합니다. 업데이트 확인과 다운로드에만 앱에서 인터넷을 사용합니다. 광고 및 분석 SDK가 없습니다.
- 자동 설치 권한이 없습니다. **업데이트 확인**에서 새 버전 다운로드에 동의한 뒤 필요하면 한눈 HWP의 앱 설치를 허용하고 시스템 설치 화면에서 승인하세요. APK의 SHA-256, 앱 ID, 버전, 서명 인증서를 확인합니다.

## 빌드 및 검증

JDK 17 또는 20, Node.js 24, Android SDK Platform 36과 Build Tools 36.0.0을 사용합니다. SDK의 위치를 ANDROID_HOME에 지정하거나 프로젝트의 .tools/sdk에 설치합니다. JAVA_HOME은 JDK 폴더를 가리키도록 설정합니다. 별도 IDE가 필요하지 않습니다.

```sh
npm ci --ignore-scripts
npm test
npm run build
```

테스트는 두 쪽짜리 HWP와 HWPX를 생성하고 다시 읽어서 한글과 숫자를 검사합니다. 개발 빌드는 매번 일회용 서명 키로 build 폴더에 생성됩니다. 정식 앱 위에 설치할 수 없습니다.

에뮬레이터에서 build/sample.hwp를 열고 전체 PDF, 첫 쪽 JPG, 두 번째 쪽 PNG를 기본 이름으로 저장합니다. 결과를 build/exports에 복사한 뒤 Pillow와 PyMuPDF가 있는 환경에서 다음을 실행합니다.

```sh
python test/check_exports.py
```

## 정식 배포

1. package.json의 버전을 올립니다. 예를 들어 `npm version patch --no-git-tag-version`으로 잠금 파일도 함께 갱신합니다. 버전 코드는 major × 10000 + minor × 100 + patch이며 minor와 patch는 각각 0에서 99까지입니다.
2. Windows 배포 PC에서 `npm ci --ignore-scripts`와 `npm test` 후 `.\scripts\sign.ps1`을 실행합니다. 기존 인증서의 SHA-256은 `15caeb87e2c40ceab706452dc56963bb0c18c796bb7ba970ad6141dfa7e20b18`입니다. 새 키로 바꾸면 기존 앱을 업데이트할 수 없습니다. 키와 암호는 저장소에 넣지 않습니다.
3. 설치 및 변환을 검증하고 커밋을 main에 푸시한 뒤 해당 커밋에 vX.Y.Z 태그를 붙입니다.
4. 같은 버전의 hannun-X.Y.Z.apk를 태그의 GitHub 정식 릴리스에 첨부합니다. 앱은 최신 정식 릴리스의 정확한 파일 이름과 GitHub 제공 digest를 확인합니다.

## 오픈소스

문서 처리는 [Edward Kim의 rhwp](https://github.com/edwardkim/rhwp)와 [@rhwp/core 0.9.3](https://www.npmjs.com/package/@rhwp/core/v/0.9.3)을 사용합니다. MIT 라이선스 원문과 종속 구성 요소 고지를 APK의 assets/LICENSE와 assets/notices에 포함합니다.

한글과컴퓨터의 한글 문서 파일(.hwp) 공개 문서를 참고한 독립 앱입니다. 한글과컴퓨터의 공식 제품이 아닙니다.
