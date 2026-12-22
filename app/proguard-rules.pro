# kotlinx.serialization (as libs já trazem regras; estas são uma salvaguarda)
-keepattributes *Annotation*, InnerClasses, Signature, Exceptions
-dontnote kotlinx.serialization.**
-keepclassmembers @kotlinx.serialization.Serializable class com.arrhub.app.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.arrhub.app.**$$serializer { *; }

# Retrofit + coroutines
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
-keep,allowobfuscation interface com.arrhub.app.data.**.*Api

# --- File Browser (separador Ficheiros) ---------------------------------------------------
# Modelos lidos/escritos pelo Gson por reflexão (API e filas de transferências guardadas).
-keepattributes SourceFile,LineNumberTable
-keep class com.arrhub.app.files.data.LoginRequest { *; }
-keep class com.arrhub.app.files.data.Resource { *; }
-keep class com.arrhub.app.files.data.Listing { *; }
-keep class com.arrhub.app.files.upload.UploadRecord { *; }
-keep class com.arrhub.app.files.download.DownloadRecord { *; }
-keep enum com.arrhub.app.files.transfer.TransferStatus { *; }
-keep enum com.arrhub.app.files.download.DownloadKind { *; }
-keep interface com.arrhub.app.files.data.FileBrowserApi { *; }
# Workers criados pelo WorkManager por reflexão.
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
