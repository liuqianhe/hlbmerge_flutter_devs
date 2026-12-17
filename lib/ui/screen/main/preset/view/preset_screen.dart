import 'dart:io';

import 'package:file_picker/file_picker.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:hlbmerge/repository/settings_repository.dart';
import 'package:hlbmerge/ui/base/widgets/common_widget.dart';
import 'package:hlbmerge/ui/theme/app_theme.dart';
import 'package:hlbmerge/utils/str_util.dart';
import 'package:hlbmerge/utils/toast_util.dart';
import '../../../../../utils/platform_util.dart';
import '../provider/preset_provider.dart';
import '../provider/sync_preset_provider.dart';

class PresetScreen extends ConsumerWidget {
  const PresetScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final syncUiState = ref.watch(syncPresetProvider);
    final syncIntent = ref.read(syncPresetProvider.notifier);
    final uiState = ref.watch(presetProvider);
    final intent = ref.read(presetProvider.notifier);

    return Scaffold(
      appBar: AppBar(
        title: const Text("设置", style: TextStyle(fontWeight: FontWeight.bold)),
      ),
      body: ListView(
        children: [
          ListTile(
            title: const Text("开源地址 (点个赞)"),
            subtitle: const Text(openSourceUrl),
            onTap: () async {
              intent.goOpenSourceUrlPage();
            },
          ),
          ListTile(
            title: const Text("使用教程"),
            onTap: () async {
              intent.goTutorialUrlPage();
            },
          ),

          //输入缓存项设置
          ...runPlatform<List<Widget>>(
            orElse: () {
              return [];
            },
            onAndroid: () {
              return [
                ListTile(
                  title: const Text("缓存视频解析位置"),
                  onTap: () {
                    intent.goPathSelectScreen();
                  },
                ),
                const _TempDirTile(),
              ];
            },
            onOhos: () {
              return [
                ListTile(
                  title: const Text("缓存视频解析位置"),
                  onTap: () {
                    intent.pickInputCacheDirPath();
                  },
                ),
              ];
            },
            onIOS: () {
              return [
                ListTile(
                  title: const Text("缓存视频解析位置"),
                  onTap: () {
                    intent.pickInputCacheDirPath();
                  },
                ),
              ];
            },
          ),

          ListTile(
            title: const Text("导出路径"),
            subtitle: Text(uiState.value?.outputDirPath ?? "未设置"),
            onTap: () => _showOutputDirActions(context, intent),
          ),
          ValueListenableBuilder<ThemeMode>(
            valueListenable: appThemeModeNotifier,
            builder: (context, mode, _) {
              return ListTile(
                title: const Text("主题模式"),
                subtitle: Text(themeModeLabel(mode)),
                onTap: () => _showThemeModeDialog(context),
              );
            },
          ),
          ListTile(
            title: const Text("导出到单一目录"),
            trailing: Switch(
              value: syncUiState.checkSingleOutputPath,
              onChanged: (v) {
                syncIntent.changeSingleOutputPathChecked(v);
              },
            ),
          ),
          ListTile(
            title: const Text("导出时添加序号"),
            trailing: Switch(
              value: syncUiState.checkExportAddIndex,
              onChanged: (v) {
                syncIntent.changeExportFileAddIndexChecked(v);
              },
            ),
          ),
          ListTile(
            title: const Text("导出时导出弹幕文件"),
            trailing: Switch(
              value: syncUiState.checkExportDanmakuFile,
              onChanged: (v) {
                syncIntent.changeExportDanmakuFileChecked(v);
              },
            ),
          ),
          ListTile(
            title: const Text("关于我们"),
            onTap: () async {
              intent.showAboutUsDialog(context);
            },
          ),
          ListTile(
            title: const Text("FFmpeg版本"),
            onTap: () async {
              syncIntent.showFfmpegVersion();
            },
          ),
        ],
      ),
    );
  }
}

Future<void> _showThemeModeDialog(BuildContext context) async {
  final current = appThemeModeNotifier.value;
  final selected = await showDialog<ThemeMode>(
    context: context,
    builder: (context) {
      final primaryColor = Theme.of(context).colorScheme.primary;
      return SimpleDialog(
        title: const Text("主题模式"),
        children: ThemeMode.values.map((mode) {
          final selected = mode == current;
          return SimpleDialogOption(
            onPressed: () {
              Navigator.pop(context, mode);
            },
            child: Row(
              children: [
                Icon(
                  selected
                      ? Icons.radio_button_checked
                      : Icons.radio_button_unchecked,
                  color: primaryColor,
                  size: 20,
                ),
                const SizedBox(width: 10),
                Text(themeModeLabel(mode)),
              ],
            ),
          );
        }).toList(),
      );
    },
  );
  if (selected != null) {
    setAppThemeMode(selected);
  }
}


Future<void> _showOutputDirActions(
  BuildContext context,
  PresetNotifier intent,
) async {
  final current = intent.state.value?.outputDirPath ?? '';
  final action = await showDialog<String>(
    context: context,
    builder: (context) {
      return SimpleDialog(
        title: const Text("导出路径"),
        children: [
          SimpleDialogOption(
            onPressed: () => Navigator.pop(context, 'pick'),
            child: const Text("选择目录"),
          ),
          SimpleDialogOption(
            onPressed: () => Navigator.pop(context, 'manual'),
            child: const Text("手动输入路径"),
          ),
        ],
      );
    },
  );
  if (action == 'pick') {
    intent.selectOutputPath();
    return;
  }
  if (action == 'manual' && context.mounted) {
    final controller = TextEditingController(text: current);
    final path = await showDialog<String>(
      context: context,
      builder: (context) {
        return AlertDialog(
          title: const Text("手动输入导出目录"),
          content: TextField(
            controller: controller,
            decoration: InputDecoration(
              hintText: "/storage/7C67-FDD8/.../output",
              suffixIcon: IconButton(
                icon: const Icon(Icons.clear),
                onPressed: () => controller.clear(),
              ),
            ),
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(context),
              child: const Text("取消"),
            ),
            FilledButton(
              onPressed: () => Navigator.pop(context, controller.text.trim()),
              child: const Text("确定"),
            ),
          ],
        );
      },
    );
    if (path != null && path.isNotEmpty) {
      intent.setOutputDirPathByInput(path);
    }
  }
}

