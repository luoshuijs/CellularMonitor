package dev.cellularmonitor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.cellularmonitor.data.repository.MeasurementRepository
import dev.cellularmonitor.ui.screen.MonitorScreen
import dev.cellularmonitor.ui.screen.localizedContext
import java.io.File

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) =
        super.attachBaseContext(localizedContext(newBase))

    private val repository by lazy {
        MeasurementRepository(
            this,
            File(applicationInfo.nativeLibraryDir, "libnrreader.so")
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { MonitorScreen(repository) }
    }

    override fun onStart() {
        super.onStart()
        repository.start()
    }

    override fun onStop() {
        repository.close()
        super.onStop()
    }
}

