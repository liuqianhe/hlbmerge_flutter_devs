package com.molihuan.hlbmerge.service.copy

import android.content.ComponentName
import android.content.ServiceConnection
import android.os.IBinder
import com.molihuan.hlbmerge.BuildConfig
import com.molihuan.hlbmerge.service.IShizukuFileCopy
import com.molihuan.hlbmerge.service.IShizukuFileCopyCallback
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeout
import rikka.shizuku.Shizuku

class ShizukuFileCopy : BaseFileCopy {

    companion object {
        // 整个进程共用一个绑定，避免重复 bindUserService 导致后续调用超时
        val instance: ShizukuFileCopy by lazy { ShizukuFileCopy() }
    }

    private var mChannel = Channel<IShizukuFileCopy>(Channel.UNLIMITED)
    private var fileCopyService: IShizukuFileCopy? = null

    private val userServiceConnection = object : ServiceConnection {
        override fun onServiceConnected(
            name: ComponentName?,
            binder: IBinder?
        ) {
            if (binder != null && binder.pingBinder()) {
                val service = IShizukuFileCopy.Stub.asInterface(binder)
                fileCopyService = service
                mChannel.trySend(service)
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            fileCopyService = null
        }

    }

    private val userServiceArgs = Shizuku
        //被绑定的进程会在Shizuku权限下运行
        .UserServiceArgs(
            ComponentName(
                BuildConfig.APPLICATION_ID,
                ShizukuFileCopyUserService::class.java.name
            )
        )
        .daemon(false)
        .processNameSuffix(ShizukuFileCopy::class.java.simpleName)
        .debuggable(BuildConfig.DEBUG)
        .version(BuildConfig.VERSION_CODE)

    private fun bindService() {
        Shizuku.bindUserService(userServiceArgs, userServiceConnection)
    }

    @Throws(TimeoutCancellationException::class)
    suspend fun getService(): IShizukuFileCopy {
        fileCopyService?.let {
            if (it.asBinder().pingBinder()) {
                return it
            }
            fileCopyService = null
        }
        bindService()
        return withTimeout(6000) {
            mChannel.receive()
        }
    }

    //解绑
    fun unbindService() {
        try {
            fileCopyService = null
            Shizuku.unbindUserService(userServiceArgs, userServiceConnection, true)
        } catch (e: Throwable) {
            e.printStackTrace()
        }
    }

    /**
     * 通过 Shizuku 用户服务列出目录下的子目录名称
     */
    suspend fun listDirs(path: String): Result<List<String>> = runCatching {
        val service = getService()
        service.listDirs(path)?.toList() ?: emptyList()
    }

    override suspend fun copyFile(
        src: String,
        dest: String,
        includeRegex: String?,
        excludeRegex: String?,
        progressCallback: ((current: Long, total: Long) -> Unit)?,
        completeCallback: (() -> Unit)?,
        errorCallback: ((e: Exception) -> Unit)?
    ) {
        runCatching {
            val service = getService()
            service.copy(
                src,
                dest,
                includeRegex,
                excludeRegex,
                object : IShizukuFileCopyCallback.Stub() {
                    override fun onProgress(current: Long, total: Long) {
                        progressCallback?.invoke(current, total)
                    }

                    override fun onComplete() {
                        completeCallback?.invoke()
                    }

                    override fun onError(message: String?) {
                        errorCallback?.invoke(Exception(message))
                    }
                })
        }.onFailure {
            errorCallback?.invoke(Exception(it.message))
        }
    }

    override suspend fun zeroCopyFile(
        src: String,
        dest: String,
        includeRegex: String?,
        excludeRegex: String?,
        progressCallback: ((current: Long, total: Long) -> Unit)?,
        completeCallback: (() -> Unit)?,
        errorCallback: ((e: Exception) -> Unit)?
    ) {
        runCatching {
            val service = getService()
            service.zeroCopy(
                src,
                dest,
                includeRegex,
                excludeRegex,
                object : IShizukuFileCopyCallback.Stub() {
                    override fun onProgress(current: Long, total: Long) {
                        progressCallback?.invoke(current, total)
                    }

                    override fun onComplete() {
                        completeCallback?.invoke()
                    }

                    override fun onError(message: String?) {
                        errorCallback?.invoke(Exception(message))
                    }
                })
        }.onFailure {
            errorCallback?.invoke(Exception(it.message))
        }
    }
}