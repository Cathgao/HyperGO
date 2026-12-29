package com.eggfine.hypergo.hook.compat

/** All of them, for tools/compat and the tests. The app itself only touches the one it runs in. */
internal object Targets {
    val all: List<AppTargets>
        get() = listOf(
            AicrTargets, AiServiceTargets, BluetoothTargets, BrowserTargets, CarWithTargets, CloudServiceTargets, ContactsTargets,
            DownloadUiTargets, FidoTargets, GuardProviderTargets, HomeTargets, HuanjiTargets, InCallTargets, InstallerTargets,
            MirrorTargets, MisTargets, MmsTargets, PasswordsTargets, PersonalAssistantTargets, PhoneRelayTargets, PhraseTargets,
            SearchTargets, SecurityAddTargets, SecurityCenterTargets, SimActivateTargets, SubScreenTargets, TelecomTargets,
            ThemeManagerTargets, TrustServiceTargets, UpdaterTargets, VoiceAssistTargets, VoiceTriggerTargets, WallpaperTargets
        )
}
