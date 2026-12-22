package dev.margbug.mydouyin.tv.core

/**
 * JNI shell matching the Go c-shared exports in libmydouyin_core.so.
 *
 * IMPORTANT: Do NOT add an `init { System.loadLibrary(...) }` block here.
 * Native library loading is strictly lazy-loaded by OmniCoreManager only when
 * the user has permanently locked CoreMode.OMNI_CORE.
 */
object CoreBridge {
    external fun startCore(dataDir: String, cacheDir: String, configJson: String): String
    external fun stopCore()
    external fun trimMemory(level: Int)
}