// 临时文件目录设置（Android）
class _TempDirTile extends StatefulWidget {
  const _TempDirTile();

  @override
  State<_TempDirTile> createState() => _TempDirTileState();
}

class _TempDirTileState extends State<_TempDirTile> {
  String? _tempDirPath;
  bool _isCustom = false;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    final path = await SettingsRepository.getCacheCopyTempDirPath();
    if (!mounted) return;
    setState(() {
      _tempDirPath = path;
      _isCustom = SettingsRepository.getCustomCacheCopyTempDirPath() != null;
    });
  }

  Future<void> _pickDir() async {
    final dirPath = await FilePicker.platform.getDirectoryPath(
      dialogTitle: '选择临时文件目录',
    );
    if (dirPath == null) {
      ToastUtil.warning("您未选择路径");
      return;
    }
    if (StrUtil.containsAnySpace(dirPath)) {
      ToastUtil.error("路径中不能包含空格,请重新选择");
      return;
    }
    SettingsRepository.setCacheCopyTempDirPath(dirPath);
    await SettingsRepository.syncInputCacheDirWithTempDir();
    ToastUtil.success("已设置临时文件目录:$dirPath，请回到首页点击刷新重新解析");
    await _load();
  }


  Future<void> _manualInputPath() async {
    final controller = TextEditingController(text: _tempDirPath ?? '');
    final path = await showDialog<String>(
      context: context,
      builder: (context) {
        return AlertDialog(
          title: const Text("手动输入临时文件目录"),
          content: TextField(
            controller: controller,
            decoration: InputDecoration(
              hintText: "/storage/7C67-FDD8/.../temp_merge",
              suffixIcon: IconButton(
                icon: const Icon(Icons.clear),
                onPressed: () => controller.clear(),
              ),
            ),
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(context),
              child: const Text("取消"),
            ),
            FilledButton(
              onPressed: () => Navigator.pop(context, controller.text.trim()),
              child: const Text("确定"),
            ),
          ],
        );
      },
    );
    if (path == null || path.isEmpty) return;
    if (StrUtil.containsAnySpace(path)) {
      ToastUtil.error("路径中不能包含空格,请重新选择");
      return;
    }
    try {
      final dir = Directory(path);
      if (!await dir.exists()) {
        await dir.create(recursive: true);
      }
    } catch (e) {
      ToastUtil.error("无法创建临时目录:$e");
      return;
    }
    SettingsRepository.setCacheCopyTempDirPath(path);
    await SettingsRepository.syncInputCacheDirWithTempDir();
    ToastUtil.success("已设置临时文件目录:$path，请回到首页点击刷新重新解析");
    await _load();
  }

  Future<void> _resetDefault() async {
    SettingsRepository.setCacheCopyTempDirPath(null);
    await SettingsRepository.syncInputCacheDirWithTempDir();
    ToastUtil.success("已恢复默认临时文件目录，请回到首页点击刷新重新解析");
    await _load();
    // 刷新一次开始页缓存解析
  }

  Future<void> _clearTemp() async {
    final dirPath = _tempDirPath;
    if (dirPath == null || dirPath.isEmpty) return;
    final dir = Directory(dirPath);
    if (!await dir.exists()) {
      ToastUtil.info("临时目录不存在");
      return;
    }
    try {
      await dir.delete(recursive: true);
      ToastUtil.success("已清空临时文件");
    } catch (e) {
      ToastUtil.error("清空失败:$e");
    }
  }

  Future<void> _showActions() async {
    final action = await showDialog<String>(
      context: context,
      builder: (context) {
        return SimpleDialog(
          title: const Text("临时文件目录"),
          children: [
            SimpleDialogOption(
              onPressed: () => Navigator.pop(context, 'pick'),
              child: const Text("选择目录（系统文件选择器）"),
            ),
            SimpleDialogOption(
              onPressed: () => Navigator.pop(context, 'manual'),
              child: const Text("手动输入路径（支持TF卡）"),
            ),
            if (_isCustom)
              SimpleDialogOption(
                onPressed: () => Navigator.pop(context, 'reset'),
                child: const Text("恢复默认目录"),
              ),
            SimpleDialogOption(
              onPressed: () => Navigator.pop(context, 'clear'),
              child: const Text("清空临时文件"),
            ),
          ],
        );
      },
    );
    if (action == 'pick') {
      await _pickDir();
    } else if (action == 'manual') {
      await _manualInputPath();
    } else if (action == 'reset') {
      await _resetDefault();
    } else if (action == 'clear') {
      await _clearTemp();
    }
  }

  @override
  Widget build(BuildContext context) {
    final subtitle = _tempDirPath == null
        ? "加载中..."
        : "$_tempDirPath${_isCustom ? '' : '\n(默认)'}";
    return ListTile(
      title: const Text("临时文件目录"),
      subtitle: Text(
        subtitle,
        maxLines: 2,
        overflow: TextOverflow.ellipsis,
      ),
      trailing: const Icon(Icons.more_vert),
      onTap: _showActions,
    );
  }
}
