# Preserve kotlinx.serialization metadata & generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.magicpocket.app.navigation.**$$serializer { *; }
-keep,includedescriptorclasses class com.magicpocket.data.backup.**$$serializer { *; }
-keep,includedescriptorclasses class com.magicpocket.data.preferences.**$$serializer { *; }
-keep,includedescriptorclasses class com.magicpocket.data.logging.**$$serializer { *; }

# Keep @Serializable navigation route classes
-keep @kotlinx.serialization.Serializable class com.magicpocket.app.navigation.** { *; }

# Keep Room entities & database classes
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
