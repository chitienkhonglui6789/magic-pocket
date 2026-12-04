-keep class com.magicpocket.data.db.entity.** { *; }
-keep class com.magicpocket.data.db.dao.** { *; }
-keep class com.magicpocket.data.db.MagicPocketDatabase* { *; }

-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keep class com.magicpocket.data.backup.** {
    *;
}
-keep class com.magicpocket.data.logging.** {
    *;
}
-keep class com.magicpocket.data.preferences.** {
    *;
}
