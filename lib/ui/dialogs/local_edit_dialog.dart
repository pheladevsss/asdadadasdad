import 'dart:ui' as ui;

import 'package:flutter/material.dart';

import 'package:namida/class/track.dart';
import 'package:namida/controller/local_edits_controller.dart';
import 'package:namida/controller/navigator_controller.dart';
import 'package:namida/core/icon_fonts/broken_icons.dart';
import 'package:namida/ui/widgets/custom_widgets.dart';

bool get _isTurkish => ui.PlatformDispatcher.instance.locale.languageCode == 'tr';
String _t(String tr, String en) => _isTurkish ? tr : en;

/// label of the entry shown in menus.
String get localEditMenuTitle => _t('Düzenle (sadece uygulamada)', 'Edit (app only)');

/// Edits album / album artist / artist / year of [tracks] inside the app only.
/// The audio files are not modified and nothing gets copied.
Future<void> showLocalEditDialog(List<Track> tracks) async {
  if (tracks.isEmpty) return;

  // -- prefill a field only when every track shares the same value
  String commonValue(String Function(TrackExtended e) getter) {
    String? first;
    for (final tr in tracks) {
      final v = getter(tr.toTrackExt());
      if (first == null) {
        first = v;
      } else if (first != v) {
        return '';
      }
    }
    return first ?? '';
  }

  final initialAlbum = commonValue((e) => e.originalAlbum);
  final initialAlbumArtist = commonValue((e) => e.albumArtist);
  final initialArtist = commonValue((e) => e.originalArtist);
  final initialYear = commonValue((e) => e.yearText);

  // -- placeholders the app uses for missing tags shouldn't be written as real names
  String clean(String v) {
    final lower = v.toLowerCase();
    if (lower == 'unknown album' || lower == 'unknown artist' || lower == 'unknown album artist') return '';
    return v;
  }

  final albumC = TextEditingController(text: clean(initialAlbum));
  final albumArtistC = TextEditingController(text: clean(initialAlbumArtist));
  final artistC = TextEditingController(text: clean(initialArtist));
  final yearC = TextEditingController(text: initialYear == '0' ? '' : initialYear);

  final mixedHint = _t('(farklı değerler - boş bırakırsan değişmez)', '(mixed values - leave empty to keep)');

  Widget field(TextEditingController c, String label, String initial, {TextInputType? keyboardType}) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 12.0),
      child: TextField(
        controller: c,
        keyboardType: keyboardType,
        decoration: InputDecoration(
          labelText: label,
          hintText: tracks.length > 1 && initial.isEmpty ? mixedHint : null,
          border: const OutlineInputBorder(),
          isDense: true,
        ),
      ),
    );
  }

  // -- only changed, non-empty fields are sent, an empty field means "keep as is"
  String? changedOrNull(TextEditingController c, String initial) {
    final text = c.text.trim();
    if (text.isEmpty) return null;
    if (text == clean(initial).trim()) return null;
    return text;
  }

  await NamidaNavigator.inst.navigateDialog(
    onDisposing: () {
      albumC.dispose();
      albumArtistC.dispose();
      artistC.dispose();
      yearC.dispose();
    },
    dialog: CustomBlurryDialog(
      icon: Broken.edit,
      title: localEditMenuTitle,
      leftAction: NamidaButton(
        text: _t('Orijinale dön', 'Restore original'),
        onTap: () async {
          NamidaNavigator.inst.closeDialog();
          await LocalEditsController.inst.restoreOriginal(tracks);
          snackyy(
            icon: Broken.refresh,
            message: _t('Dosyadaki orijinal bilgiler geri yüklendi', 'Original tags restored from the files'),
            borderColor: Colors.green,
          );
        },
      ),
      actions: [
        const CancelButton(),
        NamidaButton(
          text: _t('Kaydet', 'Save'),
          onTap: () async {
            final album = changedOrNull(albumC, initialAlbum);
            final albumArtist = changedOrNull(albumArtistC, initialAlbumArtist);
            final artist = changedOrNull(artistC, initialArtist);
            final year = changedOrNull(yearC, initialYear);

            NamidaNavigator.inst.closeDialog();

            if (album == null && albumArtist == null && artist == null && year == null) return;

            final count = await LocalEditsController.inst.applyEdit(
              tracks: tracks,
              album: album,
              albumArtist: albumArtist,
              artist: artist,
              year: year,
            );
            snackyy(
              icon: Broken.edit,
              message: _t(
                '$count şarkı uygulama içinde güncellendi (dosyalar değişmedi)',
                '$count tracks updated inside the app (files untouched)',
              ),
              borderColor: Colors.green,
            );
          },
        ),
      ],
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Padding(
            padding: const EdgeInsets.only(bottom: 14.0),
            child: Text(
              _t(
                '${tracks.length} şarkı • Müzik dosyalarına dokunulmaz, kopya oluşturulmaz.',
                '${tracks.length} tracks • Music files are not touched or copied.',
              ),
              style: const TextStyle(fontSize: 12.5),
            ),
          ),
          field(albumC, _t('Albüm', 'Album'), initialAlbum),
          field(albumArtistC, _t('Albüm sanatçısı', 'Album artist'), initialAlbumArtist),
          field(artistC, _t('Sanatçı', 'Artist'), initialArtist),
          field(yearC, _t('Yıl', 'Year'), initialYear, keyboardType: TextInputType.number),
        ],
      ),
    ),
  );
}
