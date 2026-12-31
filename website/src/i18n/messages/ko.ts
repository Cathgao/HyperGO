import type { Messages } from "./zh"

export const ko: Messages = {
  skip: "본문으로 건너뛰기",
  nav: {
    label: "주 메뉴",
    home: "홈",
    features: "기능",
    changelog: "업데이트",
    help: "도움말",
    download: "다운로드",
    sponsor: "후원",
    open: "메뉴 열기",
    close: "메뉴 닫기",
    toHome: "HyperGO 홈",
  },
  theme: {
    toggle: "어두운 화면과 밝은 화면 전환",
    light: "밝게",
    dark: "어둡게",
  },
  language: { choose: "언어 선택", dismiss: "닫기" },
  battery: "맨 위로 이동, 이 페이지의 {level}% 남음",
  progressDone: "완료",
  hero: {
    title: "HyperOS 4를\n내 방식대로",
    lead: "HyperGO는 상태 표시줄, HyperIsland, 제스처, 시스템 앱을 바꾸는 LSPosed 모듈입니다. 모든 기능을 하나씩 켜고 끌 수 있습니다.",
    download: "{name} 다운로드",
    features: "기능 보기",
    onNote: "끄면 HyperGO가 없을 때의 이 사이트를 볼 수 있습니다",
    offNote: "모든 기능이 적용되지 않습니다. 설정은 그대로 유지됩니다",
  },
  fusion: {
    title: "아이콘 네 개를 하나로",
    lead: "배터리, Wi-Fi, 두 SIM의 신호를 통합 아이콘 하나로 그려 원래 배터리 자리에 표시합니다.",
    styles: "통합 아이콘 스타일",
    pick: "하나를 고르면 이 페이지 모서리의 아이콘도 바뀝니다",
    usual: "평소",
  },
  dual: {
    title: "두 줄이 되어도 높이는 그대로",
    lead: "아이콘은 네 영역으로 나뉘며 끌어서 배치할 수 있습니다. 여기서 직접 옮겨 보거나, 눌러서 위치를 고르세요.",
    preview: "두 줄 상태 표시줄 실시간 미리보기",
    moveTo: "{item} 옮길 위치",
    chip: "{item}, {zone}",
    moved: "{item} 이동: {zone}",
    changed: "‘{name}’(으)로 바꿨습니다",
  },
  island: {
    title: "HyperIsland는\n언제나 그 자리에",
    lead: "페이지 맨 위의 메뉴가 바로 HyperIsland입니다. 설정을 바꾸며 어떻게 달라지는지 확인해 보세요.",
    leadPaused:
      "HyperGO가 일시중지되어 위쪽의 HyperIsland도 사라졌습니다. 첫 화면의 스위치를 다시 켜면 설정을 시험해 볼 수 있습니다.",
    simulate: "다운로드 해보기",
    downloading: "다운로드 중",
    play: "음악 재생 해보기",
    stop: "재생 멈추기",
  },
  small: {
    title: "손이 닿지 않나요?\n화면을 끌어내리세요",
    lead: "‘한 손 작은 화면’을 켜고 제스처 바를 아래로 쓸면 화면 전체가 왼쪽 아래나 오른쪽 아래로 작아집니다. 빈 곳을 누르면 돌아갑니다. 이 페이지에서도 됩니다.",
    left: "왼쪽 아래로",
    right: "오른쪽 아래로",
    restore: "빈 곳을 누르면 돌아갑니다",
  },
  screens: {
    title: "바꾸면서 바로 확인",
    lead: "설정 페이지에 실시간 미리보기가 있어 홈 화면으로 돌아가 확인할 필요가 없습니다.\n앱은 7개 언어를 지원합니다.",
    previous: "이전",
    next: "다음",
    label: "앱 스크린샷",
    alt: "HyperGO의 ‘{page}’ 화면",
    home: "모듈 상태, 고정한 기능, 최근 사용한 페이지",
    features: "분류별로 정리되며 사용 중인 기능 수가 표시됩니다",
    fused: "모양, 선 굵기, 위치별 내용을 모두 바꿀 수 있습니다",
    dual: "길게 눌러 옮기고 눌러서 수정, 위에는 실시간 미리보기",
    device: "템플릿 8종, 나만의 템플릿도 저장할 수 있습니다",
    small: "위치, 축소 비율, 배경",
    look: "유리, 기본, Material 3 세 가지 스타일과 빛 효과",
    ages: "역대 Flyme",
    topic: "mBack, 측면 색인, 모서리 창을 한꺼번에 켤 수 있습니다",
    age: "Flyme 1부터 Flyme AIOS 2까지, 세대마다 다른 오프닝",
    try: "세대별 특징을 그 세대의 벨소리와 함께 직접 체험합니다",
    alive: "잠그고 풀 때마다 그림이 달라지고, 직접 만들 수도 있습니다",
  },
  more: {
    title: "바꿀 수 있는 설정 {count}개 이상",
    lead: "{categories}개 분류, {pages}개 페이지. 시스템에 영향을 주는 기능은 기본적으로 모두 꺼져 있으니 필요한 것만 켜세요.",
  },
  guard: {
    title: "세 번 실패하면 스스로 멈춤",
    lead: "기종과 시스템 버전마다 내부 구조가 달라 작동하지 않는 기능이 생길 수 있습니다. HyperGO는 휴대전화를 쓸 수 있는 상태부터 지킵니다.",
    first: "첫 번째 오류",
    firstNote: "실행 기록에 남아 원인을 볼 수 있습니다",
    second: "두 번째 오류",
    secondNote: "연속된 오류만 셉니다. 한 번 성공하면 처음부터 다시 셉니다",
    third: "세 번째 오류",
    thirdNote: "해당 기능을 자동으로 끄고 시스템 원래 동작으로 돌립니다",
    pause: "계속 종료되면 전체 일시중지",
    pauseNote:
      "시스템 UI나 앱이 반복해서 종료되면 HyperGO는 그 안에서 실행을 멈춥니다. 재부팅해도 저절로 다시 시작하지 않으며, 결정은 사용자에게 맡깁니다.",
    record: "실행 기록은 루트가 필요 없습니다",
    recordNote:
      "적용되지 않은 기능과 그 이유가 나와 있습니다. 문제를 신고할 때 여기서 보고서를 내보낼 수 있습니다.",
    open: "오픈 소스",
    openNote:
      "HyperGO는 GPL-3.0 라이선스로 공개되며 <a>모든 코드가 GitHub에 있습니다</a>. 업데이트 확인은 끌 수 있고, 끄면 별 개수도 조회하지 않습니다.",
  },
  closing: {
    title: "먼저 설치하고, 하나씩 켜세요",
    lead: "처음에는 몇 개만 켜고, 안정적인지 확인한 뒤 늘려 가세요.",
  },
  released: "{date} 출시, {size}",
  releasedOnly: "{date} 출시",
  footer: {
    note: "제3자 오픈 소스 프로젝트이며 Xiaomi 및 Meizu와 관련이 없습니다. HyperOS는 Xiaomi의 상표이고 Flyme는 Meizu의 상표입니다. 사용하기 전에 백업하고 복구 방법을 확인하세요.",
    pages: "페이지",
    links: "프로젝트 링크",
    repo: "GitHub 저장소",
    modules: "LSPosed 모듈 저장소",
    issues: "문제 신고",
    license: "GPL-3.0 라이선스",
  },
  features: {
    title: "모든 기능",
    search: "기능 검색",
    placeholder: "예: 광고, Wi-Fi, 5G",
    clear: "지우기",
    found: "{count}개 찾음",
    total: "설정 {count}개, {release} 기준",
    all: "전체",
    categories: "기능 분류",
    items: "{count}개",
    group: "{group}: {title}",
    restart: "변경 후 다시 시작할 앱: {apps}",
    nothing: "‘{query}’ 검색 결과가 없습니다",
    nothingNote:
      "다른 말로 찾아보세요. HyperGO가 아직 바꾸지 못하는 부분이라면 제안할 수 있습니다.",
    everywhere: "모든 분류에서 찾기",
    suggest: "기능 제안",
    notes: {
      AI_KEY:
        "손전등, 카메라, XiaoAi 화면 인식, 앱 열기, 명령 실행 등을 지정할 수 있습니다. AI 키가 있는 휴대전화에서만 작동합니다",
      CC_LAYOUT:
        "카드를 끌어 옮기고 크기를 바꾸며, 여러 스위치를 카드 하나에 담을 수 있습니다. 모서리와 타일 모양도 조정되고 Mi Home 기기도 올려 둘 수 있습니다",
      FLYME:
        "mBack, 홈 화면 색인, 아래로 당겨 한 손 모드, 모서리 바로가기, 작은 창으로 열기, Flyme 작은 창, 모양과 동작, 역대 Flyme, 알림, 제어 센터, Alive 배경화면, Flyme 벨소리, Flyme 알림음, 시스템 앱 아이콘, 동전 던지기",
      ICON_VISIBILITY:
        "상태 표시줄과 제어 센터에 표시할 아이콘을 하나씩 고릅니다",
      FONT_WORKSHOP:
        "글꼴의 크기, 굵기, 위치를 조정해 상태 표시줄에 쓰거나 내보냅니다. TTF, OTF, TTC 지원",
      DUAL_ROW:
        "네 영역을 끌어서 배치합니다. 상태 표시줄 높이는 바뀌지 않습니다",
      FUSED_ICON:
        "배터리, Wi-Fi, 두 SIM의 신호를 아이콘 하나로 그립니다. 프리셋 6종이 있고 스타일을 코드로 공유할 수 있습니다",
      CLOCK:
        "날짜, 음력, 날씨, 배터리 정보, 카운트다운, 원하는 문구를 자유롭게 조합하고 각각 글꼴과 색을 지정합니다",
      MY_DEVICE: "배경, 글자, 카드를 바꿉니다. 템플릿 8종 포함",
    },
  },
  changelog: {
    title: "업데이트 기록",
    timeline: "버전 타임라인",
    more: "전체 설명 보기",
    less: "접기",
    download: "다운로드",
    downloadThis: "이 버전 다운로드",
    github: "GitHub에서 보기",
    onlyChinese: "전체 설명은 중국어로만 제공됩니다.",
  },
  download: {
    title: "다운로드",
    apk: "APK 다운로드",
    changes: "변경 사항",
    source:
      "파일은 GitHub에 있습니다. 열리지 않으면 <a>LSPosed 모듈 저장소</a>에서 같은 APK를 받을 수 있습니다.",
    needs: "먼저 휴대전화를 확인하세요",
    system: "시스템",
    systemNote: "Android 15 이상",
    processor: "프로세서",
    processorNote: "64비트 ARM",
    framework: "프레임워크",
    frameworkNote: "libxposed API 102를 지원하는 버전. 최신 버전 권장",
    steps: "설치는 세 단계",
    install: "설치하고 켜기",
    installNote:
      "APK를 받아 설치한 뒤 LSPosed 관리자에서 HyperGO를 켜고 추천 적용 범위를 선택합니다.",
    reboot: "휴대전화 재부팅",
    rebootNote:
      "HyperGO를 열어 홈에 ‘활성화됨’이 보이면 사용할 수 있습니다. 적용 범위가 부족하면 안내에 따라 추가하세요.",
    enable: "원하는 기능 켜기",
    enableNote:
      "화면 아래 안내에 따라 해당 앱이나 시스템 UI를 다시 시작합니다.",
    verify: "파일 확인",
    verifyNote: "다른 곳에서 받은 APK라면 변조되지 않았는지 먼저 확인하세요.",
    choose: "다운로드한 APK 선택",
    chooseNote:
      "여기로 끌어다 놓아도 됩니다. 브라우저 안에서만 계산하며 업로드하지 않습니다",
    checking: "확인 중",
    match: "일치합니다. 공식 {name}입니다",
    different: "일치하지 않습니다. 설치하지 마세요",
    differentNote:
      "{file} 파일은 공개된 어떤 버전과도 다릅니다. 다시 다운로드해 보세요",
    failed: "이 파일을 읽을 수 없습니다",
    failedNote: "다른 브라우저를 쓰거나 아래 SHA-256을 직접 비교하세요",
    copy: "SHA-256 복사",
    copied: "복사됨",
    warning: "먼저 백업하고 복구 방법을 확인하세요",
    warningNote:
      "HyperGO는 시스템 구성 요소를 수정하므로 시스템 UI가 종료되거나 기능이 이상해지거나 부팅되지 않을 수도 있습니다. Canary가 붙은 버전은 미리보기로, 업데이트는 잦지만 안정성을 보장하지 않습니다. 서명 검증 우회나 사기 방지 및 데이터 업로드 끄기는 보안을 낮추므로 신중히 생각하고 켜세요.",
  },
  help: {
    title: "문제가 생겼을 때",
    lead: "먼저 여기를 살펴보세요. 답이 없으면 실행 기록에서 내보낸 보고서를 첨부해 Issue를 등록해 주세요.",
    questions: "자주 묻는 질문",
    report: "문제 신고",
    reportNote:
      "HyperGO의 ‘정보 > 문제 신고’가 가장 편합니다. 기종과 버전이 자동으로 입력됩니다. GitHub에서 바로 등록해도 됩니다.",
    toGitHub: "GitHub에서 신고",
    notInstalled: "아직 설치하지 않았나요? <a>설치 방법</a>을 확인하세요.",
    effect: "기능을 켰는데 아무 변화가 없어요",
    effectAnswer: [
      "홈에 ‘활성화됨’이 표시되는지, 해당 앱이 적용 범위에 있고 다시 시작했는지 확인하세요. 시스템 프레임워크 기능은 재부팅해야 합니다.",
      "기종과 시스템 버전마다 내부 구조가 달라 일부 기능은 작동하지 않을 수 있습니다. ‘설정 > 실행 기록’에서 적용되지 않은 기능과 이유를 볼 수 있으며 루트는 필요 없습니다.",
    ],
    crash: "시스템 UI나 앱이 계속 종료돼요",
    crashAnswer: [
      "어떤 기능에서 오류가 세 번 연속 발생하면 HyperGO가 그 기능을 자동으로 끄고 시스템 원래 동작으로 돌립니다. 횟수는 설정에서 바꿀 수 있고, 꺼진 기능 수는 홈에 표시됩니다.",
      "시스템 UI, 앱 또는 시스템 전체가 계속 종료되면 HyperGO는 그 안에서 실행을 일시중지합니다. 재부팅해도 저절로 돌아오지 않으며 ‘실행 기록’에서 ‘다시 실행’을 눌러야 합니다.",
      "그래도 이상하면 마지막에 켠 기능을 끄거나 LSPosed 관리자에서 HyperGO를 끄고 재부팅하세요.",
    ],
    share: "내 설정을 다른 사람과 공유하려면",
    shareAnswer: [
      "기능 페이지 위쪽의 공유 버튼으로 그 페이지의 설정을 공유합니다. 여러 페이지를 한꺼번에 공유하려면 ‘설정 > 설정 공유’를 사용하세요. 코드로 복사하거나 QR 코드가 있는 이미지, 파일로 보낼 수 있습니다.",
      "받는 사람은 ‘설정 > 설정 가져오기’에서 코드를 붙여넣거나 이미지, 파일을 열고 바뀌는 내용을 확인한 뒤 가져옵니다. 위험한 설정과 개인적인 내용은 기본적으로 선택되지 않으며 글꼴과 이미지는 포함되지 않습니다.",
    ],
    restore: "새 휴대전화나 재설치 후 설정을 복원하려면",
    restoreAnswer: [
      "‘설정 > 전체 백업’에서 파일을 내보낸 뒤 새 휴대전화의 ‘설정 가져오기’로 여세요. 직접 입력한 문구가 들어 있으니 다른 사람에게 보내지 않는 것이 좋습니다.",
    ],
    network: "HyperGO는 인터넷에 연결하나요?",
    networkAnswer: [
      "HyperGO는 다음 경우에만, 그리고 GitHub에만 연결합니다.",
      "업데이트 확인: 하루에 한 번까지만 확인하며, 다운로드와 설치 여부는 직접 정합니다. ‘정보’ 페이지를 열면 스타 수도 확인합니다. 설정에서 업데이트 확인을 끄면 둘 다 하지 않습니다.",
      "공지: 최대 6시간에 한 번, 알려진 문제 등 HyperGO 관련 소식을 확인합니다. 설정에 별도의 스위치가 있으며, 바꾸지 않았다면 업데이트 확인을 끌 때 함께 꺼집니다.",
      "Flyme 페이지의 자료: 역대 Flyme의 벨소리와 아이콘은 모두 9.3 MB이며, 처음 들어갈 때 다운로드할지 묻습니다. 전화 벨소리(11.9 MB), 알림음과 제어 센터와 알림 아이콘(모두 2.4 MB), 일부 Alive 배경화면에도 자료가 필요하며, 직접 다운로드를 선택할 때만 받습니다. 파일은 모두 <a>HyperGO-Extras</a>에 있어 다른 기기에서 받아 가져올 수도 있습니다.",
    ],
    uninstall: "제거하기 전에 할 일이 있나요?",
    uninstallAnswer: [
      "시스템 앱 아이콘을 바꿨다면 먼저 ‘Flyme 기능 > 시스템 앱 아이콘’에서 ‘HyperOS 아이콘으로 되돌리기’를 누르세요. 아이콘은 시스템에 저장되므로 HyperGO를 지워도 남습니다. 다른 기능은 제거하고 다시 시작하면 더는 작동하지 않습니다.",
    ],
    canary: "Canary는 무슨 뜻인가요?",
    canaryAnswer: [
      "Canary가 붙은 버전은 미리보기입니다. 업데이트는 잦지만 안정성을 보장하지 않습니다. 버전마다 무엇을 시험했고 무엇을 아직 시험하지 않았는지 설명에 적혀 있습니다.",
    ],
    build: "직접 빌드하려면",
    buildAnswer:
      "JDK 17, Android SDK Platform 37, NDK 28.2.13676358, CMake 3.22.1이 필요합니다. 저장소에서 다음을 실행하세요:",
    buildCommand: "빌드 명령",
    buildNote:
      "직접 빌드한 버전은 공개된 버전과 서명이 달라 서로 덮어 설치할 수 없습니다.",
  },
  sponsor: {
    lead: "HyperGO는 무료 오픈 소스이며 모든 기능을 그대로 쓸 수 있습니다. 도움이 되었다면 자유롭게 제작자를 후원해 주세요.",
    code: "{name} 결제 코드",
    save: "코드 저장",
    phone:
      "컴퓨터에서는 바로 스캔하세요. 휴대전화에서는 이미지를 저장한 뒤 WeChat이나 Alipay의 스캔 화면에서 앨범의 이미지를 고르세요.",
    how: "후원 방법 보기",
  },
  notFound: {
    title: "페이지를 찾을 수 없습니다",
    lead: "주소가 잘못되었거나 페이지가 옮겨졌을 수 있습니다.",
    home: "홈으로 가기",
  },
  meta: {
    sponsor: "USDT, WeChat Pay, Alipay로 HyperGO 개발을 후원할 수 있습니다.",
    home: "HyperGO: HyperOS 4를 내 방식대로",
    homeDescription:
      "HyperOS 4용 LSPosed 모듈. 상태 표시줄, HyperIsland, 제스처, 시스템 앱을 바꾸고 모든 기능을 하나씩 켜고 끌 수 있습니다.",
    features:
      "HyperGO의 {categories}개 분류, {settings}개 설정을 이름으로 검색하세요.",
    changelog: "HyperGO 버전별 새 기능, 수정 사항, 다운로드.",
    download:
      "최신 HyperGO 다운로드. HyperOS 4, arm64-v8a, libxposed API 102를 지원하는 LSPosed가 필요합니다.",
    help: "HyperGO 자주 묻는 질문: 기능이 적용되지 않을 때, 앱이 종료될 때, 설정 공유와 복원, 인터넷 연결, 문제 신고 방법.",
  },
}
