package me.rerere.rikkahub.ui.pages.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingConfig
import androidx.paging.Pager
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.map
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import me.rerere.rikkahub.data.db.entity.GenMediaEntity
import me.rerere.rikkahub.data.files.FilesManager
import me.rerere.rikkahub.data.repository.GenMediaRepository
import java.io.File

/** One Library item: a generated image or video resolved to an absolute file path. */
data class LibraryMedia(
    val id: Int,
    val prompt: String,
    val filePath: String,
    val timestamp: Long,
    val model: String,
    val isVideo: Boolean,
)

/**
 * Backs the Library screen: the single paged stream of generated media (images, image
 * edits and videos) from [GenMediaRepository], resolved to absolute paths the same way
 * the image and video generation pages do.
 */
class LibraryVM(
    private val genMediaRepository: GenMediaRepository,
    private val filesManager: FilesManager,
) : ViewModel() {

    private val pager = Pager(
        config = PagingConfig(pageSize = 20, enablePlaceholders = false),
        pagingSourceFactory = { genMediaRepository.getAllMedia() },
    )

    val media: Flow<PagingData<LibraryMedia>> = pager.flow
        .map { pagingData -> pagingData.map { entity -> entity.toLibraryMedia() } }
        .cachedIn(viewModelScope)

    fun delete(id: Int) {
        viewModelScope.launch {
            val entity = genMediaRepository.getAllMediaList().firstOrNull { it.id == id } ?: return@launch
            val prefix = if (entity.type == GenMediaEntity.TYPE_VIDEO_GENERATION) "videos/" else "images/"
            val dir = if (entity.type == GenMediaEntity.TYPE_VIDEO_GENERATION) filesManager.getVideosDir() else filesManager.getImagesDir()
            runCatching { File(dir, entity.path.removePrefix(prefix)).delete() }
            genMediaRepository.deleteMedia(id)
        }
    }

    private fun GenMediaEntity.toLibraryMedia(): LibraryMedia {
        val isVideo = type == GenMediaEntity.TYPE_VIDEO_GENERATION
        val dir = if (isVideo) filesManager.getVideosDir() else filesManager.getImagesDir()
        val prefix = if (isVideo) "videos/" else "images/"
        return LibraryMedia(
            id = id,
            prompt = prompt,
            filePath = File(dir, path.removePrefix(prefix)).absolutePath,
            timestamp = createAt,
            model = modelId,
            isVideo = isVideo,
        )
    }
}
