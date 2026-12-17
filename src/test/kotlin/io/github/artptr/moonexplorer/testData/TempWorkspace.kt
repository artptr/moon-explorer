package io.github.artptr.moonexplorer.testData

import com.intellij.openapi.Disposable
import com.intellij.openapi.util.io.FileUtil
import com.intellij.openapi.vfs.newvfs.impl.VfsRootAccess
import java.nio.file.Path

/**
 * Makes a new temporary directory with the name prefix [prefix] and gives its real path. The JVM deletes the directory when the tests complete.
 * The real path keeps the paths of the VFS and of the services the same, also if the temporary directory is a symbolic link.
 * For example, on macOS `/var` is a symbolic link to `/private/var`. The VFS permits access to the directory until [disposable] is disposed.
 */
fun tempWorkspace(prefix: String, disposable: Disposable): Path =
    FileUtil.createTempDirectory(prefix, null, true).toPath().toRealPath().also { VfsRootAccess.allowRootAccess(disposable, it.toString()) }
