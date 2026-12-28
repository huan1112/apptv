# JNI names are resolved by string.
-keepclasseswithmembernames,includedescriptorclasses class * { native <methods>; }
-keep class vn.vela.tv.Core { *; }
-keep class org.videolan.** { *; }
-dontwarn org.videolan.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
# Readable names in the crash lines of the "Báo lỗi" screen.
-keepattributes SourceFile,LineNumberTable
-keepnames class vn.vela.tv.**
