package com.molihuan.hlbmerge.repository

import android.app.Application
import com.molihuan.hlbmerge.storage.LocalStorage
import com.molihuan.hlbmerge.storage.impl.mmkv.MMKVStorage
import com.molihuan.hlbmerge.ui.screen.path.select.PathSelectFunctionState
import com.molihuan.hlbmerge.utils.FileUtils
import java.io.File

object SettingsRepository {

    private val storage: LocalStorage by lazy {
        MMKVStorage
    }

    // 公共目录Downloads下的app根目录
    val appRootPathInDownload: String
        get() = buildString {
            append(FileUtils.externalStorageDownloadsPath)
            append(File.separator)
            append("HLB站缓存视频合并")
        }

    // 默认缓存拷贝Temp目录
    val defaultCacheCopyTempPath: String
        get() = buildString {
            append(appRootPathInDownload)
            append(File.separator)
            append("cacheCopyTempDir")
        }

    // 缓存拷贝/临时合成目录，可在设置中自定义（支持 TF 卡等路径）
    val cacheCopyTempPath: String
        get() {
            val custom = getCacheCopyTempDirPath()
            return if (custom.isNullOrBlank()) defaultCacheCopyTempPath else custom.trimEnd('/')
        }

    @JvmStatic
    fun init(context: Application) {
        storage.init(context)
    }

    private const val KEY_INPUT_CACHE_DIR_PATH = "inputCacheDirPath"

    //设置inputCacheDirPath
    @JvmStatic
    fun setInputCacheDirPath(inputCacheDirPath: String) {
        storage.saveValue(KEY_INPUT_CACHE_DIR_PATH, inputCacheDirPath)
    }

    //获取inputCacheDirPath
    @JvmStatic
    fun getInputCacheDirPath(): String? {
        val value = storage.loadValue<String>(KEY_INPUT_CACHE_DIR_PATH, "")
        if (value.isBlank()) {
            return null
        }
        return value
    }

    // ===== 临时文件目录（Flutter 与原生共用同一个 MMKV key） =====
    private const val KEY_CACHE_COPY_TEMP_DIR_PATH = "cacheCopyTempDirPath"

    @JvmStatic
    fun setCacheCopyTempDirPath(path: String?) {
        if (path.isNullOrBlank()) {
            storage.remove(KEY_CACHE_COPY_TEMP_DIR_PATH)
        } else {
            storage.saveValue(KEY_CACHE_COPY_TEMP_DIR_PATH, path)
        }
    }

    @JvmStatic
    fun getCacheCopyTempDirPath(): String? {
        val value = storage.loadValue<String>(KEY_CACHE_COPY_TEMP_DIR_PATH, "")
        if (value.isBlank()) {
            return null
        }
        return value
    }

    // ===== 缓存源目录（Android/data 受限目录或自定义目录） =====
    private const val KEY_SOURCE_CACHE_DIR_PATH = "androidSourceCacheDirPath"

    @JvmStatic
    fun setSourceCacheDirPath(path: String?) {
        if (path.isNullOrBlank()) {
            storage.remove(KEY_SOURCE_CACHE_DIR_PATH)
        } else {
            storage.saveValue(KEY_SOURCE_CACHE_DIR_PATH, path)
        }
    }

    @JvmStatic
    fun getSourceCacheDirPath(): String? {
        val value = storage.loadValue<String>(KEY_SOURCE_CACHE_DIR_PATH, "")
        if (value.isNotBlank()) {
            return value.trimEnd('/')
        }
        // 兼容旧版本未保存源目录的情况
        val packageName = getAndroidInputCachePackageName()
        if (!packageName.isNullOrBlank()) {
            return "${FileUtils.androidDataPath}/$packageName/download"
        }
        return null
    }

    // ===== 自定义缓存目录（用户手选的路径，用于界面回显） =====
    private const val KEY_CUSTOM_INPUT_CACHE_DIR_PATH = "androidCustomInputCacheDirPath"

    @JvmStatic
    fun setCustomInputCacheDirPath(path: String?) {
        if (path.isNullOrBlank()) {
            storage.remove(KEY_CUSTOM_INPUT_CACHE_DIR_PATH)
        } else {
            storage.saveValue(KEY_CUSTOM_INPUT_CACHE_DIR_PATH, path)
        }
    }

    @JvmStatic
    fun getCustomInputCacheDirPath(): String? {
        val value = storage.loadValue<String>(KEY_CUSTOM_INPUT_CACHE_DIR_PATH, "")
        if (value.isBlank()) {
            return null
        }
        return value
    }

    //获取默认的输出路径
    @JvmStatic
    fun getDefaultOutputDirPath(): String {
        val finalPath = appRootPathInDownload + File.separator + "outputDir"
        return finalPath
    }

    private const val KEY_OUTPUT_DIR_PATH = "outputDirPath"

    //获取输入路径
    @JvmStatic
    fun getOutputDirPath(): String {
        val value = storage.loadValue(KEY_OUTPUT_DIR_PATH, "")
        if (value.isBlank()) {
            return getDefaultOutputDirPath()
        }

        return value
    }

    private const val KEY_ANDROID_INPUT_CACHE_PACKAGE_NAME = "androidInputCachePackageName"

    //安卓读取InputCache packageName
    @JvmStatic
    fun setAndroidInputCachePackageName(packageName: String) {
        storage.saveValue(KEY_ANDROID_INPUT_CACHE_PACKAGE_NAME, packageName)
    }

    @JvmStatic
    fun getAndroidInputCachePackageName(): String? {
        val value = storage.loadValue<String>(KEY_ANDROID_INPUT_CACHE_PACKAGE_NAME, "")
        if (value.isBlank()) {
            return null
        }
        return value
    }

    //安卓解析缓存数据权限 parseCacheDataPermission
    private const val KEY_ANDROID_PARSE_CACHE_DATA_PERMISSION =
        "androidParseCacheDataPermission"

    @JvmStatic
    fun setAndroidParseCacheDataPermission(type: PathSelectFunctionState) {
        storage.saveValue(KEY_ANDROID_PARSE_CACHE_DATA_PERMISSION, type.title)
    }

    @JvmStatic
    fun getAndroidParseCacheDataPermission(): PathSelectFunctionState {
        val type = storage.loadValue(KEY_ANDROID_PARSE_CACHE_DATA_PERMISSION, "")
        return when (type) {
            PathSelectFunctionState.HasReadWritePermission.title -> {
                PathSelectFunctionState.HasReadWritePermission
            }

            PathSelectFunctionState.HasReadWriteUriPermission.title -> {
                PathSelectFunctionState.HasReadWriteUriPermission
            }

            PathSelectFunctionState.HasReadWriteShizukuPermission.title -> {
                PathSelectFunctionState.HasReadWriteShizukuPermission
            }

            else -> {
                PathSelectFunctionState.NoReadWritePermission
            }
        }
    }

    /**
     * 清空缓存选择相关状态（不删除磁盘上的临时文件）
     */
    @JvmStatic
    fun clearInputCacheSelection() {
        setInputCacheDirPath("")
        setSourceCacheDirPath(null)
        setCustomInputCacheDirPath(null)
        setAndroidInputCachePackageName("")
        setAndroidParseCacheDataPermission(PathSelectFunctionState.NoReadWritePermission)
    }
}
