# ProGuard / R8 rules for Mikud

# Keep generic signatures and annotations; strip original file names from DEX
-keepattributes Signature,InnerClasses,EnclosingMethod,Deprecated,SourceFile,LineNumberTable,*Annotation*
-renamesourcefileattribute SourceFile

# NOTE: we deliberately do NOT keep the whole org.mikud.app.** package. Letting R8
# obfuscate and shrink our code hardens release builds against trivial reverse engineering.
# Only reflection entry points are kept below; AndroidManifest components get automatic
# keep rules from AGP.

# WorkManager instantiates Workers by reflection via (Context, WorkerParameters).
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Enums read back from strings via valueOf().
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep Room database implementations (used internally by WorkManager)
-keep class * extends androidx.room.RoomDatabase { *; }
-keep class androidx.room.** { *; }
-dontwarn androidx.room.**

# Keep WorkManager and AndroidX Startup classes
-keep class androidx.work.** { *; }
-dontwarn androidx.work.**
-keep class androidx.startup.** { *; }

# Keep BouncyCastle JCA provider mappings and SPI classes loaded dynamically via Class.forName
-keep class org.bouncycastle.jce.provider.** { *; }
-keep class org.bouncycastle.jcajce.provider.config.** { *; }
-keep class org.bouncycastle.jcajce.provider.util.** { *; }
-keep class org.bouncycastle.jcajce.provider.drbg.** { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.util.** { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.RSA$* { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.rsa.** { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.EC$* { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.ec.** { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.EdEC$* { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.edec.** { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.DH$* { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.dh.** { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.DSA$* { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.dsa.** { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.X509$* { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.x509.** { *; }
-keep class org.bouncycastle.jcajce.provider.digest.MD5$* { *; }
-keep class org.bouncycastle.jcajce.provider.digest.SHA1$* { *; }
-keep class org.bouncycastle.jcajce.provider.digest.SHA224$* { *; }
-keep class org.bouncycastle.jcajce.provider.digest.SHA256$* { *; }
-keep class org.bouncycastle.jcajce.provider.digest.SHA384$* { *; }
-keep class org.bouncycastle.jcajce.provider.digest.SHA512$* { *; }
-keep class org.bouncycastle.jcajce.provider.symmetric.util.** { *; }
-keep class org.bouncycastle.jcajce.provider.symmetric.AES$* { *; }
-keep class org.bouncycastle.jcajce.provider.symmetric.ChaCha$* { *; }
-keep class org.bouncycastle.jcajce.provider.symmetric.Poly1305$* { *; }
-keep class org.bouncycastle.jcajce.provider.symmetric.TLSKDF$* { *; }
# Keep BouncyCastle lightweight Ed25519 classes used directly by SosRelease
-keep class org.bouncycastle.crypto.params.Ed25519PublicKeyParameters { *; }
-keep class org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters { *; }
-keep class org.bouncycastle.crypto.signers.Ed25519Signer { *; }
-keep class org.bouncycastle.math.ec.rfc8032.Ed25519** { *; }
# Keep BouncyCastle lightweight TLS 1.3 classes used by AdbTlsChannel/AdbClientCertificate
-keep class org.bouncycastle.tls.crypto.impl.bc.** { *; }
-keep class org.bouncycastle.math.ec.rfc7748.** { *; }
-dontwarn org.bouncycastle.**
-dontwarn com.samsung.android.knox.**

# Google Tink (via androidx.security.crypto / EncryptedSharedPreferences) compile-only annotations
-dontwarn com.google.errorprone.annotations.CanIgnoreReturnValue
-dontwarn com.google.errorprone.annotations.CheckReturnValue
-dontwarn com.google.errorprone.annotations.Immutable
-dontwarn com.google.errorprone.annotations.RestrictedApi
-dontwarn javax.annotation.Nullable
-dontwarn javax.annotation.concurrent.GuardedBy
