package dev.cellularmonitor.core.root

import com.topjohnwu.superuser.Shell

internal class RootUnavailableException : Exception("Root access unavailable")

internal fun requireRootShell(): Shell {
    val shell = Shell.getShell()
    if (!shell.isRoot) throw RootUnavailableException()
    return shell
}
