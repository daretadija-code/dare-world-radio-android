# ProGuard / R8 optimization rules for Dare World Radio Android (v2.8.1+)
# Enables full R8 bytecode optimization, dead-code stripping, and resource shrinking
# for fast cold starts and low RAM usage on older Android 8.0+ devices.

-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod

# Keep all app Entry Points, Services, Receivers, and WorkManager Workers
-keep public class com.dareworldradio.android.DareRadioApp { *; }
-keep public class com.dareworldradio.android.MainActivity { *; }
-keep public class com.dareworldradio.android.player.RadioPlaybackService { *; }
-keep public class com.dareworldradio.android.recording.RadioRecorderService { *; }
-keep public class com.dareworldradio.android.recording.ScheduledRecordingReceiver { *; }
-keep public class com.dareworldradio.android.alarm.RadioAlarmService { *; }
-keep public class com.dareworldradio.android.alarm.RadioAlarmReceiver { *; }
-keep public class com.dareworldradio.android.alarm.BootCompletedReceiver { *; }
-keep public class com.dareworldradio.android.data.update.UpdateCheckWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Keep audio effects classes accessed across API levels (26..35)
-dontwarn android.media.audiofx.DynamicsProcessing
-dontwarn android.media.audiofx.DynamicsProcessing$*

# Keep org.json classes safe
-dontwarn org.json.**
