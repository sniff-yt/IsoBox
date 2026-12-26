package com.isobox.vm

import android.app.Application
import com.isobox.vm.data.VmRepository
import com.isobox.vm.engine.AlpineRootfsManager
import com.isobox.vm.engine.DiskManager
import com.isobox.vm.engine.FirmwareInstaller
import com.isobox.vm.engine.IsoDownloader
import com.isobox.vm.service.VmProcessManager

class IsoBoxApp : Application() {
    lateinit var repository: VmRepository
        private set
    lateinit var diskManager: DiskManager
        private set
    lateinit var processManager: VmProcessManager
        private set
    lateinit var isoDownloader: IsoDownloader
        private set
    lateinit var alpineManager: AlpineRootfsManager
        private set

    override fun onCreate() {
        super.onCreate()
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                java.io.File(filesDir, "last_crash.txt").writeText(
                    "Thread: ${thread.name}\n${throwable.stackTraceToString()}",
                    Charsets.UTF_8,
                )
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
        FirmwareInstaller.ensureBundledFirmwareInstalled(this)
        alpineManager = AlpineRootfsManager(this)
        Thread { alpineManager.ensureInstalled() }.start()
        repository = VmRepository(this)
        diskManager = DiskManager(this)
        processManager = VmProcessManager(this)
        isoDownloader = IsoDownloader(this)
    }
}
