# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.kts.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

## Kotlin Serialization
# Keep `Companion` object fields of serializable classes.
# This avoids serializer lookup through `getDeclaredClasses` as done for named companion objects.
-if @kotlinx.serialization.Serializable class **
-keepclasseswithmembers class <1> {
    static <1>$Companion Companion;
}

# Keep `serializer()` on companion objects (both default and named) of serializable classes.
-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keepclasseswithmembers class <2>$<3> {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep `INSTANCE.serializer()` of serializable objects.
-if @kotlinx.serialization.Serializable class ** {
    public static ** INSTANCE;
}
-keepclasseswithmembers class <1> {
    public static <1> INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}

# @Serializable and @Polymorphic are used at runtime for polymorphic serialization.
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault

-dontwarn javax.servlet.ServletContainerInitializer
-dontwarn org.bouncycastle.jsse.BCSSLParameters
-dontwarn org.bouncycastle.jsse.BCSSLSocket
-dontwarn org.bouncycastle.jsse.provider.BouncyCastleJsseProvider
-dontwarn org.conscrypt.Conscrypt$Version
-dontwarn org.conscrypt.Conscrypt
-dontwarn org.conscrypt.ConscryptHostnameVerifier
-dontwarn org.openjsse.javax.net.ssl.SSLParameters
-dontwarn org.openjsse.javax.net.ssl.SSLSocket
-dontwarn org.openjsse.net.ssl.OpenJSSE
-dontwarn org.slf4j.impl.StaticLoggerBinder

## Rules for NewPipeExtractor
-keep class org.schabi.newpipe.extractor.services.youtube.protos.** { *; }
-keep class org.schabi.newpipe.extractor.timeago.patterns.** { *; }
# PipePipe uses the same reflective pattern/protocol loading in its relocated namespace.
-keep class dev.maxrave.pipepipe.extractor.services.youtube.protos.** { *; }
-keep class dev.maxrave.pipepipe.extractor.timeago.patterns.** { *; }
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.javascript.engine.** { *; }
-dontwarn org.mozilla.javascript.JavaToJSONConverters
-dontwarn org.mozilla.javascript.tools.**
-keep class javax.script.** { *; }
-dontwarn javax.script.**
-keep class jdk.dynalink.** { *; }
-dontwarn jdk.dynalink.**

## Logging (does not affect Timber)
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    ## Leave in release builds
    #public static int i(...);
    #public static int w(...);
    #public static int e(...);
}

# Generated automatically by the Android Gradle plugin.
-dontwarn java.beans.BeanDescriptor
-dontwarn java.beans.BeanInfo
-dontwarn java.beans.IntrospectionException
-dontwarn java.beans.Introspector
-dontwarn java.beans.PropertyDescriptor
-dontwarn java.lang.management.**

# Keep all classes within the kuromoji package
-keep class com.atilika.kuromoji.** { *; }

## Queue Persistence Rules
# These Java-Serializable models are written to app-private files and must keep
# stable binary identities across R8-obfuscated release upgrades.
-keep class com.nikhil.yt.models.PersistQueue { *; }
-keep class com.nikhil.yt.models.PersistPlayerState { *; }
-keep class com.nikhil.yt.models.MediaMetadata { *; }
-keep class com.nikhil.yt.models.MediaMetadata$Artist { *; }
-keep class com.nikhil.yt.models.MediaMetadata$Album { *; }
-keep class com.nikhil.yt.models.QueueData { *; }
-keep class com.nikhil.yt.models.QueueData$* { *; }
-keep class com.nikhil.yt.models.QueueType { *; }
-keep class com.nikhil.yt.models.QueueType$* { *; }
-keep class com.nikhil.yt.playback.queues.** { *; }

# A Java-serialized file stores the *name* of every class in the object graph, so
# renaming a Serializable class breaks every file written by an earlier build. The
# keep rules above cover this app's own models; they cannot cover the ones the
# stdlib supplies underneath them. A capture caught exactly that -- the automix
# snapshot failed to load on startup with
#
#   InvalidClassException: kk2; class invalid for deserialization
#
# and the mapping files say the whole story. Without this rule, R8 at ddb0c0f
# assigns:
#
#   kotlin.collections.EmptyIterator -> kk2      (not Serializable)
#   kotlin.collections.EmptyList     -> lk2      (Serializable)
#   kotlin.collections.EmptyMap      -> nk2      (Serializable)
#   kotlin.collections.EmptySet      -> tk2      (Serializable)
#
# EmptyList is what toList() returns for an empty collection, so it is what went into
# the file -- under whatever short name it held in the build that wrote it, which was
# kk2. By the build that read it back, kk2 belongs to EmptyIterator, which is not
# Serializable, so the name resolves to a class that cannot be deserialized and the
# queue is lost. Nothing is corrupt; the names just moved.
#
# How little it takes for them to move: adding this one rule shifts EmptyIterator from
# kk2 to zi1 all by itself.
#
# With the rule, EmptyList, EmptyMap and EmptySet all keep their own names in every
# build. Classes that are not Serializable are still renamed normally
# (AbstractCollection -> j0, AbstractList -> z0, and so on), so this costs the names of
# one interface's implementors and not the whole app's.
#
# Names, not just members: the pair is what Java serialization actually needs.
-keepnames class * implements java.io.Serializable

# Java serialization discovers these members reflectively. R8 must not strip
# or rename the protocol members even when there is no direct bytecode call.
-keepclassmembers class * implements java.io.Serializable {
    static final long serialVersionUID;
    private static final java.io.ObjectStreamField[] serialPersistentFields;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}

## Media3 Protection Rules
# Protect Guava from conflicts with system versions
-keep class com.google.common.** { *; }
-keep class com.google.common.util.concurrent.** { *; }
-keep class com.google.common.collect.** { *; }
-dontwarn com.google.common.**

# Protect Media3 from obfuscation
-keep class androidx.media3.** { *; }
-keep interface androidx.media3.** { *; }
-dontwarn androidx.media3.**

# WorkManager persists this worker's class name across process death and app upgrades.
-keep class com.nikhil.yt.discovery.IndependentAudioDownloadWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Native translation adapter uses stable JNI symbols.
-keep class com.nikhil.yt.lyrics.Ct2Native { *; }

# The reviewed QuickJS JNI bridge uses FindClass and GetMethodID to construct
# MemoryUsage by its exact name and 26-long constructor descriptor. Upstream
# consumer rules do not keep this type. The diagnostic resource gate now calls
# memoryUsage, so R8 must not rename, merge or remove that constructor.
-keep class com.dokar.quickjs.MemoryUsage {
    public <init>(long,long,long,long,long,long,long,long,long,long,long,long,long,long,long,long,long,long,long,long,long,long,long,long,long,long);
}
