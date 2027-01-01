<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="images/banner-en-dark.webp">
  <img src="images/banner-en-light.webp" alt="HyperGO: HyperOS 4를 더 자유롭게" width="100%">
</picture>

<br>
<br>

<a href="https://github.com/EggFine/HyperGO/releases"><img src="https://img.shields.io/github/v/release/EggFine/HyperGO?include_prereleases&display_name=release&style=flat-square&labelColor=0D2430&color=1F86AE&label=%EC%B5%9C%EC%8B%A0%20%EB%B2%84%EC%A0%84" alt="최신 버전"></a>
<img src="https://img.shields.io/badge/HyperOS-4-1F86AE?style=flat-square&labelColor=0D2430" alt="HyperOS 4">
<img src="https://img.shields.io/badge/LSPosed-API%20102%2B-2A9AA5?style=flat-square&labelColor=0D2430" alt="LSPosed API 102+">
<a href="../LICENSE"><img src="https://img.shields.io/badge/%EB%9D%BC%EC%9D%B4%EC%84%A0%EC%8A%A4-GPL--3.0-3DB39C?style=flat-square&labelColor=0D2430" alt="GPL-3.0"></a>

<br>
<br>

[简体中文](../README.md) &emsp; [English](README.en.md) &emsp; [日本語](README.ja.md) &emsp; **한국어** &emsp; [Deutsch](README.de.md) &emsp; [Français](README.fr.md) &emsp; [العربية](README.ar.md)

<br>

HyperOS 4용 LSPosed 모듈입니다. 상태 표시줄, HyperIsland, 제스처, 시스템 앱을 바꾸며, 기능마다 따로 켜고 끌 수 있습니다

