package com.molihuan.hlbmerge.ui.screen.path.select.component

import android.os.Environment
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.molihuan.hlbmerge.service.copy.ShizukuFileCopy
import com.molihuan.hlbmerge.utils.ShizukuUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun FolderChooserDialog(
    onDirPathSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var currentDir by remember {
        mutableStateOf(Environment.getExternalStorageDirectory().absolutePath.trimEnd('/'))
    }
    var dirs by remember { mutableStateOf<List<String>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }

    // Shizuku 可用时通过 Shizuku 用户服务列目录，才能进入 Android/data 等受限目录
    val useShizuku = remember { ShizukuUtils.isShizukuAvailableAndHasPermission() }
    val shizukuCopy = remember { if (useShizuku) ShizukuFileCopy.instance else null }

    // 快捷入口：内部存储 + 外置存储卡（TF 卡）根目录
    val storageRoots = remember {
        val roots = mutableListOf<String>()
        roots.add(Environment.getExternalStorageDirectory().absolutePath.trimEnd('/'))
        try {
            context.getExternalFilesDirs(null).forEach { dir ->
                val p = dir?.absolutePath ?: return@forEach
                val index = p.indexOf("/Android/")
                if (index > 0) {
                    val root = p.substring(0, index).trimEnd('/')
                    if (!roots.contains(root)) {
                        roots.add(root)
                    }
                }
            }
        } catch (_: Exception) {
        }
        roots
    }

    LaunchedEffect(currentDir, reload, useShizuku) {
        loading = true
        error = null
        val result = withContext(Dispatchers.IO) {
            runCatching {
                var names: List<String>? = null
                if (useShizuku && shizukuCopy != null) {
                    val shizukuResult = shizukuCopy.listDirs(currentDir)
                    if (shizukuResult.isSuccess) {
                        names = shizukuResult.getOrThrow()
                    }
                }
                if (names == null) {
                    // 无 Shizuku 时退化为 App 自身文件接口
                    val dir = File(currentDir)
                    if (!dir.exists()) {
                        throw IllegalStateException("目录不存在")
                    }
                    if (!dir.isDirectory) {
                        throw IllegalStateException("不是文件夹")
                    }
                    val files = dir.listFiles()
                        ?: throw IllegalStateException("无法读取该目录，请开启 Shizuku 授权后重试")
                    names = files.filter { it.isDirectory }.map { it.name }.sorted()
                }
                names
            }
        }
        result.onSuccess {
            dirs = it
            loading = false
        }.onFailure {
            dirs = emptyList()
            error = it.message ?: "读取目录失败"
            loading = false
        }
    }

    val parentDir = remember(currentDir) { File(currentDir).parent?.trimEnd('/') }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = "选择文件夹") },
        text = {
            Column {
                Text(
                    text = "当前目录",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = currentDir,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                // 快捷跳转：内部存储 / 存储卡
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    storageRoots.forEachIndexed { index, root ->
                        val label = if (index == 0) {
                            "内部存储"
                        } else {
                            "存储卡 ${root.substringAfterLast('/')}"
                        }
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer)
                                .clickable {
                                    currentDir = root
                                    reload++
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

                LazyColumn(modifier = Modifier.height(300.dp)) {
                    if (parentDir != null && parentDir.isNotEmpty()) {
                        item(key = "__parent__") {
                            Text(
                                text = ".. (上一级)",
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        currentDir = parentDir
                                        reload++
                                    }
                                    .padding(8.dp)
                            )
                        }
                    }

                    if (loading) {
                        item(key = "__loading__") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                Text(
                                    text = "正在读取目录...",
                                    modifier = Modifier.padding(start = 8.dp),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    } else if (error != null) {
                        item(key = "__error__") {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text(
                                    text = error ?: "",
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                TextButton(onClick = { reload++ }) {
                                    Text("重试")
                                }
                            }
                        }
                    } else if (dirs.isEmpty()) {
                        item(key = "__empty__") {
                            Text(
                                text = "（没有子文件夹）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }

                    items(dirs, key = { it }) { name ->
                        val nextPath = if (currentDir == "/") "/$name" else "$currentDir/$name"
                        Text(
                            text = name,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    currentDir = nextPath
                                    reload++
                                }
                                .padding(8.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onDirPathSelected(currentDir) }) {
                Text("选择")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}
