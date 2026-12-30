package com.example.ui.viewmodel

import com.example.data.local.DownloadEntity
import com.example.data.local.ProgressEntity
import com.example.data.local.SearchHistoryEntity
import com.example.data.network.model.MalRecommendationItem
import com.example.home.HomeQuickFilters
import com.example.home.HomeSection
import com.example.source.BrowseFilterRequest
import com.example.source.CatalogFilters
import com.example.source.ChapterModel
import com.example.source.GenreCarouselSection
import com.example.source.MangaModel
import com.example.source.MangaSource
import com.example.ui.reader.ReaderViewport

enum class BrowseFailure { OFFLINE, TIMEOUT, SOURCE }

data class DownloadQueueUiState(
    val mangaUrl: String = "",
    val isEnqueueing: Boolean = false,
    val error: String? = null
)

data class ExportZipUiState(
    val pendingChapters: List<DownloadEntity> = emptyList(),
    val suggestedFileName: String = "",
    val isExporting: Boolean = false,
    val exportedChapters: Int = 0,
    val totalChapters: Int = 0,
    val successMessage: String? = null,
    val errorMessage: String? = null
)

data class ConnectionDiagnosticState(val isRunning: Boolean = false, val report: String? = null)

data class FilterPreviewState(val request: BrowseFilterRequest? = null, val count: Int? = null)

data class BrowseUiState(
    val selectedSourceId: String = "all",
    val selectedGenre: String = "all",
    val selectedYearRange: String = "all",
    val selectedLanguage: String = "pt-br",
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    val mangaList: List<MangaModel> = emptyList(),
    val carouselSections: List<GenreCarouselSection> = emptyList(),
    val availableSources: List<MangaSource> = emptyList(),
    val searchHistory: List<SearchHistoryEntity> = emptyList(),
    val errorMessage: String? = null,
    val catalogFilters: CatalogFilters = CatalogFilters(),
    val failure: BrowseFailure? = null,
    val connectionDiagnostic: ConnectionDiagnosticState = ConnectionDiagnosticState(),
    val filterPreview: FilterPreviewState = FilterPreviewState(),
    val unclassifiedExcluded: Int = 0,
    val isNsfwEnabled: Boolean = false
)

data class HomeUiState(
    val sections: List<GenreCarouselSection> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null,
    val configurations: List<HomeSection> = emptyList(),
    val quickFilters: HomeQuickFilters = HomeQuickFilters(),
    val verificationUrl: String? = null
)

data class MangaDetailUiState(
    val manga: MangaModel? = null,
    val chapters: List<ChapterModel> = emptyList(),
    val isLoading: Boolean = false,
    val isFavorite: Boolean = false,
    val isMarkedRead: Boolean = false,
    val isNotInterested: Boolean = false,
    val readingProgress: ProgressEntity? = null,
    val malRecommendations: List<MalRecommendationItem> = emptyList(),
    val readChapterIds: Set<String> = emptySet(),
    val chapterError: String? = null,
    val chapterErrorDetails: String? = null,
    val chapterLanguage: String = "pt-br",
    val authorSuggestions: com.example.source.AuthorSuggestions = com.example.source.AuthorSuggestions(),
    val synopsis: com.example.data.synopsis.PortugueseSynopsis? = null,
    val synopsisLoading: Boolean = false,
    val synopsisError: String? = null,
    val needsTranslationModel: Boolean = false
)

data class ReaderUiState(
    val mangaUrl: String = "",
    val mangaTitle: String = "",
    val mangaCoverUrl: String = "",
    val sourceId: String = "",
    val currentChapter: ChapterModel? = null,
    val pages: List<String> = emptyList(),
    val currentPageIndex: Int = 0,
    val scrollOffset: Int = 0,
    val isLoading: Boolean = false,
    val chaptersList: List<ChapterModel> = emptyList(),
    val isOfflineDownloaded: Boolean = false,
    val bookmarkedPages: Set<Int> = emptySet(),
    val viewport: ReaderViewport? = null,
    val contentVersion: Long = 0,
    val pendingChapter: ChapterModel? = null,
    val verificationUrl: String? = null,
    val errorMessage: String? = null,
    val nextChapterFirstPages: List<String> = emptyList(),
    val historyRevision: Long = 0
)

internal data class BrowseSelection(
    val source: String = "all",
    val genre: String = "all",
    val year: String = "all",
    val language: String = "pt-br",
    val query: String = "",
    val classifications: CatalogFilters = CatalogFilters()
)

internal data class MangaData(
    val list: List<MangaModel>,
    val carousels: List<GenreCarouselSection>,
    val selection: BrowseSelection = BrowseSelection(),
    val error: String? = null,
    val failure: BrowseFailure? = null,
    val unclassified: Int = 0
)

internal fun normalizedBrowseQuery(query: String) = query.trim().replace(Regex("""\s+"""), " ")

fun matchesYearRange(year: Int?, rangeKey: String, description: String = ""): Boolean {
    if (rangeKey.isBlank() || rangeKey == "all") return true
    val actualYear = year ?: Regex("""(?i)(?:lançado|publicado|lançamento|publicação|published|released)\s*(?:no ano de|em|in|:)?\s*((?:19|20)\d{2})\b""")
        .find(description)?.groupValues?.get(1)?.toIntOrNull()
    if (rangeKey == "unknown" || rangeKey == "none") {
        return actualYear == null
    }
    if (actualYear == null) return false
    val parts = rangeKey.split("-")
    if (parts.size != 2) return true
    val startYear = parts[0].toIntOrNull() ?: return true
    val endYear = parts[1].toIntOrNull() ?: return true
    return actualYear in startYear..endYear
}
