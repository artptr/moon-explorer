package io.github.artptr.moonexplorer.config

import com.intellij.openapi.application.EDT
import com.intellij.openapi.application.readAction
import com.intellij.openapi.components.service
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiManager
import io.github.artptr.moonexplorer.model.MoonTasksService
import io.github.artptr.moonexplorer.model.SourceFile
import io.github.artptr.moonexplorer.model.findTaskKeyOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Starts to open [target] on a background thread. Refer to [openConfigFile]. */
internal fun openConfigTarget(project: Project, target: SourceFile) {
    project.service<MoonTasksService>().scope.launch { openConfigFile(project, target) }
}

/**
 * Opens [target] in the editor. If [SourceFile.taskId] is not null, the editor shows the task key. Refer to [taskKeyOffset].
 * If the function does not find the key, the editor shows the first line.
 * **Jump to Source**, the hints, and the gutter icons use this function. Thus they open the same line for a task key.
 * The paths come from the last successful load. If the file is now missing or is a directory, the function does nothing.
 */
internal suspend fun openConfigFile(project: Project, target: SourceFile) {
    val file = withContext(Dispatchers.IO) { LocalFileSystem.getInstance().refreshAndFindFileByNioFile(target.path) }
        ?.takeUnless { it.isDirectory } ?: return
    val offset = target.taskId?.let { taskId -> readAction { taskKeyOffset(project, file, taskId) } } ?: 0
    withContext(Dispatchers.EDT) {
        OpenFileDescriptor(project, file, offset).navigate(true)
    }
}

/**
 * Gives the offset of the task key [taskId] in [file], or null if the file does not contain the key. Call this function in a read action.
 * First, the function finds the key with the converter of the file. If the converter does not find the key, the function does a text search in the document.
 * The text search finds the key in these conditions:
 * - The YAML plugin is not active. Then no converter reads YAML.
 * - The user typed the key a short time before. The document contains the changes that the user did not save, but the PSI can be older.
 */
private fun taskKeyOffset(project: Project, file: VirtualFile, taskId: String): Int? =
    PsiManager.getInstance(project).findFile(file)?.let { taskKeyElement(it, taskId) }?.textOffset
        ?: FileDocumentManager.getInstance().getDocument(file)?.immutableCharSequence?.let { findTaskKeyOffset(it, taskId) }
