package dev.cellularmonitor.core.root

import android.content.Intent
import android.os.ParcelFileDescriptor
import com.topjohnwu.superuser.ipc.RootService
import dev.cellularmonitor.IReaderService
import java.io.File

class ReaderRootService : RootService() {
    private val executable by lazy { File(applicationInfo.nativeLibraryDir, "libnrreader.so") }
    private val nas by lazy { SharedReader(executable, "nas") }
    private val dciReader by lazy { SharedReader(executable, "dci") }

    private val binder = object : IReaderService.Stub() {
        override fun open(dci: Boolean, output: ParcelFileDescriptor) =
            (if (dci) dciReader else nas).open(output)
    }

    override fun onBind(intent: Intent) = binder as android.os.IBinder

    override fun onDestroy() {
        nas.close()
        dciReader.close()
        super.onDestroy()
    }
}
