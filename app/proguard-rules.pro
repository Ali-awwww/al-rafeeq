# Al-Rafiq v1.0.0 — ProGuard / R8 rules (release minification is on).
# Keep the serialization models: kotlinx-serialization uses reflection-free
# generated serializers, but Room entities and Supabase DTOs must keep
# their fields for the generated code to work.

-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
-keep class com.aistudio.rafeeq.app.** { *; }

# kotlinx-serialization
-keepclassmembers class **$$serializer { *; }
-keepclassmembers class kotlinx.serialization.json.** { *; }

# Room
-keep class androidx.room.** { *; }
-dontwarn androidx.room.**

# Supabase (Ktor client)
-keep class io.github.jan.supabase.** { *; }
-dontwarn io.github.jan.supabase.**
-keep class io.ktor.** { *; }
-dontwarn io.ktor.**

# WorkManager
-keep class androidx.work.** { *; }
-dontwarn androidx.work.**
