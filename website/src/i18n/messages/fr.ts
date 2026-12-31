import type { Messages } from "./zh"

// With the narrow spaces French sets before ; : ! ? and inside « ».
export const fr: Messages = {
  skip: "Aller au contenu",
  nav: {
    label: "Navigation principale",
    home: "Accueil",
    features: "Fonctions",
    changelog: "Nouveautés",
    help: "Aide",
    download: "Télécharger",
    sponsor: "Soutenir",
    open: "Ouvrir le menu",
    close: "Fermer le menu",
    toHome: "Accueil de HyperGO",
  },
  theme: {
    toggle: "Passer du sombre au clair",
    light: "Clair",
    dark: "Sombre",
  },
  language: { choose: "Choisir la langue", dismiss: "Non merci" },
  battery: "Revenir en haut, il reste {level} % de cette page",
  progressDone: "Terminé",
  hero: {
    title: "HyperOS 4,\nà votre façon",
    lead: "HyperGO est un module LSPosed qui modifie la barre d’état, HyperIsland, les gestes et les applis système. Chaque fonction a son propre interrupteur.",
    download: "Télécharger {name}",
    features: "Voir les fonctions",
    onNote: "Désactivez-le pour voir ce site sans HyperGO",
    offNote: "Aucune fonction n’est active. Vos réglages sont conservés",
  },
  fusion: {
    title: "Quatre icônes n’en font qu’une",
    lead: "La batterie, le Wi-Fi et le signal des deux SIM forment une seule icône combinée, à la place de la batterie.",
    styles: "Style de l’icône combinée",
    pick: "Choisissez-en une : l’icône dans le coin de cette page change aussi",
    usual: "Normal",
  },
  dual: {
    title: "Deux lignes, même hauteur",
    lead: "Les icônes occupent quatre zones à organiser par glisser-déposer. Essayez ici, ou touchez un élément pour choisir sa place.",
    preview: "Aperçu en direct de la barre d’état sur deux lignes",
    moveTo: "Déplacer {item} vers",
    chip: "{item}, {zone}",
    moved: "{item} déplacé : {zone}",
    changed: "Disposition choisie : « {name} »",
  },
  island: {
    title: "HyperIsland,\ntoujours là",
    lead: "La navigation en haut de cette page est une HyperIsland. Modifiez ces réglages et regardez-la réagir.",
    leadPaused:
      "HyperGO est en pause, et la HyperIsland du haut a disparu elle aussi. Réactivez-le au début de la page pour essayer ces réglages.",
    simulate: "Simuler",
    downloading: "En cours",
    play: "Simuler une lecture de musique",
    stop: "Arrêter la lecture",
  },
  small: {
    title: "Trop haut pour le pouce ?\nAbaissez l’écran",
    lead: "Avec le petit écran à une main, un balayage vers le bas sur la barre de gestes réduit tout l’écran dans le coin inférieur gauche ou droit. Touchez à côté pour revenir. Cette page sait le faire aussi.",
    left: "En bas à gauche",
    right: "En bas à droite",
    restore: "Touchez ici pour revenir",
  },
  screens: {
    title: "Modifiez, vous voyez déjà",
    lead: "Les pages de réglages ont un aperçu en direct, inutile de revenir à l’écran d’accueil pour vérifier.\nL’appli parle 7 langues.",
    previous: "Précédent",
    next: "Suivant",
    label: "Captures d’écran de l’appli",
    alt: "La page « {page} » dans HyperGO",
    home: "L’état du module, les fonctions épinglées et les pages récentes",
    features: "Classées par catégorie, avec le nombre de fonctions actives",
    fused:
      "La forme, l’épaisseur du trait et le contenu de chaque place se modifient",
    dual: "Maintenez pour déplacer, touchez pour modifier, l’aperçu est au-dessus",
    device: "Huit modèles, ou enregistrez le vôtre",
    small: "Position, échelle et arrière-plan",
    look: "Trois styles : verre, classique et Material 3, avec plusieurs lumières",
    ages: "Tous les Flyme",
    topic:
      "mBack, index latéral et fenêtres de coin, tout à la fois si vous voulez",
    age: "De Flyme 1 à Flyme AIOS 2, chacun avec son ouverture",
    try: "Essayez ce qui faisait la particularité de chaque génération, avec sa sonnerie",
    alive:
      "L’image évolue quand vous verrouillez et déverrouillez, et vous pouvez créer la vôtre",
  },
  more: {
    title: "Et plus de {count} autres réglages",
    lead: "{categories} catégories, {pages} pages. Les fonctions qui touchent au système sont désactivées au départ : n’activez que ce dont vous avez besoin.",
  },
  guard: {
    title: "Trois erreurs, et elle s’arrête",
    lead: "Les téléphones et les versions du système diffèrent en interne, il arrive donc qu’une fonction échoue. HyperGO veille d’abord à ce que le téléphone reste utilisable.",
    first: "Première erreur",
    firstNote: "Notée dans le journal de fonctionnement, avec sa cause",
    second: "Deuxième erreur",
    secondNote:
      "Seules les erreurs consécutives comptent. Une réussite remet le compteur à zéro",
    third: "Troisième erreur",
    thirdNote:
      "La fonction est désactivée et le système se comporte comme avant",
    pause: "Des plantages répétés mettent tout en pause",
    pauseNote:
      "Si l’interface système ou une appli plante sans cesse, HyperGO cesse d’y fonctionner. Un redémarrage ne suffit pas à le relancer : c’est vous qui décidez.",
    record: "Le journal ne demande pas l’accès root",
    recordNote:
      "Il indique quelles fonctions n’ont pas marché, et pourquoi. Vous pouvez en exporter un rapport pour signaler un problème.",
    open: "Code ouvert",
    openNote:
      "HyperGO est publié sous licence GPL-3.0 et <a>tout son code est sur GitHub</a>. La recherche de mises à jour peut être désactivée, ce qui arrête aussi la lecture du nombre d’étoiles.",
  },
  closing: {
    title: "Installez, puis activez pas à pas",
    lead: "Commencez par quelques fonctions, puis ajoutez-en quand tout est stable.",
  },
  released: "Publiée le {date}, {size}",
  releasedOnly: "Publiée le {date}",
  footer: {
    note: "Projet open source tiers, sans lien avec Xiaomi ni Meizu. HyperOS est une marque de Xiaomi, Flyme est une marque de Meizu. Faites d’abord une sauvegarde et vérifiez que vous savez restaurer votre téléphone.",
    pages: "Pages du site",
    links: "Liens du projet",
    repo: "Dépôt GitHub",
    modules: "Dépôt de modules LSPosed",
    issues: "Signaler un problème",
    license: "Licence GPL-3.0",
  },
  features: {
    title: "Toutes les fonctions",
    search: "Rechercher une fonction",
    placeholder: "Par exemple : pub, fenêtre, 5G",
    clear: "Effacer",
    found: "Réglages trouvés : {count}",
    total: "{count} réglages, version {release}",
    all: "Toutes",
    categories: "Catégories",
    items: "{count}",
    group: "{group} : {title}",
    restart: "À redémarrer après un changement : {apps}",
    nothing: "Aucun résultat pour « {query} »",
    nothingNote:
      "Essayez d’autres mots. Si HyperGO ne sait pas encore le modifier, proposez-le.",
    everywhere: "Chercher dans toutes les catégories",
    suggest: "Proposer une fonction",
    notes: {
      AI_KEY:
        "Attribuez-lui la lampe de poche, l’appareil photo, la reconnaissance d’écran XiaoAi, une appli ou une commande. Uniquement sur les téléphones dotés d’une touche IA",
      CC_LAYOUT:
        "Déplacez et redimensionnez les cartes, regroupez plusieurs boutons dans une seule, réglez les coins et la forme des vignettes, et ajoutez vos appareils Mi Home",
      FLYME:
        "mBack, Index de l’accueil, Accès à une main, Raccourcis des coins, Ouvrir en petite fenêtre, Fenêtres Flyme, Style et animations, Tous les Flyme, Notifications, Centre de contrôle, Fonds d’écran Alive, Sonneries Flyme, Sons de notification de Flyme, Icônes des applis système, Pile ou face",
      ICON_VISIBILITY:
        "Choisissez une à une les icônes affichées dans la barre d’état et le centre de contrôle",
      FONT_WORKSHOP:
        "Réglez la taille, la graisse et la position d’une police, puis utilisez-la dans la barre d’état ou exportez-la. Formats TTF, OTF et TTC",
      DUAL_ROW:
        "Quatre zones à organiser par glisser-déposer. La barre d’état garde sa hauteur",
      FUSED_ICON:
        "Batterie, Wi-Fi et signal des deux SIM en une icône, avec six styles prédéfinis à partager sous forme de code",
      CLOCK:
        "Combinez la date, la date lunaire, la météo, les données de la batterie, des comptes à rebours et votre texte, chacun avec sa police et sa couleur",
      MY_DEVICE:
        "Modifiez l’arrière-plan, le texte et les cartes. Huit modèles sont fournis",
    },
  },
  changelog: {
    title: "Nouveautés",
    timeline: "Chronologie des versions",
    more: "Afficher toutes les notes",
    less: "Masquer",
    download: "Télécharger",
    downloadThis: "Télécharger cette version",
    github: "Voir sur GitHub",
    onlyChinese: "Les notes complètes n’existent qu’en chinois.",
  },
  download: {
    title: "Télécharger",
    apk: "Télécharger l’APK",
    changes: "Quoi de neuf ?",
    source:
      "Le fichier est sur GitHub. S’il est inaccessible, le même APK se trouve dans le <a>dépôt de modules LSPosed</a>.",
    needs: "Vérifiez d’abord votre téléphone",
    system: "Système",
    systemNote: "Android 15 ou plus récent",
    processor: "Processeur",
    processorNote: "ARM 64 bits",
    framework: "Framework",
    frameworkNote: "Avec libxposed API 102, de préférence la dernière version",
    steps: "Installation en trois étapes",
    install: "Installer et activer",
    installNote:
      "Téléchargez et installez l’APK, activez HyperGO dans le gestionnaire LSPosed et sélectionnez les portées recommandées.",
    reboot: "Redémarrer le téléphone",
    rebootNote:
      "Ouvrez HyperGO. Si l’accueil affiche « Activé », tout est prêt. S’il manque des portées, suivez les indications.",
    enable: "Activer les fonctions voulues",
    enableNote:
      "Suivez ensuite l’indication en bas pour redémarrer l’appli ou l’interface système.",
    verify: "Vérifier le fichier",
    verifyNote:
      "Si l’APK vient d’ailleurs, assurez-vous d’abord qu’il n’a pas été modifié.",
    choose: "Choisir l’APK téléchargé",
    chooseNote:
      "Ou déposez-le ici. Le calcul se fait dans votre navigateur, rien n’est envoyé",
    checking: "Vérification",
    match: "Identique à la version officielle {name}",
    different: "Différent. Ne l’installez pas",
    differentNote:
      "{file} ne correspond à aucune version publiée. Téléchargez-le à nouveau",
    failed: "Impossible de lire ce fichier",
    failedNote:
      "Essayez un autre navigateur, ou comparez vous-même le SHA-256 ci-dessous",
    copy: "Copier le SHA-256",
    copied: "Copié",
    warning:
      "Faites d’abord une sauvegarde et vérifiez que vous savez restaurer votre téléphone",
    warningNote:
      "HyperGO modifie des composants du système. L’interface système peut planter, des fonctions peuvent mal marcher et le téléphone peut même ne plus démarrer. Les versions nommées Canary sont des aperçus : mises à jour souvent, sans garantie de stabilité. Contourner la vérification des signatures ou couper la protection contre la fraude et l’envoi de données réduit la sécurité. Réfléchissez-y bien avant.",
  },
  help: {
    title: "En cas de problème",
    lead: "Commencez par regarder ici. Sans réponse, ouvrez un ticket et joignez le rapport exporté depuis le journal de fonctionnement.",
    questions: "Questions fréquentes",
    report: "Signaler un problème",
    reportNote:
      "Le plus simple est de passer par HyperGO : « À propos > Signaler un problème » remplit le modèle et la version. Vous pouvez aussi aller directement sur GitHub.",
    toGitHub: "Signaler sur GitHub",
    notInstalled:
      "Pas encore installé ? Voici les <a>étapes d’installation</a>.",
    effect: "J’ai activé une fonction et rien n’a changé",
    effectAnswer: [
      "Vérifiez que l’accueil affiche « Activé », que l’appli figure dans les portées et qu’elle a été redémarrée. Les fonctions du framework système demandent un redémarrage du téléphone.",
      "Les téléphones et les versions du système diffèrent en interne, certaines fonctions peuvent donc rester sans effet. « Paramètres > Journal de fonctionnement » indique lesquelles et pourquoi, sans accès root.",
    ],
    crash: "L’interface système ou une appli plante sans cesse",
    crashAnswer: [
      "Après trois erreurs de suite, HyperGO désactive la fonction et le système se comporte comme avant. Ce nombre se change dans les paramètres, et l’accueil indique combien de fonctions ont été désactivées.",
      "Si l’interface système, une appli ou tout le système plante à répétition, HyperGO s’y met en pause, même après un redémarrage, jusqu’à ce que vous touchiez « Réactiver » dans le journal de fonctionnement.",
      "Si le problème persiste, désactivez la dernière fonction activée, ou désactivez HyperGO dans le gestionnaire LSPosed et redémarrez.",
    ],
    share: "Comment partager mes réglages ?",
    shareAnswer: [
      "Touchez le bouton de partage en haut d’une page de fonctions pour partager cette page. Pour en partager plusieurs, passez par « Paramètres > Partager des réglages ». Vous pouvez copier un code, ou envoyer une image avec un QR code ou un fichier.",
      "L’autre personne colle le code ou ouvre l’image ou le fichier dans « Paramètres > Importer des réglages » et vérifie chaque changement avant l’import. Les réglages risqués et les contenus personnels ne sont pas cochés d’avance, et les polices et images ne sont jamais incluses.",
    ],
    restore: "Comment retrouver mes réglages sur un nouveau téléphone ?",
    restoreAnswer: [
      "Exportez un fichier dans « Paramètres > Sauvegarde complète », puis ouvrez-le avec « Importer des réglages » sur le nouveau téléphone. Il contient des textes que vous avez saisis, mieux vaut ne pas l’envoyer à d’autres.",
    ],
    network: "HyperGO se connecte-t-il à Internet ?",
    networkAnswer: [
      "HyperGO ne se connecte que dans les cas suivants, et uniquement à GitHub.",
      "Mises à jour : une vérification par jour au maximum. C’est vous qui décidez de télécharger et d’installer. L’ouverture de la page « À propos » consulte aussi le nombre d’étoiles. Désactivez la recherche de mises à jour dans les paramètres pour arrêter les deux.",
      "Annonces : au plus toutes les 6 heures, pour les problèmes connus et les nouvelles de HyperGO. Elles ont leur propre option dans les paramètres. Tant que vous n’y touchez pas, désactiver la recherche de mises à jour les arrête aussi.",
      "Fichiers des pages Flyme : les sonneries et les icônes de tous les Flyme pèsent 9,3 Mo, et la première visite vous demande avant de les télécharger. Les sonneries d’appel (11,9 Mo), les sons de notification, le centre de contrôle et les icônes de notification (2,4 Mo en tout) et certains fonds d’écran Alive ont aussi besoin de fichiers, téléchargés seulement si vous le demandez. Tout se trouve dans <a>HyperGO-Extras</a> : vous pouvez aussi télécharger sur un autre appareil et importer le fichier.",
    ],
    uninstall: "Que faire avant de désinstaller ?",
    uninstallAnswer: [
      "Si vous avez changé les icônes des applis système, touchez d’abord « Rétablir les icônes de HyperOS » dans « Fonctions Flyme > Icônes des applis système ». Ces icônes sont enregistrées dans le système et ne partent pas avec HyperGO. Toutes les autres fonctions cessent d’agir après la désinstallation et un redémarrage.",
    ],
    canary: "Que veut dire Canary ?",
    canaryAnswer: [
      "Les versions nommées Canary sont des aperçus : mises à jour souvent, sans garantie de stabilité. Les notes de chaque version précisent ce qui a été testé et ce qui ne l’a pas été.",
    ],
    build: "Comment compiler HyperGO moi-même ?",
    buildAnswer:
      "Il faut JDK 17, Android SDK Platform 37, NDK 28.2.13676358 et CMake 3.22.1. Lancez ensuite dans le dépôt :",
    buildCommand: "Commande de compilation",
    buildNote:
      "Vos versions n’ont pas la même signature que celles publiées, et l’une ne peut pas s’installer par-dessus l’autre.",
  },
  sponsor: {
    lead: "HyperGO est gratuit et open source, et toutes les fonctions marchent sans payer. S’il vous est utile, vous pouvez soutenir son auteur, librement.",
    code: "Code de paiement {name}",
    save: "Enregistrer le code",
    phone:
      "Sur un ordinateur, scannez directement un code. Sur un téléphone, enregistrez d’abord l’image, puis choisissez-la dans l’album depuis le scanner de WeChat ou d’Alipay.",
    how: "Comment soutenir",
  },
  notFound: {
    title: "Cette page est introuvable",
    lead: "L’adresse est peut-être fausse, ou la page a été déplacée.",
    home: "Aller à l’accueil",
  },
  meta: {
    sponsor:
      "Soutenez le développement de HyperGO avec USDT, WeChat Pay ou Alipay.",
    home: "HyperGO : personnaliser et améliorer HyperOS 4",
    homeDescription:
      "Module LSPosed pour HyperOS 4 qui modifie la barre d’état, HyperIsland, les gestes et les applis système. Chaque fonction a son propre interrupteur.",
    features:
      "{settings} réglages dans {categories} catégories de HyperGO, à rechercher par nom.",
    changelog:
      "Nouvelles fonctions, corrections et téléchargements de chaque version de HyperGO.",
    download:
      "Télécharger la dernière version de HyperGO. Nécessite HyperOS 4, arm64-v8a et LSPosed avec libxposed API 102.",
    help: "Réponses sur HyperGO : fonctions sans effet, plantages, partage et restauration des réglages, connexion à Internet et signalement d’un problème.",
  },
}
