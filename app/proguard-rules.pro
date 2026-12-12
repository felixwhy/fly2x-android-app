# release 开启 R8 裁剪，但保持类名/方法名不变，便于日志与排查问题。
-dontobfuscate
-keepattributes SourceFile,LineNumberTable

# OkHttp 在 Android 上的可选依赖
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
