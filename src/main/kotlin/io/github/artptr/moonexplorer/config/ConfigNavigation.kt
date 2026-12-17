package io.github.artptr.moonexplorer.config

import com.intellij.openapi.application.EDT
import com.intellij.openapi.application.ReadConstraint
import com.intellij.openapi.application.constrainedReadAction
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
import io.github.artptr.moonexplorer.model.isYamlFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Starts to open [target] on a background thread and gives the coroutine. Refer to [openConfigFile]. */
internal fun openConfigTarget(project: Project, target: SourceFile): Job =
    project.service<MoonTasksService>().scope.launch { openConfigFile(project, target) }

/**
 * Opens [target] in the editor. If [SourceFile.taskId] is not null, the editor shows the task key. Refer to [taskKeyOffset].
 * If the function does not find the key, the editor shows the first line.
 *
 * This is the only function that opens a configuration file at a task key. **Jump to Source**, the hints, and the inheritance icons use it.
 * Thus they open the same line for a task key. **Go to Declaration** gives PSI elements to the IDE. It finds these elements with
 * the same converter. Refer to [taskKeyElement].
 *
 * The paths come from the last successful load. If the file is now missing or is a directory, the function does nothing.
 */
internal suspend fun openConfigFile(project: Project, target: SourceFile) {
    val file = withContext(Dispatchers.IO) { LocalFileSystem.getInstance().refreshAndFindFileByNioFile(target.path) }
        ?.takeUnless { it.isDirectory } ?: return
    // The read action starts after the IDE commits the documents. Thus the PSI contains the changes that the user typed.
    val offset = target.taskId?.let { taskId ->
        constrainedReadAction(ReadConstraint.withDocumentsCommitted(project)) { taskKeyOffset(project, file, taskId) }
    } ?: 0
    withContext(Dispatchers.EDT) {
        OpenFileDescriptor(project, file, offset).navigate(true)
    }
}

/**
 * Gives the offset of the task key [taskId] in [file], or null if the function does not find the key.
 * Call this function in a read action, after the IDE commits the documents.
 * If a converter can read the file, only the converter finds the key. Thus the editor shows the same key as the hints,
 * the inheritance icons, and the run icons.
 *
 * If no converter can read a YAML file, the function does a text search in the document.
 * For example, no converter reads YAML if the YAML plugin is not active. The text search finds keys only in YAML. Thus the function
 * does not search a file in a different format.
 */
private fun taskKeyOffset(project: Project, file: VirtualFile, taskId: String): Int? {
    val psiFile = PsiManager.getInstance(project).findFile(file)
    val syntax = psiFile?.let(::configSyntax)
    if (syntax != null) return syntax.findTaskKey(taskId)?.element?.textOffset
    if (!isYamlFile(file.toNioPath())) return null
    return FileDocumentManager.getInstance().getDocument(file)?.immutableCharSequence?.let { findTaskKeyOffset(it, taskId) }
}
