# Protokol overlay Lawnchair/Google: launcher wola nas przez Binder (kody transakcji), ale interfejsy AIDL
# trzymamy w calosci - zmiana nazw w tym miejscu psuje kompatybilnosc z launcherem, a zysk jest zerowy.
-keep class com.google.android.libraries.launcherclient.** { *; }

# Czytelne stack trace'y w zgloszeniach bledow.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# AGP 9 domyslnie uzywa scislego trybu regul keep: "-keep class X" NIE zachowuje juz konstruktora bez argumentow.
# Room tworzy wygenerowane bazy (m.in. WorkDatabase_Impl z WorkManagera) przez refleksje (newInstance), wiec bez tej
# reguly R8 usuwa konstruktor i aplikacja pada przy starcie ("Failed to create an instance of WorkDatabase").
-keep class * extends androidx.room.RoomDatabase { <init>(); }

# Workery WorkManagera tworzone refleksyjnie (Context, WorkerParameters).
-keepclassmembers class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
