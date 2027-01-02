# Preserve Media3 & NextLib JNI/reflection classes
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**
-keep class io.github.anilbeesetti.nextlib.** { *; }
-dontwarn io.github.anilbeesetti.nextlib.**

# Keep line numbers for crash diagnostics
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# jcifs reads its hash and cipher classes by name from Bouncy Castle
-keep class org.bouncycastle.jcajce.provider.digest.** { *; }
-keep class org.bouncycastle.jcajce.provider.symmetric.AES** { *; }
-keep class org.bouncycastle.jcajce.provider.symmetric.ARC4** { *; }
-keep class org.bouncycastle.jcajce.provider.symmetric.DES** { *; }
-keep class jcifs.** { *; }
-dontwarn org.bouncycastle.**
-dontwarn javax.naming.**
-dontwarn javax.security.auth.**
-dontwarn javax.servlet.**
-dontwarn org.ietf.jgss.**
-dontwarn org.slf4j.impl.**
-dontwarn sun.security.**
