# JNI names are resolved by string.
-keepclasseswithmembernames,includedescriptorclasses class * { native <methods>; }
-keep class vn.vela.tv.Core { *; }
-keep class org.videolan.** { *; }
-dontwarn org.videolan.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
