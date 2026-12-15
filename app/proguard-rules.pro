# Scorpy R8 rules. Stage 1 keeps the base Compose/Hilt/DataStore setup.
# Keep DataStore preference keys and serialized models when Room/protobuf are added.

# Hilt / Dagger generated components
-keepattributes *Annotation*, InnerClasses, Signature, Exceptions
-keep,allowobfuscation @interface dagger.hilt.internal.GeneratedEntryPoint
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }

# Kotlin coroutines service loader
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}

# Compose
-dontwarn androidx.compose.**
