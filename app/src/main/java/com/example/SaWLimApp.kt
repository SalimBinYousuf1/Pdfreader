package com.example

import android.app.Application
import android.os.StrictMode
import androidx.room.Room
import com.example.data.local.AppDatabase
import com.example.data.prefs.AppPreferences
import com.example.data.repository.AnnotationRepository
import com.example.data.repository.BookmarkRepository
import com.example.data.repository.FileRepository
import com.example.data.saf.DocumentMetadataReader
import com.example.data.saf.UriResolver
import com.example.pdf.OfficeAndTextProcessor
import com.example.pdf.PageBitmapCache
import com.example.pdf.PdfBoxInitializer
import com.example.pdf.PdfPasswordStore
import com.example.pdf.PdfRenderEngine
import com.example.pdf.PdfWriter
import com.example.pdf.ShareHelper
import com.example.util.PdfNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(private val app: Application) {
    val database: AppDatabase by lazy {
        Room.databaseBuilder(app, AppDatabase::class.java, "sawlim.db")
            .fallbackToDestructiveMigration(dropAllTables = true)
            .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
            .build()
    }

    val preferences: AppPreferences by lazy { AppPreferences(app) }
    val uriResolver: UriResolver by lazy { UriResolver(app) }
    val metadataReader: DocumentMetadataReader by lazy { DocumentMetadataReader(app) }

    val fileRepository: FileRepository by lazy {
        FileRepository(app, database.documentDao(), metadataReader, uriResolver)
    }

    val bookmarkRepository: BookmarkRepository by lazy {
        BookmarkRepository(database.bookmarkDao(), uriResolver)
    }

    val annotationRepository: AnnotationRepository by lazy {
        AnnotationRepository(database.annotationDao())
    }

    val bitmapCache: PageBitmapCache by lazy { PageBitmapCache() }
    val passwordStore: PdfPasswordStore by lazy { PdfPasswordStore() }
    val pdfWriter: PdfWriter by lazy { PdfWriter(app, passwordStore) }
    val officeAndTextProcessor: OfficeAndTextProcessor by lazy { OfficeAndTextProcessor(app) }
    val shareHelper: ShareHelper by lazy { ShareHelper(app) }

    fun createRenderEngine(): PdfRenderEngine = PdfRenderEngine(app, bitmapCache, passwordStore)
}

class SaWLimApp : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        installCrashDiagnosticLogger()
        if (BuildConfig.DEBUG) {
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy.Builder()
                    .detectDiskReads()
                    .detectDiskWrites()
                    .detectNetwork()
                    .penaltyLog()
                    .build()
            )
            StrictMode.setVmPolicy(
                StrictMode.VmPolicy.Builder()
                    .detectLeakedClosableObjects()
                    .penaltyLog()
                    .build()
            )
        }
        container = AppContainer(this)
        PdfNotificationHelper.ensureChannel(this)
        appScope.launch {
            PdfBoxInitializer.ensureInitialized(applicationContext)
        }
    }

    private fun installCrashDiagnosticLogger() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                com.example.util.AppLogger.e("Uncaught exception on ${thread.name}", throwable)
                val logFile = java.io.File(filesDir, "last_crash.log")
                logFile.writeText(
                    "Thread: ${thread.name}\nTime: ${System.currentTimeMillis()}\n" +
                        android.util.Log.getStackTraceString(throwable)
                )
            }
            previous?.uncaughtException(thread, throwable)
        }
    }
}
