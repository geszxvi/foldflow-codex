# Сетевые пары Fold Flow 2

Рендер на компьютере с Python 3, ModernGL 5.13, OpenGL 4.3 и FFmpeg с libx264. Blender не нужен. При изменении шейдера выбрать чистую папку. Уже готовые PNG пропускаются. Запуск из корня проекта

```
python tools/pairs/render.py frames/loop resonance
python tools/pairs/encode.py frames/loop assets resonance_v2 app/src/main/assets/foldflow_beta/resonance_1_cover.mp4
python tools/pairs/render.py frames/magnet magnetism
python tools/pairs/encode.py frames/magnet assets magnetism_v1
```

- «Резонанс» сохраняет исходный внешний ролик побайтно. Кадр 119 воспроизводится [исходным шейдером](../resonance/resonance.frag). Внутри геометрия трубки переходит к пространственной петле, пересекающиеся в проекции дуги разнесены по глубине. Внешний файл имеет SHA-256 `be36e80a8821dd8a30307df9bfe67d2b971be8d6ecfa8b556086382f5523edc6`.
- «Магнетизм» соединяет шесть сфер с центральной каплей. По мере усиления поля растут округлые пики. Камера переходит от целой капли к крупному плану её поверхности.
- Обе пары используют выдержку общей позы перед остановкой, H.264 BT.709, 60 кадров/с, 120 кадров снаружи, 210 внутри и 330 на обычном смартфоне. Для каждой есть обложки пары и телефона.

## Быстрый старт 12.8.9

Для A/B-сравнения используются альтернативные внутренние ролики двух существующих пар. Внешние ролики, склейки, обложки и источники в библиотеке сохранены. Повторный рендер выполнять в пустой папке.

```
python tools/pairs/render.py frames/quick-loop resonance --quick-inner
python tools/pairs/encode.py frames/quick-loop app/src/main/assets/launch resonance_v2 --quick-inner
python tools/pairs/render.py frames/quick-magnet magnetism --quick-inner
python tools/pairs/encode.py frames/quick-magnet app/src/main/assets/launch magnetism_v1 --quick-inner
python tools/pairs/checkLaunch.py app/src/main/assets/launch refs
```

В `refs` положить оригинальные файлы с суффиксами `_cover.mp4` и `_inner.mp4` из публичной коллекции. Без refs проверяются хеши, разгон, длительность и остановка. При новом рендере сверить стык, динамику, пороги движения и финальные кадры, затем обновить SHA-256 в проверках. Ролику без B-кадров требуется меньше переупорядочивания в начале. Общая поза в кадре 119 и остановка сохранены.

## Выпуск без APK

1. Новым парам назначать уникальные ID. У новых редакций сетевых пар менять ID и имена файлов, сохраняя оба локализованных названия. Не переиспользовать URL для других байтов. В 12.8.7 сетевой «Резонанс» сохраняет ID `resonance_1`, чтобы скрыть встроенную пару. Новые файлы имеют префикс `resonance_v2`. У сохранённой копии со старым ID есть приоритет. Не удалять данные пользователя.
2. В `geszxvi/foldflow-codex-updates` сначала выложить в `collection/` три MP4 и две обложки JPG. Затем отдельным коммитом обновить `collection/collection.json`, поднять version и сохранить прежние записи. Обязательные поля видеопары — id, name, name_en, thumb, cover, inner, phone, phone_thumb. Указывать имена относительно `collection/`.
3. Дождаться Verify published collection. Он проверяет уникальность ID и байты публичного списка и изменённых пар. Не менять beta-app.json. В приватный проект сохранять генераторы и документацию с `[skip ci]`, если APK не меняется.
