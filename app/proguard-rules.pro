# 1. 保留 Kotlin 標準庫核心與集合
-keep class kotlin.** { *; }
-keep interface kotlin.** { *; }
-dontwarn kotlin.**

# 2. 保留 AndroidX Startup 與 Lifecycle 初始化元件
-keep class androidx.startup.** { *; }
-keep class androidx.lifecycle.ProcessLifecycleInitializer { *; }
-keep public class * extends androidx.startup.Initializer { *; }

# 3. 保留 Compose 與協程底層反射
-keepclassmembers class * {
    @androidx.compose.runtime.Composable *;
}
-dontwarn kotlinx.coroutines.**

# 4. 保留 Room / WorkManager 資料庫實作類別與無參數建構子（AGP 9 R8 Full Mode 必須）
-keep class * extends androidx.room.RoomDatabase {
    public <init>();
}
-keep class androidx.work.impl.WorkDatabase_Impl {
    public <init>();
}

# 5. 保留 WorkManager Worker 建構子
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# 6. 保留 Glance ActionCallback 實作類別與無參數建構子（桌面 Widget 零跳轉控制）
-keep class * implements androidx.glance.appwidget.action.ActionCallback {
    public <init>();
}