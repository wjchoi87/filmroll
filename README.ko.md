# FilmRoll

[English](README.md) · **한국어**

안드로이드 필름 카메라 앱입니다. 필름을 고르고, 필터가 실시간으로 입혀진 뷰파인더로 찍으면 사진이 36컷 필름 롤에 차곡차곡 쌓입니다. 진짜 필름을 끼운 것처럼요.

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Sponsor](https://img.shields.io/badge/Sponsor-%E2%9D%A4-ea4aaa)](https://github.com/sponsors/wjchoi87)

## 주요 기능

- **실시간 필름 뷰파인더**: 색감·그레인·비네팅을 OpenGL ES로 실시간 렌더링하고, 그레인은 프레임마다 살아 움직입니다.
- **필름 10종**: 무료 4종(Portra 400 · Superia 400 · Gold 200 · HP5 Plus), Pro 6종(CineStill 800T · Ektar 100 · Velvia 50 · Vista 200 · Ultramax 400 · SX-70). 필름마다 강도 조절 가능.
- **필름 롤**: 롤 하나에 36컷. 다 차면 다음 촬영부터 새 롤로 넘어가고, 원할 때 직접 새 롤을 시작할 수도 있습니다. 롤마다 찍은 컷수와 남은 컷수를 보여 줍니다.
- **롤 보기**: 퍼포레이션과 프레임 번호가 있는 가로 필름 스트립으로 롤을 넘겨 보고, 사진을 열면 좌우 넘김·핀치 줌·더블탭을 지원합니다.
- **카메라 기본기**: 0.5x 초광각(지원 기기에서만 표시), 줌 다이얼, 화면 비율, 전후면 전환, 셔터음 켜기/끄기.
- **갤러리 편집**: 이미 찍어 둔 사진에도 필름 룩을 입힐 수 있습니다.
- **기기 안에서만 처리**: 계정도, 업로드도 없습니다. 사진은 폰 안에서 처리하고 저장합니다.

## 무료와 Pro

FilmRoll은 광고가 있는 무료 앱입니다. **FilmRoll Pro**는 구독이 아닌 1회 결제로, Pro 필름 6종을 열고 전면 광고를 없앱니다. 배너 광고는 남습니다.

## 빌드

필요한 것: Android Studio(또는 Android SDK), JDK 17. 최소 지원 버전은 Android 8.0(API 26)입니다.

```bash
git clone https://github.com/wjchoi87/filmroll.git
cd filmroll
./gradlew assembleDebug        # app/build/outputs/apk/debug/
./gradlew testDebugUnitTest    # 단위 테스트
```

참고:

- git clone 한 폴더에서 빌드해야 합니다. `versionCode`를 git 커밋 수로 계산합니다.
- 디버그 빌드는 Pro가 해금된 상태로 시작하고, 광고는 항상 Google 테스트 ID를 씁니다.
- 릴리스 서명은 이 저장소에 없는 로컬 `keystore.properties`에서 읽습니다. 이 파일이 없으면 릴리스 빌드는 서명되지 않습니다.
- 직접 빌드해 배포하려면 `AndroidManifest.xml`의 AdMob 앱 ID와 `AdIds.kt`의 광고 단위 ID를 본인 것으로 바꾸세요.

## 기여

버그 제보와 Pull Request를 환영합니다. 큰 변경은 먼저 이슈로 이야기해 주세요.

## 후원

FilmRoll이 마음에 드셨다면 [GitHub Sponsors](https://github.com/sponsors/wjchoi87)로 개발을 응원해 주세요. 앱에서 FilmRoll Pro를 구매해 주시는 것도 큰 힘이 됩니다.

## 라이선스

소스 코드는 [GNU General Public License v3.0](LICENSE)을 따릅니다. 수정한 버전을 배포하려면 그 소스도 같은 라이선스로 공개해야 합니다.

**FilmRoll** 이름과 앱 아이콘은 라이선스 대상이 아닙니다. 직접 빌드해 배포할 때는 다른 이름과 아이콘을 써 주세요.

Portra, Ektar, Superia, Velvia, HP5, CineStill, SX-70 등 필름 이름은 각 소유자의 상표입니다. FilmRoll은 이들과 제휴하거나 보증받지 않았으며, 필름 룩은 독자적으로 근사한 것입니다.
