import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:namida/class/faudiomodel.dart';
import 'package:namida/class/file_parts.dart';
import 'package:namida/class/split_config.dart';
import 'package:namida/class/track.dart';
import 'package:namida/controller/indexer_controller.dart';
import 'package:namida/controller/platform/tags_extractor/tags_extractor.dart';
import 'package:namida/core/constants.dart';

/// Edits that live ONLY inside the app.
///
/// - The audio files are never opened for writing, never copied, never moved.
/// - Edits are stored in the app's own library database (through [Indexer.updateTrackMetadata])
///   and, additionally, in a small json file so they can be re-applied after a full re-index.
/// - "Restore original" simply forgets the edit and re-reads the tags from the untouched file.
class LocalEditsController {
  static final LocalEditsController inst = LocalEditsController._internal();
  LocalEditsController._internal();

  static const _kAlbum = 'album';
  static const _kAlbumArtist = 'albumArtist';
  static const _kArtist = 'artist';
  static const _kYear = 'year';

  /// track path -> { field -> value }
  final Map<String, Map<String, String>> _edits = {};
  bool _loaded = false;

  String get _filePath => FileParts.joinPath(AppDirs.USER_DATA, 'namida_local_edits.json');

  bool hasEditFor(String trackPath) => _edits.containsKey(trackPath);

  Future<void> _ensureLoaded() async {
    if (_loaded) return;
    _loaded = true;
    try {
      final file = File(_filePath);
      if (!await file.exists()) return;
      final decoded = jsonDecode(await file.readAsString());
      if (decoded is! Map) return;
      for (final entry in decoded.entries) {
        final value = entry.value;
        if (value is! Map) continue;
        _edits[entry.key.toString()] = {
          for (final f in value.entries) f.key.toString(): f.value.toString(),
        };
      }
    } catch (_) {
      // -- a broken edits file must never break the app
    }
  }

  Future<void> _save() async {
    try {
      final file = File(_filePath);
      if (_edits.isEmpty) {
        if (await file.exists()) await file.delete();
        return;
      }
      await file.create(recursive: true);
      await file.writeAsString(jsonEncode(_edits));
    } catch (_) {}
  }

  FTags _buildTags(Map<String, String> edit) {
    return FTags.edit(
      path: '',
      artwork: FArtwork(),
      album: edit[_kAlbum],
      albumArtist: edit[_kAlbumArtist],
      artist: edit[_kArtist],
      year: edit[_kYear],
    );
  }

  /// Applies the given values to [tracks] inside the app only.
  /// A `null` value keeps the track's current value.
  /// Returns the number of tracks that were updated.
  Future<int> applyEdit({
    required Iterable<Track> tracks,
    String? album,
    String? albumArtist,
    String? artist,
    String? year,
  }) async {
    await _ensureLoaded();

    final fields = <String, String>{
      if (album != null) _kAlbum: album,
      if (albumArtist != null) _kAlbumArtist: albumArtist,
      if (artist != null) _kArtist: artist,
      if (year != null) _kYear: year,
    };
    if (fields.isEmpty) return 0;

    for (final tr in tracks) {
      final old = _edits[tr.path];
      _edits[tr.path] = old == null ? {...fields} : {...old, ...fields};
    }
    await _save();

    return _applyToLibrary(tracks.map((t) => t.path).toList());
  }

  /// Forgets every in-app edit of [tracks] and re-reads their tags from the (untouched) files.
  Future<void> restoreOriginal(Iterable<Track> tracks) async {
    await _ensureLoaded();
    for (final tr in tracks) {
      _edits.remove(tr.path);
    }
    await _save();

    final physical = tracks.toList().asPhysical();
    if (physical.isEmpty) return;
    await Indexer.inst.reindexTracks(
      tracks: physical,
      onProgress: (_) {},
      onFinish: (_) {},
    );
  }

  /// Re-applies saved edits, for example after the library got re-indexed from the files.
  /// Only touches tracks whose current values differ from the saved edit.
  Future<void> reapplyAll() async {
    await _ensureLoaded();
    if (_edits.isEmpty) return;
    await _applyToLibrary(_edits.keys.toList());
  }

  Future<int> _applyToLibrary(List<String> paths) async {
    final splittersConfigs = SplitArtistGenreConfigsWrapper.settings();
    final tracksMap = <Track, TrackExtended>{};

    for (final path in paths) {
      final edit = _edits[path];
      if (edit == null) continue;
      final current = Indexer.inst.allTracksMappedByPath[path];
      if (current == null) continue; // -- file not in library (anymore)

      final updated = current.copyWithTag(
        tag: _buildTags(edit),
        splittersConfigs: splittersConfigs,
        generatePathHash: TagsExtractor.defaultUniqueArtworkHash,
      );

      final changed = updated.originalAlbum != current.originalAlbum ||
          updated.originalArtist != current.originalArtist ||
          updated.albumArtist != current.albumArtist ||
          updated.yearText != current.yearText;
      if (!changed) continue;

      // -- cover files are cached per album, a renamed album would otherwise lose its cover.
      // -- this copies ONE small cached image (never the song) so the cover keeps showing.
      await _carryCoverOver(current, updated);

      tracksMap[current.asTrack()] = updated;
    }

    if (tracksMap.isEmpty) return 0;

    // -- size & dateModified stay the same as the real file, so a library refresh doesn't
    // -- consider the file as modified and the audio file itself is never touched.
    await Indexer.inst.updateTrackMetadata(
      tracksMap: tracksMap,
      artworkWasEdited: false,
    );
    return tracksMap.length;
  }

  Future<void> _carryCoverOver(TrackExtended oldTrack, TrackExtended newTrack) async {
    try {
      final oldImage = oldTrack.pathToImage;
      final newImage = newTrack.pathToImage;
      if (oldImage == newImage) return;
      final oldFile = File(oldImage);
      final newFile = File(newImage);
      if (await newFile.exists()) return;
      if (!await oldFile.exists()) return;
      await newFile.create(recursive: true);
      await oldFile.copy(newImage);
    } catch (_) {}
  }
}
