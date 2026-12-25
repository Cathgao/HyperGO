package com.eggfine.hypergo.hook.rules.settings

/** The backend can swallow binder failures. Publish only the value read back from the service. */
internal inline fun <T : Any> saveChannelImportance(
    current: Int,
    requested: Int,
    read: () -> T?,
    level: (T) -> Int,
    update: (T, Int) -> Unit
): T? {
    if (current == 0 || requested !in 1..4) return null
    val copy = read() ?: return null
    if (level(copy) == 0) return null
    if (level(copy) != requested) update(copy, requested)
    return read()?.takeIf { level(it) == requested }
}
