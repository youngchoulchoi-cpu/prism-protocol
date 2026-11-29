# 프리즘 프로토콜 (PRISM PROTOCOL)

미래풍 3D 코인 합(合) 턴제 전투 게임. 인터넷 연결 없이 실행됩니다.

## APK 받기
저장소의 **Releases**에서 최신 `PrismProtocol.apk`를 받아 설치하세요. `main`에 푸시할 때마다 GitHub Actions가 자동으로 빌드합니다.

## 폴더 구성
- `app/src/main/assets/www/` — 게임 본체(`index.html`), three.js, 폰트 (브라우저로 열어도 실행)
- `.github/workflows/build-apk.yml` — APK 자동 빌드

## APK 만들기 (Android Studio)
1. Android Studio에서 **Open** → 저장소 폴더 선택
2. Gradle 동기화가 끝날 때까지 대기 (Gradle 래퍼가 없으면 안내 창에서 생성 허용)
3. 메뉴 **Build → Build App Bundle(s) / APK(s) → Build APK(s)**
4. 완성 파일: `app/build/outputs/apk/debug/app-debug.apk` → 휴대폰에 옮겨 설치 (출처를 알 수 없는 앱 설치 허용 필요)

배포용 서명 APK는 **Build → Generate Signed Bundle / APK**에서 키를 만들어 생성하세요.

## 요구 사항
- Android 7.0(API 24) 이상, 최신 Android System WebView 권장 (WebGL 사용)
- 한글 폰트는 기기 기본 폰트를 사용하고, 숫자·영문용 Orbitron 폰트는 앱에 포함되어 있습니다.

## 게임 수정
`index.html` 한 파일에 게임 로직·연출·음악이 모두 들어 있습니다. 수정 후 `app/src/main/assets/www/index.html`을 고친 뒤 푸시하면 새 APK가 자동으로 만들어집니다.

## 크레딧
- 3D 캐릭터 모델 `Soldier.glb`, `Xbot.glb`: three.js 공식 예제 에셋(Mixamo 캐릭터·애니메이션)
- 렌더링: three.js r128 (MIT)
- 폰트: Orbitron (SIL OFL)
