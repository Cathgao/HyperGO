import type { Messages } from "./zh"

export const en: Messages = {
  skip: "Skip to content",
  nav: {
    label: "Main navigation",
    home: "Home",
    features: "Features",
    changelog: "Changelog",
    help: "Help",
    download: "Download",
    sponsor: "Support",
    open: "Open menu",
    close: "Close menu",
    toHome: "HyperGO home",
  },
  theme: {
    toggle: "Switch between dark and light",
    light: "Light",
    dark: "Dark",
  },
  language: { choose: "Choose a language", dismiss: "No thanks" },
  battery: "Back to top, {level}% of this page left",
  progressDone: "Done",
  hero: {
    title: "HyperOS 4,\nyour way",
    lead: "HyperGO is an LSPosed module that changes the status bar, HyperIsland, home screen gestures and system apps. Every feature has its own switch.",
    download: "Download {name}",
    features: "See features",
    onNote: "Turn it off to see this site without HyperGO",
    offNote: "No feature has any effect. Your settings are kept",
  },
  fusion: {
    title: "Four icons, drawn as one",
    lead: "Battery, Wi-Fi and the signal of both SIMs become one combined icon, right where the battery was.",
    styles: "Style of the combined icon",
    pick: "Pick one, and the icon in the corner of this page changes too",
    usual: "Normal",
  },
  dual: {
    title: "Two rows, same height",
    lead: "The icons live in four zones that you arrange by dragging. Try it here, or tap an item and choose where it goes.",
    preview: "Live preview of the two-row status bar",
    moveTo: "Move {item} to",
    chip: "{item}, {zone}",
    moved: "{item} moved to: {zone}",
    changed: "Changed to “{name}”",
  },
  island: {
    title: "HyperIsland,\nalways there",
    lead: "The navigation at the top of this page is a HyperIsland. Change these settings and watch it react.",
    leadPaused:
      "HyperGO is paused, so the island at the top is gone too. Turn the switch at the start of the page back on to try these settings.",
    simulate: "Try a download",
    downloading: "Downloading",
    play: "Try playing music",
    stop: "Stop the music",
  },
  small: {
    title: "Out of reach?\nPull the screen down",
    lead: "With the one-handed small screen, a swipe down on the gesture bar shrinks everything into the bottom left or right corner. Tap next to it to go back. This page can do it too.",
    left: "To the left",
    right: "To the right",
    restore: "Tap here to go back",
  },
  screens: {
    title: "See it as you change it",
    lead: "Settings pages have a live preview, so there is no need to go back to the home screen to check.\nThe app speaks 7 languages.",
    previous: "Previous",
    next: "Next",
    label: "Screenshots of the app",
    alt: "The page “{page}” in HyperGO",
    home: "The module status, pinned features and recently used pages",
    features: "Sorted by category, with the number of features in use",
    fused: "Change the shape, the stroke and what goes where",
    dual: "Hold to drag, tap to edit, with a live preview on top",
    device: "Eight templates, or save your own",
    small: "Position, scale and background",
    look: "Three styles: glass, classic and Material 3, with a choice of lights",
    ages: "Every Flyme",
    topic: "mBack, side index and corner windows, all at once if you like",
    age: "From Flyme 1 to Flyme AIOS 2, each with its own opening",
    try: "Try what each generation was known for, with its own ringtone",
    alive:
      "The picture changes as you lock and unlock, and you can make your own",
  },
  more: {
    title: "{count}+ more things to change",
    lead: "{categories} categories on {pages} pages. Features that affect the system are off by default, so you only turn on what you need.",
  },
  guard: {
    title: "Three errors, and it steps back",
    lead: "Phones and system versions differ on the inside, so a feature may fail now and then. HyperGO makes sure the phone keeps working first.",
    first: "First error",
    firstNote: "Noted in the run record, along with the reason",
    second: "Second error",
    secondNote: "Only errors in a row count. One success starts over",
    third: "Third error",
    thirdNote:
      "The feature is turned off and the system behaves as it did before",
    pause: "Repeated crashes pause everything",
    pauseNote:
      "If System UI or an app keeps crashing, HyperGO stops running in it. A reboot does not bring it back on its own. That is up to you.",
    record: "The run record needs no root",
    recordNote:
      "It lists which features did not take effect, and why. Export a report file from there when you report a problem.",
    open: "Open source",
    openNote:
      "HyperGO is released under the GPL-3.0 license, and <a>all of its code is on GitHub</a>. You can turn off the update check, which also stops it from looking up the star count.",
  },
  closing: {
    title: "Install it, then turn things on one by one",
    lead: "Start with a few features and add more once everything runs well.",
  },
  released: "Released {date}, {size}",
  releasedOnly: "Released {date}",
  footer: {
    note: "A third-party open source project, not affiliated with Xiaomi or Meizu. HyperOS is a trademark of Xiaomi, Flyme is a trademark of Meizu. Back up your phone first and make sure you know how to restore it.",
    pages: "Pages",
    links: "Project links",
    repo: "GitHub repository",
    modules: "LSPosed module repository",
    issues: "Report a problem",
    license: "GPL-3.0 license",
  },
  features: {
    title: "All features",
    search: "Search features",
    placeholder: "Try “ads”, “floating” or “5G”",
    clear: "Clear",
    found: "Settings found: {count}",
    total: "{count} settings, as of {release}",
    all: "All",
    categories: "Categories",
    items: "{count}",
    group: "{group}: {title}",
    restart: "Restart after a change: {apps}",
    nothing: "Nothing found for “{query}”",
    nothingNote:
      "Try other words. If HyperGO cannot change this yet, you can suggest it.",
    everywhere: "Search all categories",
    suggest: "Suggest a feature",
    notes: {
      AI_KEY:
        "Assign it the flashlight, the camera, XiaoAi screen recognition, an app or a command. Only works on phones that have an AI key",
      CC_LAYOUT:
        "Drag and resize the cards, put several switches into one card, change the corners and the shape of the tiles, and add Mi Home devices",
      FLYME:
        "mBack, Home screen index, Pull down for reachability, Corner shortcuts, Open in a light window, Flyme windows, Appearance and motion, Every Flyme, Notifications, Control center, Alive wallpapers, Flyme ringtones, Flyme notification sounds, System app icons, Flip a coin",
      ICON_VISIBILITY:
        "Choose which icons appear in the status bar and in Control Center, one by one",
      FONT_WORKSHOP:
        "Adjust the size, weight and position of a font, then use it in the status bar or export it. Supports TTF, OTF and TTC",
      DUAL_ROW:
        "Four zones that you arrange by dragging. The status bar keeps its height",
      FUSED_ICON:
        "Battery, Wi-Fi and both SIM signals in one icon, with six presets and styles that can be shared as a code",
      CLOCK:
        "Combine the date, lunar date, weather, battery data, countdowns and your own text, each with its own font and color",
      MY_DEVICE:
        "Change the background, text and cards. Comes with eight templates",
    },
  },
  changelog: {
    title: "Changelog",
    timeline: "Version timeline",
    more: "Show full notes",
    less: "Hide",
    download: "Download",
    downloadThis: "Download this version",
    github: "View on GitHub",
    onlyChinese: "The full notes are only available in Chinese.",
  },
  download: {
    title: "Download",
    apk: "Download APK",
    changes: "What’s new",
    source:
      "The file is hosted on GitHub. If you cannot reach it, get the same APK from the <a>LSPosed module repository</a>.",
    needs: "Check your phone first",
    system: "System",
    systemNote: "Android 15 or later",
    processor: "Processor",
    processorNote: "64-bit ARM",
    framework: "Framework",
    frameworkNote: "With libxposed API 102. The latest version is best",
    steps: "Three steps to install",
    install: "Install and enable",
    installNote:
      "Download and install the APK, enable HyperGO in the LSPosed manager and select the recommended scopes.",
    reboot: "Reboot the phone",
    rebootNote:
      "Open HyperGO. Once the home page says “Active”, it is ready. If scopes are missing, it tells you how to add them.",
    enable: "Turn on what you want",
    enableNote:
      "Then follow the hint at the bottom to restart the app or System UI.",
    verify: "Check the file",
    verifyNote:
      "If you got the APK somewhere else, make sure nobody changed it.",
    choose: "Choose the downloaded APK",
    chooseNote:
      "Or drop it here. It is checked in your browser and never uploaded",
    checking: "Checking",
    match: "It matches the official {name}",
    different: "No match. Please do not install it",
    differentNote:
      "{file} differs from every published version. Download it again and retry",
    failed: "This file cannot be read",
    failedNote: "Try another browser, or compare the SHA-256 below yourself",
    copy: "Copy SHA-256",
    copied: "Copied",
    warning: "Back up first, and make sure you know how to restore your phone",
    warningNote:
      "HyperGO changes parts of the system. System UI may crash, features may misbehave, and the phone may even fail to boot. Versions named Canary are previews: updated often, but not guaranteed to be stable. Bypassing signature checks or turning off anti-fraud and data uploads makes the phone less secure, so think it through first.",
  },
  help: {
    title: "When something goes wrong",
    lead: "Have a look here first. If there is no answer, open an issue and attach the report file exported from the run record.",
    questions: "Frequently asked questions",
    report: "Report a problem",
    reportNote:
      "It is easiest from inside HyperGO: “About > Report a problem” fills in your phone and version. You can also go to GitHub directly.",
    toGitHub: "Report on GitHub",
    notInstalled: "Not installed yet? See the <a>installation steps</a>.",
    effect: "I turned on a feature and nothing changed",
    effectAnswer: [
      "Check that the home page says “Active”, that the app is among the scopes and that it was restarted. Features of the system framework need a reboot.",
      "Phones and system versions differ on the inside, so some features may not work on yours. “Settings > Run record” lists those that did not take effect and why. No root needed.",
    ],
    crash: "System UI or an app keeps crashing",
    crashAnswer: [
      "After three errors in a row, HyperGO turns a feature off and the system behaves as before. You can change that number in the settings, and the home page shows how many features were turned off.",
      "If System UI, an app or the whole system crashes again and again, HyperGO stops running in it, even after a reboot, until you tap “Let it run again” in the run record.",
      "If things are still not right, turn off the last feature you enabled, or disable HyperGO in the LSPosed manager and reboot.",
    ],
    share: "How do I share my settings?",
    shareAnswer: [
      "Tap the share button at the top of a feature page to share that page. To share several at once, use “Settings > Share settings”. You can copy a code, or send a picture with a QR code or a file.",
      "The other person pastes the code or opens the picture or file in “Settings > Import settings” and reviews each change before importing. Risky settings and personal content are not selected by default, and fonts and images are never included.",
    ],
    restore: "How do I restore my settings on a new phone?",
    restoreAnswer: [
      "Export a file in “Settings > Full backup” and open it with “Import settings” on the new phone. The backup contains text you entered, so it is better not to send it to others.",
    ],
    network: "Does HyperGO go online?",
    networkAnswer: [
      "HyperGO goes online only in these cases, and only to GitHub.",
      "Updates: checked at most once a day. You decide whether to download and install. Opening the “About” page also looks up the number of stars. Turn off update checks in the settings to stop both.",
      "Announcements: checked at most every 6 hours, for known problems and other news about HyperGO. They have their own switch in the settings. Until you change it, turning off update checks stops them too.",
      "Files for the Flyme pages: the ringtones and icons of every Flyme are 9.3 MB, and the first visit asks before it downloads them. Ringtones for calls (11.9 MB), the notification sounds, the control center and the notification icons (2.4 MB together) and some Alive wallpapers need files too, which are only downloaded when you ask for them. Everything is in <a>HyperGO-Extras</a>, so you can also download it on another device and import the file.",
    ],
    uninstall: "What should I do before uninstalling?",
    uninstallAnswer: [
      "If you changed the system app icons, tap “Restore HyperOS icons” in “Flyme features > System app icons” first. The icons are kept in the system and do not go away with HyperGO. All other features stop working once you uninstall and restart.",
    ],
    canary: "What does Canary mean?",
    canaryAnswer: [
      "Versions named Canary are previews: updated often, but not guaranteed to be stable. The notes of each version say what has been tested and what has not.",
    ],
    build: "How do I build it myself?",
    buildAnswer:
      "You need JDK 17, Android SDK Platform 37, NDK 28.2.13676358 and CMake 3.22.1. Then run this in the repository:",
    buildCommand: "Build command",
    buildNote:
      "Your own builds are signed differently from the published ones, so neither can be installed over the other.",
  },
  sponsor: {
    lead: "HyperGO is free and open source, and every feature works without paying. If it helps you, you are welcome to support its author.",
    code: "{name} payment code",
    save: "Save the code",
    phone:
      "On a computer, just scan a code. On a phone, save the picture first, then pick it from the album in the scanner of WeChat or Alipay.",
    how: "Ways to support",
  },
  notFound: {
    title: "This page is not here",
    lead: "The address may be wrong, or the page has moved.",
    home: "Go to the home page",
  },
  meta: {
    sponsor:
      "Support the development of HyperGO with USDT, WeChat Pay or Alipay.",
    home: "HyperGO: customize and enhance HyperOS 4",
    homeDescription:
      "An LSPosed module for HyperOS 4 that changes the status bar, HyperIsland, gestures and system apps. Every feature has its own switch.",
    features:
      "{settings} settings in {categories} categories of HyperGO, searchable by name.",
    changelog:
      "New features, fixes and downloads for every version of HyperGO.",
    download:
      "Download the latest HyperGO. Requires HyperOS 4, arm64-v8a and LSPosed with libxposed API 102.",
    help: "Answers about HyperGO: features without effect, crashes, sharing and restoring settings, network use and how to report a problem.",
  },
}
