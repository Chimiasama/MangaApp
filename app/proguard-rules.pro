# Keep generic signatures, annotations, and metadata required by Retrofit, Moshi, and Room.
-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*, SourceFile, LineNumberTable
-keep class kotlin.Metadata { *; }

# Keep @JsonClass generated adapters and @Json-annotated members for Moshi.
-keep @com.squareup.moshi.JsonClass class * { *; }
-keepclassmembers @com.squareup.moshi.JsonClass class * {
    @com.squareup.moshi.Json <fields>;
}
-keepclassmembers class * {
    @com.squareup.moshi.Json <fields>;
    @com.squareup.moshi.FromJson *;
    @com.squareup.moshi.ToJson *;
}
-keep class **JsonAdapter {
    public <init>(com.squareup.moshi.Moshi);
    public <init>(com.squareup.moshi.Moshi, java.lang.reflect.Type[]);
}

# Models serialized/deserialized via Moshi KotlinJsonAdapterFactory (reflection).
-keep class com.example.home.** { *; }
-keep class com.example.data.backup.ReadingBackup { *; }
-keep class com.example.data.backup.PortablePreference { *; }
-keep class com.example.data.backup.BackupSummary { *; }
-keep class com.example.data.local.*Entity { *; }
-keep class com.example.source.CatalogFilters { *; }
-keep class com.example.source.IncludeMode { *; }
-keep class com.example.source.FilterSelection { *; }
-keep class com.example.source.BrowseFilterRequest { *; }
-keep class com.example.source.SourceRuleConfig { *; }

# Retrofit service interfaces and DTOs.
-keep interface com.example.data.network.** { *; }
-keep class com.example.data.network.model.** { *; }

# OkHttp / Retrofit optional platform warnings.
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
