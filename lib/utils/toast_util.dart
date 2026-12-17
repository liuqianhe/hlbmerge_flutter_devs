import 'package:bot_toast/bot_toast.dart';
import 'package:flutter/material.dart';
import 'package:toastification/toastification.dart';

class _ProgressToastData {
  final String message;
  final double progress;

  const _ProgressToastData(this.message, this.progress);
}

class ProgressToastController {
  final ValueNotifier<_ProgressToastData> _data;
  late final Function() _cancel;

  ProgressToastController._(String message)
      : _data = ValueNotifier(_ProgressToastData(message, 0));

  void update({String? message, double? progress}) {
    final current = _data.value;
    _data.value = _ProgressToastData(
      message ?? current.message,
      (progress ?? current.progress).clamp(0.0, 1.0),
    );
  }

  void dismiss() {
    _cancel();
  }
}

class ToastUtil {
  ToastUtil._();

  //默认时间
  static const int defaultMilliseconds = 1500;

  static void success(String msg, {int milliseconds = defaultMilliseconds}) {
    show(msg, type: ToastificationType.success, milliseconds: milliseconds);
  }

  static void error(String msg, {int milliseconds = defaultMilliseconds}) {
    show(msg, type: ToastificationType.error, milliseconds: milliseconds);
  }

  static void info(String msg, {int milliseconds = defaultMilliseconds}) {
    show(msg, type: ToastificationType.info, milliseconds: milliseconds);
  }

  static void warning(String msg, {int milliseconds = defaultMilliseconds}) {
    show(msg, type: ToastificationType.warning, milliseconds: milliseconds);
  }

  //永久显示
  static ToastificationItem showAlways(
    Widget title, {
    ToastificationType? type,
    AlignmentGeometry? alignment = Alignment.center,
  }) {
    return toastification.show(
      title: title,
      autoCloseDuration: null,
      type: type,
      alignment: alignment,
    );
  }

  static void dismissAll() {
    toastification.dismissAll();
  }

  static ToastificationItem show(
    String msg, {
    int? milliseconds = defaultMilliseconds,
    ToastificationType? type,
    AlignmentGeometry? alignment = Alignment.center,
  }) {
    return toastification.show(
      title: Text(msg),
      autoCloseDuration: milliseconds == null
          ? null
          : Duration(milliseconds: milliseconds),
      type: type,
      alignment: alignment,
    );
  }

  static Function() showLoading(String msg) {
    return BotToast.showCustomLoading(
      toastBuilder: (cancel) {
        return Center(
          child: Container(
            padding: const EdgeInsets.symmetric(vertical: 20, horizontal: 15),
            decoration: BoxDecoration(
              color: Colors.black.withValues(alpha: 0.8),
              borderRadius: BorderRadius.circular(10),
            ),
            child: Column(
              mainAxisAlignment: MainAxisAlignment.center,
              mainAxisSize: MainAxisSize.min,
              children: [
                const CircularProgressIndicator(color: Colors.white),
                const SizedBox(height: 15),
                Text(msg, style: const TextStyle(color: Colors.white)),
              ],
            ),
          ),
        );
      },
    );
  }

  static ProgressToastController showProgress(String msg) {
    final controller = ProgressToastController._(msg);
    controller._cancel = BotToast.showCustomLoading(
      toastBuilder: (cancel) {
        return Center(
          child: ValueListenableBuilder<_ProgressToastData>(
            valueListenable: controller._data,
            builder: (context, data, _) {
              final percent = (data.progress * 100).round();
              return Container(
                width: 280,
                padding: const EdgeInsets.symmetric(
                  vertical: 20,
                  horizontal: 18,
                ),
                decoration: BoxDecoration(
                  color: Colors.black.withValues(alpha: 0.86),
                  borderRadius: BorderRadius.circular(12),
                ),
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Text(
                      data.message,
                      style: const TextStyle(
                        color: Colors.white,
                        fontSize: 14,
                      ),
                      textAlign: TextAlign.center,
                      maxLines: 2,
                      overflow: TextOverflow.ellipsis,
                    ),
                    const SizedBox(height: 14),
                    ClipRRect(
                      borderRadius: BorderRadius.circular(4),
                      child: LinearProgressIndicator(
                        value: data.progress,
                        minHeight: 6,
                        backgroundColor: Colors.white24,
                        color: const Color(0xFF64B5F6),
                      ),
                    ),
                    const SizedBox(height: 8),
                    Text(
                      '$percent%',
                      style: const TextStyle(
                        color: Colors.white70,
                        fontSize: 12,
                      ),
                    ),
                  ],
                ),
              );
            },
          ),
        );
      },
    );
    return controller;
  }
}
