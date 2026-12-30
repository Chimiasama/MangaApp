package com.example.data.synopsis

import android.content.Context
import androidx.work.*
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.IOException

enum class TranslationModelStatus { CHECKING, MISSING, WAITING, DOWNLOADING, READY, FAILED }
data class TranslationModelUiState(val status: TranslationModelStatus = TranslationModelStatus.CHECKING, val error: String? = null)
class TranslationModelRequiredException : IOException("Baixe o tradutor de inglês para português para ler esta sinopse.")

internal interface TranslationModelBackend {
    suspend fun isReady(): Boolean
    suspend fun download()
}
/** English is the ML Kit pivot; only the Portuguese model must be stored for EN → PT. */
internal class MlKitTranslationModels : TranslationModelBackend {
    override suspend fun isReady(): Boolean {
        if (cachedPortugueseReady) return true
        val manager = RemoteModelManager.getInstance()
        val direct = runCatching {
            manager.isModelDownloaded(TranslateRemoteModel.Builder(TranslateLanguage.PORTUGUESE).build()).awaitSynopsis()
        }.getOrDefault(false)
        if (direct) {
            cachedPortugueseReady = true
            return true
        }
        // Fallback: some Play Services / ML Kit builds lag on single-model queries right after download.
        val fromList = runCatching {
            manager.getDownloadedModels(TranslateRemoteModel::class.java).awaitSynopsis()
                .any { it.language == TranslateLanguage.PORTUGUESE }
        }.getOrDefault(false)
        if (fromList) cachedPortugueseReady = true
        return fromList
    }
    override suspend fun download() {
        val translator = Translation.getClient(TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.ENGLISH).setTargetLanguage(TranslateLanguage.PORTUGUESE).build())
        try {
            translator.downloadModelIfNeeded(DownloadConditions.Builder().build()).awaitSynopsis()
            cachedPortugueseReady = true
        } finally { translator.close() }
    }
    companion object {
        @Volatile private var cachedPortugueseReady: Boolean = false
        internal fun resetCacheForTests() { cachedPortugueseReady = false }
    }
}

interface TranslationModelController {
    val state: Flow<TranslationModelUiState>
    fun download()
    fun refresh()
}

@OptIn(ExperimentalCoroutinesApi::class)
class PersistentTranslationModels(context: Context) : TranslationModelController {
    private val work = WorkManager.getInstance(context.applicationContext)
    private val refreshes = MutableStateFlow(0L)
    override val state = combine(work.getWorkInfosForUniqueWorkFlow(WORK_NAME), refreshes) { infos, _ -> infos }
        .mapLatest { infos ->
            try {
                val ready = withTimeoutOrNull(15_000) { MlKitTranslationModels().isReady() }
                val succeededPreviously = infos.any { it.state == WorkInfo.State.SUCCEEDED }
                when {
                    ready == true -> translationModelState(true, infos.map { it.state })
                    ready == null && succeededPreviously -> TranslationModelUiState(TranslationModelStatus.READY)
                    ready == null -> TranslationModelUiState(TranslationModelStatus.FAILED, "A verificação do tradutor demorou demais. Tente novamente.")
                    else -> translationModelState(false, infos.map { it.state }, infos.firstNotNullOfOrNull { it.outputData.getString(ERROR) })
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                android.util.Log.w("TranslationModels", "Falha ao verificar o tradutor", error)
                TranslationModelUiState(TranslationModelStatus.FAILED, "Não foi possível verificar o tradutor. Tente novamente.")
            }
        }.onStart { emit(TranslationModelUiState()) }.flowOn(Dispatchers.IO)
    override fun download() {
        work.enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<TranslationModelDownloadWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .addTag(WORK_NAME).build())
        refresh()
    }
    override fun refresh() { refreshes.update { it + 1 } }
    companion object {
        const val WORK_NAME = "translation_english_portuguese_v1"
        const val ERROR = "translation_model_error"
    }
}

internal fun translationModelState(ready: Boolean, work: List<WorkInfo.State>, error: String? = null): TranslationModelUiState = when {
    ready -> TranslationModelUiState(TranslationModelStatus.READY)
    WorkInfo.State.RUNNING in work -> TranslationModelUiState(TranslationModelStatus.DOWNLOADING)
    work.any { it == WorkInfo.State.ENQUEUED || it == WorkInfo.State.BLOCKED } -> TranslationModelUiState(TranslationModelStatus.WAITING)
    WorkInfo.State.FAILED in work -> TranslationModelUiState(TranslationModelStatus.FAILED, error ?: "O download não foi concluído. Confira a conexão e tente novamente.")
    else -> TranslationModelUiState(TranslationModelStatus.MISSING)
}

internal suspend fun prepareTranslationModels(backend: TranslationModelBackend) {
    if (!backend.isReady()) backend.download()
    if (!backend.isReady()) throw IOException("O modelo não ficou disponível após o download.")
}

/** Only a user tap schedules this work. Closing a screen does not cancel the model download. */
class TranslationModelDownloadWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = try {
        withTimeout(8 * 60_000L) { prepareTranslationModels(MlKitTranslationModels()) }
        Result.success()
    } catch (timeout: TimeoutCancellationException) {
        Result.failure(workDataOf(PersistentTranslationModels.ERROR to "O download demorou demais. Confira a conexão e tente novamente."))
    } catch (cancelled: CancellationException) { throw cancelled }
    catch (error: Exception) {
        android.util.Log.w("TranslationModels", "Falha ao baixar o tradutor", error)
        Result.failure(workDataOf(PersistentTranslationModels.ERROR to "Não foi possível baixar o tradutor. Confira a conexão e tente novamente."))
    }
}
