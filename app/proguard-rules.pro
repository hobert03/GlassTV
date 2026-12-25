# Keep protobuf lite
-keep class com.google.protobuf.** { *; }
-dontwarn com.google.protobuf.**

# Protobuf generated messages (app/src/main/proto) are parsed via GeneratedMessageLite
# and rely on field names like `xxx_` at runtime; R8 obfuscation of these fields breaks parsing.
-keep class blbl.cat3399.proto.** { *; }

# Keep IjkPlayer Java API names (JNI depends on stable class/method/field names).
# Without this, release (R8) obfuscation can make `libijkplayer.so` fail to bind and crash on startup.
-keep class tv.danmaku.ijk.** { *; }
-keep class com.debugly.ijkplayer.** { *; }

# Keep Jellyfin Media3 FFmpeg JNI bridge classes & methods
-keep class androidx.media3.decoder.ffmpeg.** { *; }
-dontwarn androidx.media3.decoder.ffmpeg.**

# Keep GlassTV Omni Go Core JNI bridge
-keep class dev.margbug.mydouyin.tv.core.** { *; }

# --- 紅果核心 JNI 橋接（必須保留精確類名與 native 方法簽名）---
-keep class ink.pengfei.lvguo.core.CoreBridge {
    public static native int nativeAbiVersion();
    public static native java.lang.String nativeVersion();
    public static native java.lang.String nativeInit(java.lang.String);
    public static native java.lang.String nativeCall(java.lang.String, java.lang.String);
    public static native void nativeShutdown();
}

-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# --- Omni Provider 與資料模型 ---
-keep interface blbl.cat3399.omni.provider.OmniPlatformProvider { *; }
-keep interface blbl.cat3399.omni.provider.OmniNativeProvider { *; }
-keep class blbl.cat3399.omni.provider.GuoDuoProvider {
    public <init>(android.content.Context, okhttp3.OkHttpClient);
    public *;
}
-keep class blbl.cat3399.omni.provider.GuoDuoProvider$CoreUpdateStatus { *; }
-keep class blbl.cat3399.omni.provider.MyDvProvider {
    public <init>(android.content.Context, okhttp3.OkHttpClient);
    public *;
}
-keep class blbl.cat3399.omni.provider.MyDvProvider$* { *; }

-dontwarn org.json.**
