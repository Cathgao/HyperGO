import type { Messages } from "./zh"

export const de: Messages = {
  skip: "Zum Inhalt springen",
  nav: {
    label: "Hauptnavigation",
    home: "Start",
    features: "Funktionen",
    changelog: "Neues",
    help: "Hilfe",
    download: "Download",
    sponsor: "Unterstützen",
    open: "Menü öffnen",
    close: "Menü schließen",
    toHome: "HyperGO-Startseite",
  },
  theme: {
    toggle: "Zwischen dunkel und hell wechseln",
    light: "Hell",
    dark: "Dunkel",
  },
  language: { choose: "Sprache wählen", dismiss: "Nein danke" },
  battery: "Nach oben, noch {level} % dieser Seite übrig",
  progressDone: "Fertig",
  hero: {
    title: "HyperOS 4,\nauf deine Art",
    lead: "HyperGO ist ein LSPosed-Modul, das Statusleiste, HyperIsland, Gesten und System-Apps verändert. Jede Funktion hat ihren eigenen Schalter.",
    download: "{name} laden",
    features: "Funktionen ansehen",
    onNote: "Schalte es aus und sieh dir diese Seite ohne HyperGO an",
    offNote: "Keine Funktion wirkt. Deine Einstellungen bleiben erhalten",
  },
  fusion: {
    title: "Vier Symbole werden eins",
    lead: "Akku, Wi-Fi und das Signal beider SIMs werden zu einem kombinierten Symbol, genau dort, wo der Akku war.",
    styles: "Stil des kombinierten Symbols",
    pick: "Such dir eins aus, das Symbol oben in der Ecke wechselt mit",
    usual: "Normal",
  },
  dual: {
    title: "Zwei Zeilen, gleiche Höhe",
    lead: "Die Symbole liegen in vier Bereichen, die du durch Ziehen anordnest. Probier es hier aus oder tippe ein Element an und wähle den Platz.",
    preview: "Live-Vorschau der zweizeiligen Statusleiste",
    moveTo: "{item} verschieben nach",
    chip: "{item}, {zone}",
    moved: "{item} verschoben: {zone}",
    changed: "Geändert zu „{name}“",
  },
  island: {
    title: "HyperIsland,\nimmer da",
    lead: "Die Navigation oben auf dieser Seite ist eine HyperIsland. Ändere diese Einstellungen und schau, was passiert.",
    leadPaused:
      "HyperGO ist pausiert, deshalb ist auch die HyperIsland oben weg. Schalte es am Anfang der Seite wieder ein, um die Einstellungen auszuprobieren.",
    simulate: "Download testen",
    downloading: "Wird geladen",
    play: "Musikwiedergabe testen",
    stop: "Wiedergabe beenden",
  },
  small: {
    title: "Zu weit oben?\nZieh den Bildschirm runter",
    lead: "Mit dem kleinen Bildschirm für eine Hand schrumpft alles in die Ecke unten links oder rechts, wenn du auf der Gestenleiste nach unten wischst. Tippe daneben, um zurückzukehren. Diese Seite kann das auch.",
    left: "Nach unten links",
    right: "Nach unten rechts",
    restore: "Hier tippen, um zurückzukehren",
  },
  screens: {
    title: "Ändern und gleich sehen",
    lead: "Die Einstellungsseiten haben eine Live-Vorschau, du musst also nicht zum Startbildschirm zurück.\nDie App spricht 7 Sprachen.",
    previous: "Zurück",
    next: "Weiter",
    label: "Screenshots der App",
    alt: "Die Seite „{page}“ in HyperGO",
    home: "Modulstatus, angeheftete Funktionen und zuletzt genutzte Seiten",
    features: "Nach Kategorien sortiert, mit der Zahl der aktiven Funktionen",
    fused: "Form, Strichstärke und Inhalt jeder Position lassen sich ändern",
    dual: "Halten zum Verschieben, tippen zum Bearbeiten, darüber die Live-Vorschau",
    device: "Acht Vorlagen, oder speichere deine eigene",
    small: "Position, Größe und Hintergrund",
    look: "Drei Stile: Glas, klassisch und Material 3, dazu verschiedene Lichter",
    ages: "Alle Flyme",
    topic: "mBack, Seitenindex und Eckfenster, auf Wunsch alles auf einmal",
    age: "Von Flyme 1 bis Flyme AIOS 2, jede Generation mit eigenem Auftakt",
    try: "Die Besonderheiten jeder Generation selbst ausprobieren, mit dem passenden Klingelton",
    alive:
      "Das Bild verändert sich beim Sperren und Entsperren, auch in deinem eigenen Entwurf",
  },
  more: {
    title: "Noch über {count} Einstellungen",
    lead: "{categories} Kategorien auf {pages} Seiten. Funktionen, die ins System eingreifen, sind anfangs aus. Du schaltest nur ein, was du brauchst.",
  },
  guard: {
    title: "Nach drei Fehlern ist Schluss",
    lead: "Geräte und Systemversionen sind intern verschieden, deshalb versagt manchmal eine Funktion. HyperGO sorgt zuerst dafür, dass dein Handy benutzbar bleibt.",
    first: "Erster Fehler",
    firstNote: "Steht mit dem Grund im Laufprotokoll",
    second: "Zweiter Fehler",
    secondNote:
      "Nur Fehler in Folge zählen. Klappt es einmal, beginnt die Zählung neu",
    third: "Dritter Fehler",
    thirdNote:
      "Die Funktion wird ausgeschaltet, das System verhält sich wie vorher",
    pause: "Bei wiederholten Abstürzen pausiert alles",
    pauseNote:
      "Stürzt die Systemoberfläche oder eine App immer wieder ab, läuft HyperGO dort nicht mehr. Auch ein Neustart ändert das nicht von selbst. Das entscheidest du.",
    record: "Das Laufprotokoll braucht kein Root",
    recordNote:
      "Es zeigt, welche Funktionen nicht gewirkt haben und warum. Wenn du ein Problem meldest, kannst du dort einen Bericht exportieren.",
    open: "Quelloffen",
    openNote:
      "HyperGO steht unter der GPL-3.0-Lizenz, <a>der gesamte Code liegt auf GitHub</a>. Die Suche nach Updates lässt sich abschalten, dann wird auch die Zahl der Sterne nicht mehr abgefragt.",
  },
  closing: {
    title: "Installieren, dann eins nach dem anderen",
    lead: "Fang mit wenigen Funktionen an und nimm weitere dazu, sobald alles stabil läuft.",
  },
  released: "Veröffentlicht am {date}, {size}",
  releasedOnly: "Veröffentlicht am {date}",
  footer: {
    note: "Ein quelloffenes Projekt von Dritten, ohne Verbindung zu Xiaomi oder Meizu. HyperOS ist eine Marke von Xiaomi, Flyme ist eine Marke von Meizu. Mach vorher ein Backup und stell sicher, dass du dein Handy wiederherstellen kannst.",
    pages: "Seiten",
    links: "Links zum Projekt",
    repo: "GitHub-Repository",
    modules: "LSPosed-Modulverzeichnis",
    issues: "Problem melden",
    license: "GPL-3.0-Lizenz",
  },
  features: {
    title: "Alle Funktionen",
    search: "Funktionen durchsuchen",
    placeholder: "Zum Beispiel: Werbung, Fenster, 5G",
    clear: "Leeren",
    found: "Gefundene Einstellungen: {count}",
    total: "{count} Einstellungen, Stand {release}",
    all: "Alle",
    categories: "Kategorien",
    items: "{count}",
    group: "{group}: {title}",
    restart: "Nach Änderungen neu starten: {apps}",
    nothing: "Nichts gefunden für „{query}“",
    nothingNote:
      "Versuch es mit anderen Wörtern. Wenn HyperGO das noch nicht ändern kann, schlag es vor.",
    everywhere: "In allen Kategorien suchen",
    suggest: "Funktion vorschlagen",
    notes: {
      AI_KEY:
        "Belege sie mit Taschenlampe, Kamera, XiaoAi-Bildschirmerkennung, einer App oder einem Befehl. Nur auf Handys mit KI-Taste",
      CC_LAYOUT:
        "Karten verschieben und in der Größe ändern, mehrere Schalter in eine Karte legen, Ecken und Form der Kacheln anpassen und Geräte aus Mi Home hinzufügen",
      FLYME:
        "mBack, Startbildschirm-Index, Einhandansicht, Eckmenü, Im kleinen Fenster öffnen, Flyme-Fenster, Design und Bewegung, Alle Flyme, Benachrichtigungen, Kontrollzentrum, Alive-Hintergründe, Flyme-Klingeltöne, Benachrichtigungstöne von Flyme, Symbole der System-Apps, Münzwurf",
      ICON_VISIBILITY:
        "Lege einzeln fest, welche Symbole in der Statusleiste und im Kontrollzentrum erscheinen",
      FONT_WORKSHOP:
        "Passe Größe, Stärke und Position einer Schrift an und nutze sie in der Statusleiste oder exportiere sie. Unterstützt TTF, OTF und TTC",
      DUAL_ROW:
        "Vier Bereiche, die du durch Ziehen anordnest. Die Statusleiste bleibt gleich hoch",
      FUSED_ICON:
        "Akku, Wi-Fi und beide SIM-Signale in einem Symbol, mit sechs Vorlagen und Stilen, die du als Code teilen kannst",
      CLOCK:
        "Kombiniere Datum, Mondkalender, Wetter, Akkudaten, Countdowns und eigenen Text, jeweils mit eigener Schrift und Farbe",
      MY_DEVICE:
        "Ändere Hintergrund, Text und Karten. Acht Vorlagen sind dabei",
    },
  },
  changelog: {
    title: "Neuerungen",
    timeline: "Zeitleiste der Versionen",
    more: "Alle Hinweise anzeigen",
    less: "Ausblenden",
    download: "Download",
    downloadThis: "Diese Version laden",
    github: "Auf GitHub ansehen",
    onlyChinese: "Die ausführlichen Hinweise gibt es nur auf Chinesisch.",
  },
  download: {
    title: "Download",
    apk: "APK laden",
    changes: "Was ist neu?",
    source:
      "Die Datei liegt auf GitHub. Falls das nicht erreichbar ist, bekommst du dieselbe APK im <a>LSPosed-Modulverzeichnis</a>.",
    needs: "Prüfe zuerst dein Handy",
    system: "System",
    systemNote: "Android 15 oder neuer",
    processor: "Prozessor",
    processorNote: "64-Bit-ARM",
    framework: "Framework",
    frameworkNote: "Mit libxposed API 102, am besten die neueste Version",
    steps: "In drei Schritten installiert",
    install: "Installieren und aktivieren",
    installNote:
      "Lade und installiere die APK, aktiviere HyperGO im LSPosed-Manager und wähle die empfohlenen Geltungsbereiche aus.",
    reboot: "Gerät neu starten",
    rebootNote:
      "Öffne HyperGO. Steht auf der Startseite „Aktiv“, kann es losgehen. Fehlen Geltungsbereiche, folge dem Hinweis.",
    enable: "Gewünschte Funktionen einschalten",
    enableNote:
      "Folge dann dem Hinweis unten, um die App oder die Systemoberfläche neu zu starten.",
    verify: "Datei prüfen",
    verifyNote:
      "Hast du die APK von woanders, prüfe zuerst, ob sie unverändert ist.",
    choose: "Geladene APK auswählen",
    chooseNote:
      "Oder zieh sie hierher. Geprüft wird nur in deinem Browser, nichts wird hochgeladen",
    checking: "Wird geprüft",
    match: "Stimmt überein: offizielle Version {name}",
    different: "Keine Übereinstimmung. Bitte nicht installieren",
    differentNote:
      "{file} unterscheidet sich von allen veröffentlichten Versionen. Lade die Datei noch einmal herunter",
    failed: "Diese Datei lässt sich nicht lesen",
    failedNote:
      "Nimm einen anderen Browser oder vergleiche den SHA-256 unten selbst",
    copy: "SHA-256 kopieren",
    copied: "Kopiert",
    warning:
      "Mach vorher ein Backup und stell sicher, dass du dein Handy wiederherstellen kannst",
    warningNote:
      "HyperGO verändert Teile des Systems. Die Systemoberfläche kann abstürzen, Funktionen können ausfallen, und im schlimmsten Fall startet das Handy nicht mehr. Versionen mit dem Namen Canary sind Vorschauen: Sie erscheinen häufig, sind aber nicht garantiert stabil. Das Umgehen der Signaturprüfung oder das Abschalten von Betrugsschutz und Datenübertragung macht das Gerät weniger sicher. Überleg es dir vorher gut.",
  },
  help: {
    title: "Wenn etwas nicht klappt",
    lead: "Schau zuerst hier nach. Findest du keine Antwort, eröffne ein Issue und häng den Bericht aus dem Laufprotokoll an.",
    questions: "Häufige Fragen",
    report: "Problem melden",
    reportNote:
      "Am einfachsten geht es in HyperGO unter „Info > Problem melden“, dort werden Gerät und Version automatisch eingetragen. Du kannst es auch direkt auf GitHub melden.",
    toGitHub: "Auf GitHub melden",
    notInstalled:
      "Noch nicht installiert? Hier sind die <a>Installationsschritte</a>.",
    effect: "Ich habe eine Funktion eingeschaltet, aber nichts ändert sich",
    effectAnswer: [
      "Prüfe, ob auf der Startseite „Aktiv“ steht, ob die App zu den Geltungsbereichen gehört und ob sie neu gestartet wurde. Funktionen des System-Frameworks brauchen einen Neustart des Geräts.",
      "Geräte und Systemversionen sind intern verschieden, deshalb wirken manche Funktionen vielleicht nicht. „Einstellungen > Laufprotokoll“ zeigt, welche das sind und warum. Root ist dafür nicht nötig.",
    ],
    crash: "Die Systemoberfläche oder eine App stürzt immer wieder ab",
    crashAnswer: [
      "Nach drei Fehlern in Folge schaltet HyperGO eine Funktion aus und das System verhält sich wie vorher. Die Zahl lässt sich in den Einstellungen ändern. Auf der Startseite steht, wie viele Funktionen ausgeschaltet wurden.",
      "Stürzen Systemoberfläche, eine App oder das ganze System wiederholt ab, pausiert HyperGO dort, auch nach einem Neustart, bis du im Laufprotokoll auf „Wieder zulassen“ tippst.",
      "Wenn es dann immer noch nicht stimmt, schalte die zuletzt aktivierte Funktion aus oder deaktiviere HyperGO im LSPosed-Manager und starte neu.",
    ],
    share: "Wie teile ich meine Einstellungen?",
    shareAnswer: [
      "Tippe oben auf einer Funktionsseite auf Teilen, um diese Seite zu teilen. Mehrere Seiten auf einmal teilst du unter „Einstellungen > Einstellungen teilen“: als Code, als Bild mit QR-Code oder als Datei.",
      "Die andere Person fügt unter „Einstellungen > Einstellungen importieren“ den Code ein oder öffnet Bild oder Datei und prüft vor dem Import jede Änderung. Riskante Einstellungen und persönliche Inhalte sind nicht vorausgewählt, Schriften und Bilder sind nie enthalten.",
    ],
    restore:
      "Wie stelle ich meine Einstellungen auf einem neuen Handy wieder her?",
    restoreAnswer: [
      "Exportiere unter „Einstellungen > Vollständiges Backup“ eine Datei und öffne sie auf dem neuen Handy mit „Einstellungen importieren“. Sie enthält Text, den du eingegeben hast, gib sie also besser nicht weiter.",
    ],
    network: "Geht HyperGO ins Internet?",
    networkAnswer: [
      "HyperGO geht nur in diesen Fällen online, und nur zu GitHub.",
      "Updates: höchstens eine Prüfung am Tag. Ob heruntergeladen und installiert wird, entscheidest du. Beim Öffnen der Seite „Info“ wird auch die Zahl der Sterne abgefragt. Schaltest du die Update-Prüfung in den Einstellungen aus, entfällt beides.",
      "Mitteilungen: höchstens alle 6 Stunden eine Abfrage nach bekannten Problemen und Neuem zu HyperGO. Dafür gibt es einen eigenen Schalter in den Einstellungen. Solange du ihn nicht änderst, endet mit der Update-Prüfung auch diese Abfrage.",
      "Dateien für die Flyme-Seiten: Klingeltöne und Symbole aller Flyme-Generationen sind zusammen 9,3 MB groß. Beim ersten Besuch wirst du gefragt, bevor sie geladen werden. Auch die Klingeltöne für Anrufe (11,9 MB), die Benachrichtigungstöne, das Kontrollzentrum und die Benachrichtigungssymbole (zusammen 2,4 MB) und einige Alive-Hintergründe brauchen Dateien, die nur geladen werden, wenn du es willst. Alles liegt in <a>HyperGO-Extras</a>, du kannst es also auch auf einem anderen Gerät laden und die Datei importieren.",
    ],
    uninstall: "Was sollte ich vor der Deinstallation tun?",
    uninstallAnswer: [
      "Wenn du die Symbole der System-Apps geändert hast, tippe zuerst unter „Flyme-Funktionen > Symbole der System-Apps“ auf „HyperOS-Symbole wiederherstellen“. Die Symbole liegen im System und verschwinden nicht mit HyperGO. Alle anderen Funktionen wirken nach Deinstallation und Neustart nicht mehr.",
    ],
    canary: "Was bedeutet Canary?",
    canaryAnswer: [
      "Versionen mit dem Namen Canary sind Vorschauen: Sie erscheinen häufig, sind aber nicht garantiert stabil. In den Hinweisen jeder Version steht, was getestet wurde und was noch nicht.",
    ],
    build: "Wie baue ich HyperGO selbst?",
    buildAnswer:
      "Du brauchst JDK 17, Android SDK Platform 37, NDK 28.2.13676358 und CMake 3.22.1. Führe dann im Repository aus:",
    buildCommand: "Build-Befehl",
    buildNote:
      "Selbst gebaute Versionen sind anders signiert als die veröffentlichten und lassen sich nicht darüber installieren.",
  },
  sponsor: {
    lead: "HyperGO ist kostenlos und quelloffen, alle Funktionen stehen dir ohne Bezahlung offen. Wenn es dir hilft, kannst du den Autor freiwillig unterstützen.",
    code: "Zahlungscode für {name}",
    save: "Code speichern",
    phone:
      "Am Computer scannst du den Code direkt. Auf dem Handy speicherst du zuerst das Bild und wählst es dann im Scanner von WeChat oder Alipay aus dem Album aus.",
    how: "So kannst du helfen",
  },
  notFound: {
    title: "Diese Seite gibt es nicht",
    lead: "Vielleicht ist die Adresse falsch oder die Seite wurde verschoben.",
    home: "Zur Startseite",
  },
  meta: {
    sponsor:
      "Unterstütze die Entwicklung von HyperGO mit USDT, WeChat Pay oder Alipay.",
    home: "HyperGO: HyperOS 4 anpassen und erweitern",
    homeDescription:
      "Ein LSPosed-Modul für HyperOS 4, das Statusleiste, HyperIsland, Gesten und System-Apps verändert. Jede Funktion hat ihren eigenen Schalter.",
    features:
      "{settings} Einstellungen in {categories} Kategorien von HyperGO, nach Namen durchsuchbar.",
    changelog:
      "Neue Funktionen, Korrekturen und Downloads zu jeder Version von HyperGO.",
    download:
      "Lade das neueste HyperGO. Benötigt HyperOS 4, arm64-v8a und LSPosed mit libxposed API 102.",
    help: "Antworten zu HyperGO: Funktionen ohne Wirkung, Abstürze, Einstellungen teilen und wiederherstellen, Internetnutzung und Probleme melden.",
  },
}
