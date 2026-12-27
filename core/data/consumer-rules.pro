# Room & Firestore consumer rules
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# Keep @Serializable entities for SyncOutbox & Firestore JSON round-trip in release builds
-keep,includedescriptorclasses class app.promise.core.data.local.entity.** { *; }
-keepclassmembers class app.promise.core.data.local.entity.**$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}
