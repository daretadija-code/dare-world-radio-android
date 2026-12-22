# ProGuard / R8 optimization rules for Dare World Radio Android (v4.1.5+)
# Enables R8 bytecode optimization and resource shrinking while preserving all
# runtime-reflective entry points, Media3 components, audio DSP, and data models.

-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations

# Keep all app Entry Points, Services, Receivers, and WorkManager Workers
-keep public class com.dareworldradio.android.DareRadioApp { *; }
-keep public class com.dareworldradio.android.MainActivity { *; }
-keep public class com.dareworldradio.android.CrashDiagnosticsLogger { *; }
-keep public class com.dareworldradio.android.player.RadioPlaybackService { *; }
-keep public class com.dareworldradio.android.player.RadioPlaybackService$* { *; }
-keep public class com.dareworldradio.android.player.RadioAudioDspProcessor { *; }
-keep public class com.dareworldradio.android.recording.RadioRecorderService { *; }
-keep public class com.dareworldradio.android.recording.ScheduledRecordingReceiver { *; }
-keep public class com.dareworldradio.android.alarm.RadioAlarmService { *; }
-keep public class com.dareworldradio.android.alarm.RadioAlarmReceiver { *; }
-keep public class com.dareworldradio.android.alarm.BootCompletedReceiver { *; }
-keep public class com.dareworldradio.android.data.update.UpdateCheckWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Preserve AndroidX Media3 (ExoPlayer, HLS, MediaSession, ForwardingPlayer, Extractors, AudioProcessors)
-keep class androidx.media3.exoplayer.** { *; }
-keep class androidx.media3.session.** { *; }
-keep class androidx.media3.extractor.** { *; }
-keep class androidx.media3.datasource.** { *; }
-keep class androidx.media3.common.audio.** { *; }
-dontwarn androidx.media3.**

# Preserve domain models & enums used in DataStore/JSON/SQLite serialization
-keep class com.dareworldradio.android.domain.model.** { *; }

# Keep audio effects classes accessed across API levels (26..35)
-dontwarn android.media.audiofx.DynamicsProcessing
-dontwarn android.media.audiofx.DynamicsProcessing$*

# Keep org.json classes safe
-dontwarn org.json.**
