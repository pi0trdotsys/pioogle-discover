# Protokol overlay Lawnchair/Google: launcher wola nas przez Binder (kody transakcji), ale interfejsy AIDL
# trzymamy w calosci - zmiana nazw w tym miejscu psuje kompatybilnosc z launcherem, a zysk jest zerowy.
-keep class com.google.android.libraries.launcherclient.** { *; }

# Czytelne stack trace'y w zgloszeniach bledow.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