**[다운로드](https://github.com/EggFine/HyperGO/releases)** &emsp; [공식 사이트](https://hypergo.eggfine.com/ko) &emsp; [기능](#기능) &emsp; [설치](#설치) &emsp; [자주 묻는 질문](#자주-묻는-질문) &emsp; [피드백](https://github.com/EggFine/HyperGO/issues/new/choose) &emsp; [후원](https://hypergo.eggfine.com/ko/sponsor)

</div>

<br>

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="images/app-en-dark.webp">
  <img src="images/app-en-light.webp" alt="HyperGO의 네 화면: 상태와 고정한 기능이 보이는 홈, 분류별 기능 목록, 프리셋 여섯 가지가 있는 통합 아이콘, 끌어서 배치하는 두 줄 상태 표시줄(화면은 영어)" width="100%">
</picture>

## 기능

**상태 표시줄**

- **두 줄**: 아이콘을 네 영역에 나누어 끌어서 배치합니다. 높이는 그대로입니다
- **통합 아이콘**: 배터리, Wi-Fi, 두 SIM의 신호를 아이콘 하나로 그립니다. 프리셋은 여섯 가지이며 스타일을 코드로 공유할 수 있습니다
- **시계**: 날짜, 음력, 날씨, 배터리 정보, 카운트다운, 원하는 문구를 자유롭게 조합하고 각각 글꼴과 색상을 정할 수 있습니다
- **전체 조정**: 전체 크기와 세로 위치를 한 번에 조정하고, 그 위에서 아이콘을 하나씩 더 조정할 수 있습니다
- **배터리, 신호, 네트워크 속도**: 다양한 스타일을 설정 화면의 실시간 미리보기로 확인하며 고를 수 있습니다

**HyperIsland, 홈 화면, 제스처**

- **HyperIsland**: 상시 표시, 크기 조정, 타사 앱의 진행 상황
- **한 손 작은 화면**: 제스처 바를 아래로 쓸어내리면 화면 전체가 왼쪽 아래나 오른쪽 아래로 줄어듭니다
- **제스처 바와 AI 키**: 탭, 두 번 탭, 길게 누르기, 아래로 쓸기에 원하는 동작을 정합니다. 손전등, 카메라, XiaoAi 화면 인식, 앱 열기, 명령 실행 등을 고를 수 있습니다
- **플로팅 창, 뒤로 가기 제스처, 최근 앱, 앱 볼트**

**알림 및 제어 센터**

- **제어 센터 레이아웃**: 카드를 끌어 옮기고 크기를 바꾸며, 여러 스위치를 카드 하나에 담을 수 있습니다. 모서리와 타일 모양도 조정됩니다. Mi Home 기기를 바로 올려 두고 탭하여 켜고 끌 수 있습니다
- **두 SIM의 5G**: 모바일 데이터 타일을 길게 눌러 두 SIM의 5G를 한 번에 전환하거나, 데이터를 사용하지 않는 SIM의 5G를 차단할 수 있습니다
- **미디어 카드와 밝기**: 미디어 카드 배경에 앨범 커버를 쓰고 진행 바를 얇은 선이나 물결로 바꿀 수 있습니다. 밝기 아이콘을 탭하면 자동 밝기가 전환됩니다

**Flyme 기능**

- **mBack**: 아래쪽 바를 탭하거나 길게 누를 때의 동작을 정합니다. 기존 쓸기 제스처는 그대로입니다
- **홈 화면 색인**: 홈 화면 가장자리를 따라 첫 글자까지 움직인 뒤 아이콘 위에서 손을 떼면 열립니다
- **모서리 바로가기, 아래로 당겨 한 손 모드, 작은 창으로 열기**: 아래쪽 두 모서리에서 앱을 꺼내고, 화면 전체를 내려 위쪽까지 손이 닿게 하고, 앱 사이의 링크를 작은 창으로 엽니다
- **Flyme 작은 창**: 어디에서 연 작은 창이든 Flyme처럼 조작합니다. 아래쪽 바를 끌어 크기를 바꾸고, 빠르게 밀어 미니 창, 전체 화면 또는 화면 가장자리의 가는 선으로 바꿉니다
- **역대 Flyme**: Flyme 1부터 Flyme AIOS 2까지 세대별 특징을 그 세대의 벨소리와 함께 직접 체험합니다
- **시스템 앱 아이콘**: Flyme 1부터 Flyme 12까지의 모습으로 바꿉니다
- **Alive 배경화면**: 잠그고 풀 때마다 그림이 달라집니다. 색, 사진, 글자, 움직임을 바꿔 나만의 배경화면을 만들어 공유하거나, 매일 또는 시간대별로 자동으로 바꿀 수 있습니다
- **Flyme 벨소리**: 원본 벨소리 43곡. 전화가 오면 곡마다 고유한 리듬으로 진동합니다. 메시지, 메일, 캘린더, 기타 알림에도 각각 Flyme 알림음을 정할 수 있습니다
- **Flyme 알림과 제어 센터**: Flyme의 배치, 모양, 애니메이션으로 바뀌며 세로와 가로 화면을 모두 지원합니다. 알림 뒤에 잠금 화면 배경화면을 표시할 수 있고, 상태 표시줄의 컬러 알림 아이콘은 단색으로 바뀝니다

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="images/flyme-en-dark.webp">
  <img src="images/flyme-en-light.webp" alt="Flyme의 네 화면: 첫 페이지, 역대 Flyme 중 Flyme 6의 오프닝과 아이콘 기능, Alive 배경화면 목록(화면은 영어)" width="100%">
</picture>

**시스템과 앱**

- **‘내 기기’ 페이지**: 배경, 글자, 카드를 바꿀 수 있으며 템플릿 여덟 가지가 들어 있습니다
- **글꼴 공방, 라이브 배경화면, 설정 앱의 숨은 항목**
- **잠금 화면 PIN**: 숫자 배열을 섞거나 Flyme처럼 손가락을 밀어서 입력할 수 있습니다
- **앱**: 앱마다 최고 주사율을 정하고, 홈 화면 아이콘에서 설치 파일을 공유하고, 텍스트 선택 메뉴에 원하는 앱만 남길 수 있습니다
- **더 조용하게**: 시스템 앱의 광고와 추천, 앱 설치 시의 차단과 안내를 줄입니다
- **기기 연결**: XiaoAi, 블루투스 이어폰, CarWith, HyperConnect, 후면 디스플레이

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="images/more-en-dark.webp">
  <img src="images/more-en-light.webp" alt="그 밖의 세 화면: ‘내 기기’ 페이지 템플릿, 한 손 작은 화면의 위치와 크기, 앱의 모양과 빛 효과(화면은 영어)" width="100%">
</picture>

<details>
<summary><b>모든 페이지</b></summary>

<br>

| 분류 | 페이지 |
| :-- | :-- |
| **상태 표시줄** | 레이아웃, 두 줄, 통합 아이콘, 표시되는 아이콘, 아이콘 배치, 탭 제스처, 시계, 글꼴 및 두께, 모바일 신호, 2단 신호, 5G / 4G 라벨, Wi-Fi, 네트워크 속도, 배터리, 실시간 하드웨어 정보 |
| **HyperIsland** | HyperIsland 상시 표시, HyperIsland 알림, 플로팅 창 및 제스처 |
| **홈 화면 및 제스처** | 제스처 바, 뒤로 가기 제스처, AI 키, 한 손 작은 화면, 최근 앱 및 앱 볼트, 플로팅 창 |
| **알림 및 제어 센터** | 알림창, 제어 센터, 제어 센터 레이아웃, 잠금 화면 손전등 |
| **Flyme 기능** | mBack, 홈 화면 색인, 아래로 당겨 한 손 모드, 모서리 바로가기, 작은 창으로 열기, Flyme 작은 창, 모양과 동작, 역대 Flyme, 알림, 제어 센터, Alive 배경화면, Flyme 벨소리, Flyme 알림음, 시스템 앱 아이콘, 동전 던지기 |
| **AI 및 기기 연결** | XiaoAi 및 Taplus, 블루투스 이어폰, HyperConnect, CarWith, 후면 디스플레이 |
| **앱 및 설치** | 설치 제한, 패키지 설치 프로그램, 광고 숨기기, Xiaomi 앱 스토어, 시스템 업데이트, 브라우저 및 다운로드, 테마, 글꼴 공방 |
| **개인정보 보호 및 보안** | 사기 방지 및 데이터 업로드, 권한 및 보안 앱, 잠금, 스크린샷 및 클립보드 |
| **시스템** | 화면 및 소리, 백그라운드 및 성능, 무선 디버깅, 통화 및 메시지, 듀얼 SIM 및 NFC, 키보드, 파일 및 백업, 공유 시트 및 통합 검색, 설정 앱, ‘내 기기’ 페이지 |

</details>

HyperGO의 화면은 유리, 기본, Material 3 세 가지 스타일로 볼 수 있습니다. 빛 효과는 바꿀 수도 있고 ‘빛 공방’에서 직접 만들 수도 있습니다. 지원 언어는 简体中文, English, 日本語, 한국어, Deutsch, Français, العربية입니다.

## 설치

**HyperOS 4**, **arm64-v8a**, 그리고 libxposed API 102를 지원하는 **LSPosed**가 필요합니다. LSPosed는 최신 버전을 권장합니다.

1. [Releases](https://github.com/EggFine/HyperGO/releases)에서 APK를 받아 설치하고 LSPosed 관리자에서 HyperGO를 켭니다.
2. 휴대전화를 다시 시작하고 HyperGO를 엽니다. 홈에 ‘활성화됨’이라고 나오면 준비가 끝난 것입니다. 적용 범위가 빠져 있으면 안내에 따라 추가하세요.
3. 원하는 기능을 켠 다음, 아래쪽 안내에 따라 해당 앱이나 시스템 UI를 다시 엽니다.

> [!TIP]
> 처음에는 몇 가지만 켜고, 안정적인지 확인한 뒤 늘려 가세요. 문제가 생겼을 때 어떤 기능 때문인지 찾기 쉽습니다.

Canary가 붙은 것은 미리보기 버전입니다. 업데이트가 빠르지만 안정성은 보장되지 않습니다. 릴리스마다 APK의 SHA-256이 있어 받은 파일을 확인할 수 있습니다.

### 네트워크 사용

HyperGO는 다음 경우에만, 그리고 GitHub에만 연결합니다.

- **업데이트 확인**: 하루에 한 번까지만 확인하며, 다운로드와 설치 여부는 직접 정합니다. ‘정보’ 페이지를 열면 스타 수도 확인합니다. 설정에서 업데이트 확인을 끄면 둘 다 하지 않습니다
- **공지**: 최대 6시간에 한 번, 알려진 문제 등 HyperGO 관련 소식을 확인합니다. 설정에 별도의 스위치가 있으며, 바꾸지 않았다면 업데이트 확인을 끌 때 함께 꺼집니다
- **Flyme 페이지의 자료**: 역대 Flyme의 벨소리와 아이콘은 모두 9.3 MB이며, 처음 들어갈 때 다운로드할지 묻습니다. 전화 벨소리(11.9 MB), 알림음과 제어 센터와 알림 아이콘(모두 2.4 MB), 일부 Alive 배경화면에도 자료가 필요하며, 직접 다운로드를 선택할 때만 받습니다. 파일은 모두 [HyperGO-Extras](https://github.com/EggFine/HyperGO-Extras)에 있어 다른 기기에서 받아 가져올 수도 있습니다

## 자주 묻는 질문

<details>
<summary><b>기능을 켰는데 달라지지 않습니다</b></summary>

<br>

홈에 ‘활성화됨’이라고 나오는지, 해당 앱이 적용 범위에 있는지, 앱을 다시 열었는지 확인하세요. 시스템 프레임워크 기능은 휴대전화를 다시 시작해야 합니다.

기종과 시스템 버전마다 내부 구조가 달라 일부 기능은 작동하지 않을 수 있습니다. ‘설정 > 실행 기록’에서 작동하지 않는 기능과 이유를 볼 수 있으며 루트 권한은 필요하지 않습니다.

‘정보 > 문제 신고’에서 알려 주세요. 기종, 버전, 작동 상태는 자동으로 입력되며 보내기 전에 고칠 수 있습니다. ‘실행 기록’에서 내보낸 보고서도 첨부해 주세요.

</details>

<details>
<summary><b>시스템 UI나 앱이 계속 중단됩니다</b></summary>

<br>

어떤 기능이 세 번 연속으로 실패하면 HyperGO가 그 기능을 자동으로 끄고 시스템 본래의 동작으로 되돌립니다. 횟수는 설정에서 바꿀 수 있고, 꺼진 기능의 수는 홈에 표시됩니다.

시스템 UI나 앱, 시스템 전체가 잇따라 중단되면 HyperGO는 그곳에서 작동을 멈춥니다. 다시 시작해도 자동으로 풀리지 않으며, ‘실행 기록’에서 ‘다시 실행’을 눌러야 합니다.

그래도 해결되지 않으면 마지막에 켠 기능을 끄거나 LSPosed 관리자에서 HyperGO를 끈 뒤 다시 시작하세요.

</details>

<details>
<summary><b>내 설정을 다른 사람과 공유하려면?</b></summary>

<br>

기능 페이지 오른쪽 위의 공유 버튼으로 그 페이지의 설정을 공유합니다. 여러 페이지를 한 번에 공유하려면 ‘설정 > 설정 공유’를 사용하세요. 코드를 복사하거나 QR 코드가 있는 사진 또는 파일로 보낼 수 있습니다.

받은 사람은 ‘설정 > 설정 가져오기’에서 코드를 붙여 넣거나 사진과 파일을 열고, 바뀌는 항목을 확인한 뒤 가져옵니다. 위험한 설정과 개인적인 내용은 기본으로 선택되지 않으며, 글꼴과 사진은 포함되지 않습니다.

</details>

<details>
<summary><b>휴대전화를 바꾸거나 다시 설치한 뒤 설정을 복원하려면?</b></summary>

<br>

‘설정 > 전체 백업’에서 파일을 내보내고 새 휴대전화의 ‘설정 가져오기’에서 엽니다. 백업에는 직접 입력한 문구가 들어 있으므로 다른 사람에게 보내지 않는 것이 좋습니다.

</details>

<details>
<summary><b>제거하기 전에 할 일이 있나요?</b></summary>

<br>

시스템 앱 아이콘을 바꿨다면 먼저 ‘Flyme 기능 > 시스템 앱 아이콘’에서 ‘HyperOS 아이콘으로 되돌리기’를 누르세요. 아이콘은 시스템에 저장되므로 HyperGO를 지워도 남습니다. 다른 기능은 제거하고 다시 시작하면 더는 작동하지 않습니다.

</details>

## 소스에서 빌드하기

JDK 17, Android SDK Platform 37, NDK 28.2.13676358, CMake 3.22.1이 필요합니다.

```shell
git submodule update --init
./gradlew assembleDebug
```

직접 빌드한 버전은 릴리스와 서명이 달라 서로 덮어써서 설치할 수 없습니다.

이전 버전 지원을 유지하면서 시스템 앱의 새 버전에 맞추는 방법은 [compat.md](compat.md)(중국어)에 있습니다.

## HyperGO 후원하기

HyperGO가 도움이 되었다면 스타를 눌러 더 많은 사람에게 알려 주세요. [후원](https://hypergo.eggfine.com/ko/sponsor)도 할 수 있습니다. 후원하지 않아도 모든 기능을 무료로 쓸 수 있습니다.

## 감사의 말

[libxposed](https://github.com/libxposed), [DexKit](https://github.com/LuckyPray/DexKit), [miuix](https://github.com/compose-miuix-ui/miuix), [Jetpack Compose](https://github.com/androidx/androidx). 모두 Apache-2.0 라이선스로 배포됩니다.

## 라이선스 및 면책

HyperGO는 [GPL-3.0-or-later](../LICENSE)로 배포되는 제3자 오픈 소스 프로젝트이며 Xiaomi 및 Meizu와 관련이 없습니다. HyperOS는 Xiaomi의 상표이고 Flyme는 Meizu의 상표입니다.

> [!WARNING]
> HyperGO는 시스템 구성 요소를 바꿉니다. 시스템 UI 중단, 기능 이상, 심하면 부팅 불가가 생길 수 있습니다. 사용하기 전에 백업하고 복구 방법을 확인하세요. CorePatch, 사기 방지 및 데이터 업로드 끄기 같은 기능은 보안을 낮추므로 신중히 결정하세요. 이 소프트웨어는 어떤 보증도 제공하지 않으며, 사용에 따른 결과는 사용자 본인의 책임입니다.
