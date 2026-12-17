import 'package:tuple/tuple.dart';

import 'cache_data_manager.dart';
import 'merge/model/cache_group.dart';
import 'merge/model/cache_item.dart';

typedef ExportProgressCallback = void Function(double fraction, String message);

abstract class BaseExportFileServer {
  Future<Tuple2<bool, String?>> exportFileByCacheItem(
    CacheItem item,
    OutputFileMode outputFileMode,
    String? groupTitle, {
    ExportProgressCallback? onProgress,
  });

  Future<List<Tuple2<CacheItem, String>>> exportFileByCacheGroup(
    CacheGroup cacheGroup,
    OutputFileMode outputFileMode, {
    ExportProgressCallback? onProgress,
  });
}
