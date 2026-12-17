package io.github.artptr.moonexplorer.testData

import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager
import com.intellij.psi.util.PsiTreeUtil
import java.nio.file.Path

/** Gives the virtual file of the file [path] on the disk. The function refreshes the VFS for this file. */
fun virtualFileAt(path: Path): VirtualFile = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(path) ?: error("No file $path")

/** Gives the PSI of the file [path] on the disk. */
fun Project.psiFileAt(path: Path): PsiFile = PsiManager.getInstance(this).findFile(virtualFileAt(path)) ?: error("No PSI for $path")

/** Gives the leaf elements of the file, in the sequence of the text. The IDE attaches the gutter icons to leaf elements. */
fun PsiFile.leaves(): List<PsiElement> = PsiTreeUtil.collectElements(this) { it.firstChild == null }.toList()
