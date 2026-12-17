package com.molihuan.hlbmerge.pigeon.impl

import NativeApis
import NativePageParams
import TupleBool
import TupleStr
import android.app.Activity
import android.os.Handler
import android.os.Looper
import com.hjq.permissions.OnPermissionCallback
import com.hjq.permissions.XXPermissions
import com.hjq.permissions.permission.PermissionLists
import com.hjq.permissions.permission.base.IPermission
import com.molihuan.commonmodule.tool.FileTool
import com.molihuan.commonmodule.tool.ToastTool
import com.molihuan.hlbmerge.AndroidActivity
import com.molihuan.hlbmerge.App
import com.molihuan.hlbmerge.repository.SettingsRepository
import com.molihuan.hlbmerge.service.copy.DocumentFileCopy
import com.molihuan.hlbmerge.service.copy.ShizukuFileCopy
import com.molihuan.hlbmerge.utils.FileUtils
import com.molihuan.hlbmerge.utils.ShizukuUtils
import com.molihuan.hlbmerge.utils.UriUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import timber.log.Timber
import java.io.File


class NativeApisImpl(
    private val activity: Activity,
    private val coroutineScope: CoroutineScope
) :
    NativeApis {
    override fun goNativePage(router: String, params: NativePageParams?): TupleBool {
        AndroidActivity.go(activity)
        return TupleBool.success()
    }

    override fun hasReadWritePermission(): TupleBool {
        val grantedPermission = XXPermissions.isGrantedPermission(
            activity,
            PermissionLists.getManageExternalStoragePermission()
        )
        return if (grantedPermission) {
            TupleBool.success()
        } else {
            TupleBool.fail("没有读写权限")
        }
    }

    override fun grantReadWritePermission(callback: (Result<TupleBool>) -> Unit) {
        XXPermissions.with(activity)
            .permission(PermissionLists.getManageExternalStoragePermission())
            // 设置不触发错误检测机制（局部设置）
            //.unchecked()
            .request(object : OnPermissionCallback {
                override fun onPermissionResult(
                    grantedList: MutableList<IPermission>,
                    deniedList: MutableList<IPermission>
                ) {
                    val allGranted = deniedList.isEmpty()
                    if (!allGranted) {
                        // 判断请求失败的权限是否被用户勾选了不再询问的选项
                        val doNotAskAgain =
                            XXPermissions.isDoNotAskAgainPermissions(activity, deniedList)
                        // 在这里处理权限请求失败的逻辑
                        if (doNotAskAgain) {
                            ToastTool.toast("申请读写权限被永久拒绝,请手动授权权限")
                            XXPermissions.startPermissionActivity(activity)
                            return
                        }
                        postResult(callback, Result.success(TupleBool.fail("没有读写权限")))
                        return
                    }
                    // 在这里处理权限请求成功的逻辑
                    postResult(callback, Result.success(TupleBool.success()))

                }
            })
    }

    override fun getExternalStorageRootPath(): TupleStr {
        val path = FileUtils.externalStorageRootPath
        return if (path.isNotEmpty()) {
            TupleStr.success(path)
        } else {
            TupleStr.fail("获取存储根目录失败")
        }
    }

    override fun getDefaultOutputDirPath(): TupleStr {
        try {
            // 这是获取公共下载目录的标准方法
            val finalPath = SettingsRepository.getDefaultOutputDirPath()
            return TupleStr.success(finalPath)
        } catch (e: Exception) {
            e.printStackTrace()
        }

        return TupleStr.fail("获取默认输出目录失败")
    }


    private val mainHandler = Handler(Looper.getMainLooper())

    // 统一在主线程回调 Flutter，避免 Binder 线程直接 reply 导致回调丢失/异常
    private fun postResult(callback: (Result<TupleBool>) -> Unit, result: Result<TupleBool>) {
        mainHandler.post { callback.invoke(result) }
    }

    private enum class CopyMode {
        //Shizuku 授权复制
        SHIZUKU,

        //Document Uri 授权复制
        DOCUMENT,

        //App 自身可直接读写（如 TF 卡/公共目录）
        LOCAL
    }

    private fun chooseCopyMode(sourceRoot: String): CopyMode {
        if (FileUtils.isRestrictedAndroidDataPath(sourceRoot)) {
            if (ShizukuUtils.isShizukuAvailableAndHasPermission()) {
                return CopyMode.SHIZUKU
            }
            if (UriUtils.hasUriPermission(App.context, sourceRoot).first != null) {
                return CopyMode.DOCUMENT
            }
            throw IllegalStateException("读取 Android/data 需要 Shizuku 授权或 Uri 授权")
        }
        return CopyMode.LOCAL
    }

    //App 自身可直接读写的目录复制（递归，可过滤文件）
    private fun copyLocal(src: File, dest: File, include: Regex?, exclude: Regex?) {
        if (src.isDirectory) {
            if (!dest.exists()) dest.mkdirs()
            src.listFiles()?.forEach { child ->
                copyLocal(child, File(dest, child.name), include, exclude)
            }
            return
        }
        val name = src.name
        if (exclude != null && exclude.matches(name)) return
        if (include != null && !include.matches(name)) return
        dest.parentFile?.mkdirs()
        if (dest.exists()) dest.delete()
        src.inputStream().use { input ->
            dest.outputStream().use { output ->
                input.copyTo(output)
            }
        }
    }

    private fun normalizeSlash(sufPathParam: String): String {
        return if (sufPathParam.startsWith(File.separator)) {
            sufPathParam
        } else {
            File.separator + sufPathParam
        }
    }

    override fun copyCacheAudioVideoFile(
        sufPathParam: String,
        callback: (Result<TupleBool>) -> Unit
    ) {
        val sufPath = normalizeSlash(sufPathParam)

        val sourceRoot = SettingsRepository.getSourceCacheDirPath()
        val parseRoot = SettingsRepository.getInputCacheDirPath()
        if (sourceRoot.isNullOrBlank() || parseRoot.isNullOrBlank()) {
            postResult(callback, Result.success(TupleBool.fail("缓存目录未设置")))
            return
        }
        val normalizedSource = sourceRoot.trimEnd('/')
        val normalizedParse = parseRoot.trimEnd('/')

        //直接读取源文件模式：Flutter/FFmpeg 可以直接访问源目录，无需复制
        if (normalizedSource == normalizedParse) {
            postResult(callback, Result.success(TupleBool.success()))
            return
        }

        val srcPath = normalizedSource + sufPath
        val targetPath = normalizedParse + sufPath
        Timber.d("copyCacheAudioVideoFile: $srcPath -> $targetPath")

        coroutineScope.launch(Dispatchers.IO) {
            try {
                when (chooseCopyMode(normalizedSource)) {
                    CopyMode.SHIZUKU -> {
                        ShizukuFileCopy.instance.copyFile(
                            srcPath,
                            targetPath,
                            includeRegex = ".*\\.(m4s|blv)$",
                            completeCallback = {
                                postResult(callback, Result.success(TupleBool.success()))
                            },
                            errorCallback = {
                                postResult(callback, Result.success(TupleBool.fail(it.message ?: "未知错误")))
                            }
                        )
                    }

                    CopyMode.DOCUMENT -> {
                        DocumentFileCopy().copyFile(
                            srcPath,
                            targetPath,
                            includeRegex = ".*\\.(m4s|blv)$",
                            completeCallback = {
                                postResult(callback, Result.success(TupleBool.success()))
                            },
                            errorCallback = {
                                postResult(callback, Result.success(TupleBool.fail(it.message ?: "未知错误")))
                            }
                        )
                    }

                    CopyMode.LOCAL -> {
                        copyLocal(
                            File(srcPath),
                            File(targetPath),
                            include = Regex(".*\\.(m4s|blv)$"),
                            exclude = null
                        )
                        postResult(callback, Result.success(TupleBool.success()))
                    }
                }
            } catch (e: Exception) {
                Timber.e(e)
                postResult(callback, Result.success(TupleBool.fail(e.message ?: "未知错误")))
            }
        }
    }

    override fun copyCacheStructureFile(callback: (Result<TupleBool>) -> Unit) {
        val sourceRoot = SettingsRepository.getSourceCacheDirPath()
        val parseRoot = SettingsRepository.getInputCacheDirPath()
        if (sourceRoot.isNullOrBlank()) {
            postResult(callback, Result.success(TupleBool.fail("请选择缓存来源app或目录")))
            return
        }
        if (parseRoot.isNullOrBlank()) {
            postResult(callback, Result.success(TupleBool.fail("缓存解析目录未设置")))
            return
        }
        val normalizedSource = sourceRoot.trimEnd('/')
        val normalizedParse = parseRoot.trimEnd('/')

        //直接读取源文件模式：无需复制结构
        if (normalizedSource == normalizedParse) {
            postResult(callback, Result.success(TupleBool.success()))
            return
        }

        coroutineScope.launch(Dispatchers.IO) {
            try {
                //先删除拷贝缓存临时目录
                FileTool.deleteAllFiles(normalizedParse)
                File(normalizedParse).mkdirs()

                when (chooseCopyMode(normalizedSource)) {
                    CopyMode.SHIZUKU -> {
                        ShizukuFileCopy.instance.zeroCopyFile(
                            normalizedSource,
                            normalizedParse,
                            excludeRegex = ".*\\.(m4s|blv)$",
                            completeCallback = {
                                postResult(callback, Result.success(TupleBool.success()))
                            },
                            errorCallback = {
                                postResult(callback, Result.success(TupleBool.fail(it.message ?: "未知错误")))
                            }
                        )
                    }

                    CopyMode.DOCUMENT -> {
                        DocumentFileCopy().zeroCopyFile(
                            normalizedSource,
                            normalizedParse,
                            excludeRegex = ".*\\.(m4s|blv)$",
                            completeCallback = {
                                postResult(callback, Result.success(TupleBool.success()))
                            },
                            errorCallback = {
                                postResult(callback, Result.success(TupleBool.fail(it.message ?: "未知错误")))
                            }
                        )
                    }

                    CopyMode.LOCAL -> {
                        copyLocal(
                            File(normalizedSource),
                            File(normalizedParse),
                            include = null,
                            exclude = Regex(".*\\.(m4s|blv)$")
                        )
                        postResult(callback, Result.success(TupleBool.success()))
                    }
                }
            } catch (e: Exception) {
                Timber.e(e)
                postResult(callback, Result.success(TupleBool.fail(e.message ?: "未知错误")))
            }
        }
    }

    override fun notifyExportComplete(callback: (Result<TupleBool>) -> Unit) {
        //获取输出路径
        val outputDirPath = SettingsRepository.getOutputDirPath()
        FileUtils.refreshDirMediaStore(activity, outputDirPath)
        postResult(callback, Result.success(TupleBool.success()))
    }

}


fun TupleBool.Companion.success(msg: String = ""): TupleBool {
    return TupleBool(0, msg, true)
}

fun TupleBool.Companion.fail(msg: String, code: Long = -1): TupleBool {
    return TupleBool(code, msg, false)
}

fun TupleStr.Companion.success(data: String, msg: String = ""): TupleStr {
    return TupleStr(0, msg, data)
}

fun TupleStr.Companion.fail(msg: String, code: Long = -1): TupleStr {
    return TupleStr(code, msg, null)
}
