package ink.pengfei.lvguo.core

/**
 * 對應 liblvguo_core.so 匯出的 JNI 符號，嚴禁更改套件名、類名與方法簽名。
 * 僅供 GuoDuoProvider 內部呼叫，不包含任何 UI 或 Android 業務邏輯。
 */
object CoreBridge {
    @JvmStatic
    external fun nativeAbiVersion(): Int

    @JvmStatic
    external fun nativeVersion(): String?

    @JvmStatic
    external fun nativeInit(configJson: String): String?

    @JvmStatic
    external fun nativeCall(action: String, paramsJson: String): String?

    @JvmStatic
    external fun nativeShutdown()
}
