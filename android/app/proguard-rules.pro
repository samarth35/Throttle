-keepattributes *Annotation*
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-keep class com.throttle.f1.data.model.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
