# Сетевые пары Fold Flow 2

Процедурные сцены используют Python 3, ModernGL 5.13, OpenGL 4.3 и FFmpeg с libx264. Для «Механизма времени» нужен Blender, команды приведены ниже. При изменении шейдера выбрать чистую папку. Уже готовые PNG пропускаются. Запуск из корня проекта

```
python tools/pairs/render.py frames/morph morphogenesis
python tools/pairs/encode.py frames/morph collection morphogenesis_v1
python tools/final/checkMotion.py collection morphogenesis_v1

python tools/pairs/render.py frames/loop resonance
python tools/pairs/encode.py frames/loop collection resonance_v2 collection/resonance_1_cover.mp4
python tools/pairs/render.py frames/magnet magnetism
python tools/pairs/encode.py frames/magnet collection magnetism_v1
```

- «Резонанс» сохраняет исходный внешний ролик побайтно. Кадр 119 воспроизводится [исходным шейдером](../resonance/resonance.frag). Внутри геометрия трубки переходит к пространственной петле, пересекающиеся в проекции дуги разнесены по глубине. Внешний файл имеет SHA-256 `be36e80a8821dd8a30307df9bfe67d2b971be8d6ecfa8b556086382f5523edc6`.
- «Магнетизм» соединяет шесть сфер с центральной каплей. По мере усиления поля растут округлые пики. Камера переходит от целой капли к крупному плану её поверхности.
- «Морфогенез» строится в `morphogenesis.frag` из сглаженного пересечения растущего шара с гироидом. Камера приближается, каналы раскрываются, плавное вращение останавливается. Стыковочная поза одна на оба экрана. Новый разгон включён по умолчанию.
- Все три пары используют выдержку общей позы перед остановкой, H.264 BT.709, 60 кадров/с, 120 кадров снаружи, 210 внутри и 330 на обычном смартфоне. Для каждой есть обложки пары и телефона.

## Два варианта композиции

У пары с центральной фигурой форма целиком видна на внешнем экране, а при раскрытии разрастается до краёв. В полноэкранной композиции сцена с первого кадра выходит за края экрана. В обоих случаях 1080 пикселей по центру внутренней сцены в первой позе продолжают последнюю позу внешней. Верх и низ отличаются на 8 пикселей с каждого края из-за разной высоты видео.

## Коллекция 34

[Исходники и воспроизведение](catalog34/README.md) для семи работ. [Медиакоммит](https://github.com/geszxvi/foldflow-codex-updates/commit/beea88bc48179f48f7732ea628b36d84357e17b4) предшествует [списку 34](https://github.com/geszxvi/foldflow-codex-updates/commit/c5b1b25dafc2c309fbabb38b8e0b0c90b8128bff). К 49 записям добавлены 7, к 441 файлу добавлены 63. Оригиналы, обложки и превью хранятся в сетевом канале. При следующем выпуске используйте актуальный сетевой список.

## Коллекция 30

«Porsche 911 · Snow Drift» (`snowdrift_v7`, work `snowdrift`) заменяет v6 в той же карточке. Обновлены три ролика, две обложки и четыре превью. [Сцена Unreal Engine, подготовка рельефа и леса в Blender, параметры движения и повторный рендер](drift7/README.md).

## Коллекция 29

«Porsche 911 · Snow Drift» (`snowdrift_v6`, work `snowdrift`). [Сцена Unreal Engine 5.9](drift6/scene.py) снимается в Sequencer через Movie Render Queue, частота 60 кадров/с, четыре временных выборки на кадр. Проект использует DirectX 12, аппаратную трассировку лучей, Lumen и Nanite для снежных склонов и деревьев. В Blender подготавливаются сетки, рендер идёт в Unreal. Кузов, диски, передние колёса, водитель, свет фар, дорога и лес находятся в общей сцене. Дальний горный фон и небо созданы [материалом](drift6/sky.hlsl) из фотографических источников. Привязка выброса снега к траектории реализована [своим шейдером частиц](drift6/flakes.hlsl) со временем из Sequencer, без зависимости от состояния Niagara. Использованы свои сцена и анимация.

Модель и права на исходные материалы указаны в [разделе 26](#коллекция-26). Перед выпуском в Google Play по-прежнему проверить использование марки. Не отправлять в Git модели, сгенерированные FBX, служебные папки UE и локальные конфигурации после работы редактора.

Сборка в чистой рабочей папке. Воспроизвести шаги подготовки материалов из раздела 26 с деревом исходников drift4 в соседней папке `drift4`. В ней нужны car.py, alt.blend, stierberg_sunrise_4k.hdr, snowy_forest_path_01_4k.hdr, snow_field_aerial_4k.jpg, alps.jpg и sky.png. Сохранить структуру каталогов. Использовать версию Blender 5.3 с установленным OptiX, Python с NumPy, FFmpeg с libx264. В [run.ps1](drift6/run.ps1) проверить локальный путь редактора. Не отключать UE_SKIP_UBT_SDK_SETUP на машине студии.

```powershell
$job = "work/studio/drift6"
Copy-Item tools/pairs/drift6 $job -Recurse
Copy-Item tools/pairs/drift4/fir.py,tools/pairs/drift4/land.py,tools/pairs/teasers.py $job
New-Item -ItemType Directory -Path "$job/Content","$job/User" -Force
blender -b --factory-startup --disable-autoexec --python-exit-code 1 --python "$job/export.py"
blender -b --factory-startup --disable-autoexec --python-exit-code 1 --python "$job/flakes.py"
& "$job/run.ps1" assets.py
python "$job/take.py" fold --build
& "$job/run.ps1" scene.py
python "$job/take.py" phone
& "$job/run.ps1" scene.py
$env:PYTHONPATH = (Resolve-Path .agents/skills/fold-flow-wallpaper-studio/scripts).Path
python "$job/pack.py"
```

Проверить STUDIO MRQ success True и 316 файлов каждого прохода. В Fold общий кадр ue_0112.png служит финалом внешнего экрана и началом внутреннего. В phone меняются фокусное расстояние и наклон камеры для непрерывного вертикального проезда. Правило замены одной карточки сохраняется.

## Коллекция 28

«Porsche 911 · Snow Drift» (`snowdrift_v5`, work `snowdrift`). Сохранены движение, автомобиль, окружение и кадрирование [редакции 27](#коллекция-27). [Шейдер](drift5/pass.glsl) обрабатывает фон до наложения автомобиля. Радиус размытия зависит от глубины относительно машины. Отдельный проход с учётом перемещения и поворота камеры имитирует съёмку с проводкой. Следы и метель у колёс остаются видимыми. На стыке у обеих частей одна поза и одинаковый эффект.

Использовать [инструкцию 27](#коллекция-27) и прежние источники материалов. После копирования drift4 в новую рабочую папку заменить три файла одноимёнными из drift5 до начала рендера.

```powershell
Copy-Item tools/pairs/drift5/pass.glsl,tools/pairs/drift5/render.py,tools/pairs/drift5/pack.py -Destination $job
```

При наличии готовых прозрачных кадров машины из редакции 27 можно указать папку с ними в DRIFT_CARS и пропустить рендер car.py. Если переменная не задана, используется папка cars внутри рабочей папки. Каталоги final и release каждый раз нужны чистые.

## Коллекция 27

Четвёртая редакция «Porsche 911 · Snow Drift» (`snowdrift_v4`, work `snowdrift`). Сохранены модель Porsche 911 поколения 992, материалы, лицензии и инструменты из [редакции 26](#коллекция-26). В командах раздела 26 заменить `tools/pairs/drift3` на `tools/pairs/drift4`. Использовать чистый рабочий каталог. Позиции автомобиля, деревья и кадры от предыдущих вариантов не подходят.

- [Траектория](drift4/motion.py) задаёт плавный вход в поворот через постепенное нарастание поперечного ускорения. Ориентация кузова получается из касательной к траектории и угла заноса. Крен, контрруление и вращение колёс заданы в [car.py](drift4/car.py). Это постановочная анимация с заданной траекторией. Снег выбрасывается из точек контакта, а следы вычисляются по прошлым положениям колёс. При изменении road или steering согласовать формулы в [pass.glsl](drift4/pass.glsl).
- Относительный угол между направлением кузова и осью съёмки на внешнем экране меняется с 2,0° до 14,6° без смены направления, сильный разворот оставлен на внутренний ролик. Плавная остановка занимает последние 52 интервала движения снаружи. Ветви Fold используют одну позу m113. Телефон имеет непрерывное движение и собственное кадрирование.
- [Ближние деревья](drift4/fir.py), [снежные насыпи, камни и вешки](drift4/land.py) расположены вдоль дороги. Из геометрии строится карта теней для льда и автомобиля. Расположенные вдали горы и лес используют фотоматериалы. В [рендере](drift4/render.py) разделены размытие в движении, резкость дальнего плана и расфокус близких снежинок.

## Коллекция 26

«Porsche 911 · Snow Drift» (`snowdrift_v3`, work `snowdrift`) заменяет v2 в каталоге. Установленные копии остаются на телефонах. В [motion.py](drift3/motion.py) сохранён облёт от фар через боковое окно к задним фонарям. На внешнем экране движение замедляется на 52 интервалах перед общей позой m113. На обычном телефоне паузы между фазами нет.

В [car.py](drift3/car.py) используется [Porsche 911 992 от Kentik Khudosovtsev](https://www.blendkit.com/get-blendkit/c2015e97-3521-4966-bfb5-e6076ba5cdd5/). Это другой кузов 992. Модель из Blendkit, метаданные `royalty_free`, [условия](https://www.blendkit.com/docs/licenses/). Публикуются только готовые кадры и ролики. Исходный .blend оставить локально, SHA-256 `90e4fa82f986fc445665ae5f3233e47945f8351b05400daa756bca0ec194fcc3`. Перед Google Play проверить отдельно права на использование марки и дизайна.

Дальний план использует [зимние Альпы, Christof Wagner, CC0](https://commons.wikimedia.org/wiki/File:Winter_in_den_Schweizer_Alpen_2024.jpg). Лес взят с зимней панорамы и проецируется на слои на разном расстоянии от камеры. Обочины, вешки и снег под колёсами рассчитаны в пространстве. Материалы и освещение с Poly Haven, CC0 — [Stierberg Sunrise](https://polyhaven.com/a/stierberg_sunrise), [Snowy Forest Path 01](https://polyhaven.com/a/snowy_forest_path_01), [Kloppenheim 06 Pure Sky](https://polyhaven.com/a/kloppenheim_06_puresky), [Snow Field Aerial](https://polyhaven.com/a/snow_field_aerial).

Зависимости как у v2. Задать DRIFT_MODEL для новой модели и FFMPEG для кодировщика. Работать в чистой папке.

```powershell
$job = Join-Path $env:TEMP ("SnowDrift3-" + [guid]::NewGuid().ToString("N"))
Copy-Item tools/pairs/drift3 $job -Recurse
Copy-Item $env:DRIFT_MODEL "$job/alt.blend"
Copy-Item tools/pairs/teasers.py $job
Invoke-WebRequest -Uri "https://upload.wikimedia.org/wikipedia/commons/2/2b/Winter_in_den_Schweizer_Alpen_2024.jpg" -OutFile "$job/alps.jpg"
$env:PYTHONPATH = (Resolve-Path .agents/skills/fold-flow-wallpaper-studio/scripts).Path
python "$job/stock.py" stierberg_sunrise:4k:hdri:hdr stierberg_sunrise:16k:hdri:hdr snowy_forest_path_01:4k:hdri:hdr kloppenheim_06_puresky:8k:hdri:hdr snow_field_aerial:4k:Diffuse:jpg snow_field_aerial:4k:nor_gl:jpg
blender -b --factory-startup --disable-autoexec --python-exit-code 1 --python "$job/exposure.py"
blender -b --factory-startup --disable-autoexec --python-exit-code 1 --python "$job/sky.py"
blender -b --factory-startup --disable-autoexec --python-exit-code 1 --python "$job/car.py" -- cars 100
python "$job/render.py" final
python "$job/pack.py"
```

Сначала публикуются девять файлов из release/collection, затем запись из release/output.json заменяет предыдущую редакцию в списке. Старые файлы сохраняются для совместимости.

## Коллекция 25

«Porsche 911 · Snow Drift» (`snowdrift_v2`, work `snowdrift`) заменяет первую редакцию. Прежние URL остаются для совместимости. В списке одна карточка. Обе ветви Fold состыкованы на центральной области m113. Отдельная временная шкала внешнего экрана с торможением за 52 интервала сохранена. На обычном телефоне проезд и занос идут непрерывно, кадрирование адаптируется к боковому виду. Работа камеры рассчитана в [motion.py](drift2/motion.py).

Автомобиль — та же [Turbo S 992, Joe Naaman](https://www.blendkit.com/get-blendkit/4d1260af-df3b-4d42-ba0b-0a077eed0aec/) из Blendkit. Исходник хранить локально, в Git не добавлять. Источники и версия ассетов приведены в разделе 24. В [car.py](drift2/car.py) изменены материалы лакокрасочного покрытия, стекла и оптики, добавлены световые элементы и рёбра радиаторов. На бампере больше нет лишнего номера модели. Дуга облёта начинается перед машиной и заканчивается за ней, проходя сбоку у колёс. Отдельно рассчитаны вращение, контрруление и выброс снега.

Горный рельеф, камни и обочины строятся в [land.py](drift2/land.py), деревья в [fir.py](drift2/fir.py). Лес участвует в отражениях. Окружение рендерится из геометрии в ModernGL для каждого положения камеры. Панорама UE из первой версии не используется. Для корпуса нужны Blender 5.3, Cycles и OptiX, для других проходов Python 3 с ModernGL 5.13, NumPy и Pillow, для упаковки FFmpeg с libx264. Используй чистую рабочую папку для каждого варианта, поскольку скрипты используют готовые кадры и кэш сеток. Задай путь к turbo.blend через DRIFT_MODEL.

```powershell
$job = Join-Path $env:TEMP ("SnowDrift2-" + [guid]::NewGuid().ToString("N"))
Copy-Item tools/pairs/drift2 $job -Recurse
Copy-Item $env:DRIFT_MODEL "$job/turbo.blend"
Copy-Item tools/pairs/teasers.py,tools/pairs/drift/stock.py $job
$env:PYTHONPATH = (Resolve-Path .agents/skills/fold-flow-wallpaper-studio/scripts).Path
python "$job/stock.py" lago_disola:4k:hdri:hdr snow_field_aerial:4k:Diffuse:jpg
blender -b --factory-startup --disable-autoexec --python-exit-code 1 --python "$job/car.py" -- cars 100
python "$job/render.py" final
python "$job/pack.py"
```

Перенести запись items[0] из release/output.json вместо предыдущей версии работы, сохранить остальные записи. Новые файлы в release/collection публикуются до обновления списка.

## Коллекция 24

«Porsche 911 · Snow Drift» (`snowdrift_v1`, work `snowdrift`). [Сцена и рендер](drift). На внешнем камера догоняет автомобиль, на внутреннем переходит к боковому ракурсу. Непрерывный phone получает собственное кадрирование с 88-го кадра. Внешнему ролику соответствуют кадр m1, независимый расчёт m-2 … m-112 и центральный фрагмент m113 до конца. Скорость плавно падает за 52 интервала. Внутренний начинается на m113. У двух длинных роликов замедление на 74 интервала, после m316 кадр повторяется.

- [Porsche 911 Turbo S 992 2021, Joe Naaman](https://www.blendkit.com/get-blendkit/4d1260af-df3b-4d42-ba0b-0a077eed0aec/), [Blendkit Royalty Free](https://www.blendkit.com/docs/licenses/). Исходную модель скачивать через дополнение в свою рабочую папку как `turbo.blend`. В репозитории и в приложении её нет. SHA-256 исходника при выпуске `ac1203c91a294104db728484f81edb1d8302263e08e473d387060c8f8b220d6b`.
- Освещение и фактура дороги — [Lago di Sola](https://polyhaven.com/a/lago_disola) и [Snow Field Aerial](https://polyhaven.com/a/snow_field_aerial), [Poly Haven CC0](https://polyhaven.com/license).
- Unreal Engine 5.9 рендерит панораму гор и неба 6144 × 3072. Blender 5.3, Cycles и OptiX рендерят автомобиль с прозрачным фоном. ModernGL 5.13, OpenGL 4.3 и выше, NumPy и Pillow нужны для сведения слоёв, снега, деревьев, следов от шин, теней и света. Рендер идёт в рабочей папке вне Git. При замене сцены возьми новую папку, скрипты пропускают существующие кадры.

Пример из корня проекта в PowerShell. Задай пути к UnrealEditor-Cmd.exe и turbo.blend через UE_EDITOR и DRIFT_MODEL. Нужны Blender и FFmpeg с libx264 в PATH и скрипты студии.

```powershell
$job = Join-Path $env:TEMP ("SnowDrift-" + [guid]::NewGuid().ToString("N"))
Copy-Item tools/pairs/drift $job -Recurse
Copy-Item $env:DRIFT_MODEL "$job/turbo.blend"
Copy-Item tools/pairs/teasers.py $job
$env:PYTHONPATH = (Resolve-Path .agents/skills/fold-flow-wallpaper-studio/scripts).Path
$env:UE_SKIP_UBT_SDK_SETUP = '1'
${env:UE-LocalDataCachePath} = "$job/DDC"
python "$job/stock.py" lago_disola:4k:hdri:hdr snow_field_aerial:4k:Diffuse:jpg
& $env:UE_EDITOR "$job/Snow.uproject" -unattended -nop4 -nosound -NoAnalytics -NoLiveCoding -NoZenAutoLaunch -ddc=FFProbe -RenderOffscreen -NoTurnkey -NoAutoSDK -AllowCommandletRendering "-ExecutePythonScript=$job/scene.py"
blender -b --factory-startup --disable-autoexec --python-exit-code 1 --python "$job/car.py" -- cars 100
python "$job/render.py" final
python "$job/pack.py"
```

В release/collection получаются девять файлов. Перед публикацией взять только запись items[0] из release/output.json и добавить в текущий список. Версию сетевого списка повысить отдельно.

## Коллекция 23

У «Механизма времени» (`calibre_v2`, work `calibre`) заменены только cover, cover_preview и общее preview. Сцена и остальные файлы прежние. Для новой редакции используй уже готовые файлы первой версии из release/collection и сохранённую сцену, как в разделе ниже.

```powershell
blender -b --factory-startup --disable-autoexec "$job/calibre.blend" --python-exit-code 1 --python "$src/coast.py" -- "$sk/cycles.py" "$job/coast"
python "$src/pack.py" "$job/coast" "$job/revision" $sk tools/pairs/teasers.py "$job/release/collection"
```

В первой редакции переход к общей позе ускорял часы повторно перед короткой остановкой. Теперь скорость внешней анимации постоянна до 61-го кадра и плавно снижается до нуля за 52 интервала. Общая поза сохраняется с 113-го по 120-й кадр. Для новых работ проверяй весь ход торможения снаружи, включая отрезок перед выдержкой. Среднее движение на последних кадрах может скрыть резкую остановку.

## Коллекция 22

«Механизм времени» (`calibre_v1`) построен с нуля в [Blender](horology/calibre.py). Центральное колесо передаёт движение шести ведомым с общей фазой зацепления. Отдельно анимированы баланс, спираль, каретка, ротор и расходящиеся мосты. Это художественная модель часового механизма.

Рендер на ПК с NVIDIA OptiX, Blender 5.3, Python 3 с NumPy и FFmpeg с libx264. Из корня репозитория в PowerShell, с чистой папкой вывода. Переменная FFMPEG может содержать полный путь к исполняемому файлу.

```powershell
$sk = '.agents/skills/fold-flow-wallpaper-studio/scripts'
$src = 'tools/pairs/horology'
$job = 'work/studio/horology'
blender -b --factory-startup --python-exit-code 1 --python "$src/calibre.py" -- $job
blender -b --factory-startup --disable-autoexec "$job/calibre.blend" --python-exit-code 1 --python "$src/render.py" -- "$sk/cycles.py" "$job/frames"
python "$src/pack.py" "$job/frames" "$job/release" $sk tools/pairs/teasers.py
```

Мастер 2256 × 2520 с 28 сэмплами, перед раскрытием просчитана портретная область с запасом. Кадр 113 общий, замедление на внешнем экране рендерится отдельно. Версия phone проходит стык без остановки. Для продолжения прерванного рендера с неизменной сценой повторить команду render.py. Сборщик запускает check.py, создаёт обложки и четыре коротких превью. В release/output.json находится одна запись для добавления в актуальный список, версия этого временного файла не переносится.

## Коллекция 21

«Подо льдом», «Porsche 911 · Рождество в Альпах» и «Сердце Арктики» используют [исходники зимней серии](north/sources.md). Для загрузки текстур нужен Pillow. Из корня проекта выполните

```
python tools/pairs/studio.py collection abyss_v1 alpine_v1 arctic_v1
python tools/final/checkMotion.py collection abyss_v1 alpine_v1 arctic_v1
python tools/pairs/motion.py collection/abyss_v1_phone.mp4 collection/alpine_v1_phone.mp4 collection/arctic_v1_phone.mp4
```

Перед публикацией следуйте [правилам согласования до и после официального выпуска в Google Play](../../AGENTS.md#выпуск-обоев-без-обновления-приложения).

## Коллекция 20

«Затмение» и «Вифлеемская звезда» используют процедурные сцены из `duo/`. Дополнительные карты не нужны. Для затмения рендер учитывает движение за время экспозиции. Для звезды нужны MSAA 4× и поддержка HDR-буфера RGBA16F.

```
python tools/pairs/studio.py collection eclipse_v1 star_v1
python tools/final/checkMotion.py collection eclipse_v1 star_v1
python tools/pairs/motion.py collection/eclipse_v1_phone.mp4 collection/star_v1_phone.mp4
```

## Коллекция 19

В каталог добавлены «Парад планет», «Великий Юпитер», «Полярное Рождество» и «Рождественский экспресс». Из списка убраны hoarfrost_v1 и horizon_v1. Варианты II сохранены с прежними ID, полями work и файлами. Прежние ссылки на медиа остаются действительными.

Для новых космических сцен задайте ORBIT_DATA вне репозитория и загрузите карты из коллекции 17 и дополнительные текстуры. Зимние сцены строятся локально. Для повтора выполните из корня проекта

```
python tools/pairs/orbit.py
python tools/pairs/winterspace/maps.py
python tools/pairs/studio.py collection parade_v1 jupiter_v1 polar_v1 express_v1
python tools/final/checkMotion.py collection parade_v1 jupiter_v1 polar_v1 express_v1
python tools/pairs/motion.py collection/parade_v1_phone.mp4 collection/jupiter_v1_phone.mp4 collection/polar_v1_phone.mp4 collection/express_v1_phone.mp4
```

В winterspace/space.frag используются [карта Юпитера 2019](https://science.nasa.gov/asset/hubble/jupiter-global-map-2019/) (NASA, ESA, A. Simon, M.H. Wong), [Европа PIA19048](https://science.nasa.gov/image-detail/pia19048-europa-stunning-surface/) и [Марс PIA00407](https://images.nasa.gov/details/PIA00407) из архива NASA, а также карты из коллекции 17. Масштаб и расположение планет художественные. Зимние сцены используют геометрию ели и домов noel2, трёхмерный поезд, процедурный горный рельеф, дым, сияние и снег.

## Коллекция 18

По просьбе владельца «Морозное дыхание II» и «Горизонт событий II» опубликованы рядом с оригиналами для сравнения. У каждой новой версии самостоятельное поле work (hoarfrost_ii и horizon_ii). Исходные варианты сняты с публикации в списке 19. Обе редакции используют собственный рендер в comparison с расчётом свечения до преобразования яркости. Внешний и внутренний ролики имеют общую позу. В непрерывном телефонном ролике снежинка помещается в портретную область.

```
python tools/pairs/studio.py collection hoarfrost_v2 horizon_v2
python tools/final/checkMotion.py collection hoarfrost_v2 horizon_v2
python tools/pairs/motion.py collection/hoarfrost_v2_phone.mp4 collection/horizon_v2_phone.mp4
```

## Коллекция 17

«Кольца Сатурна» (saturn_v2) заменяют saturn_v1 с тем же work saturn. «Земля · Ночная сторона» (earth_v1) — самостоятельная работа. «Восход над Землёй» (sunrise_nasa) сохранён.

Для воспроизведения нужны Pillow, NumPy и видеокарта с поддержкой текстур 16384. Укажите пустой каталог вне репозитория в переменной окружения ORBIT_DATA для локального кэша карт. Из корня проекта выполните

```
python tools/pairs/orbit.py
python tools/pairs/studio.py collection saturn_v2 earth_v1
python tools/final/checkMotion.py collection saturn_v2 earth_v1
python tools/pairs/motion.py collection/saturn_v2_phone.mp4 collection/earth_v1_phone.mp4
```

В saturn_v2.frag луч камеры пересекает сплюснутую планету и плоскость колец. Яркость и цвет колец взяты вдоль радиуса из [PIA11142](https://science.nasa.gov/resource/a-full-sweep-of-saturns-rings-with-labels/). Для спутников использована [карта Энцелада PIA08417](https://science.nasa.gov/photojournal/map-of-enceladus/). Данные NASA/JPL/Space Science Institute. Атмосфера, вихри, рассеяние и взаимные тени вычисляются в сцене.

В earth_v1.frag отдельно проецируются [дневная поверхность Blue Marble Next Generation](https://science.nasa.gov/earth/earth-observatory/blue-marble-next-generation/base-map/), [огни Black Marble](https://science.nasa.gov/earth/earth-observatory/earth-at-night/maps/) и [облачность Blue Marble](https://science.nasa.gov/earth/earth-observatory/the-blue-marble-true-color-global-imagery-at-1km-resolution/) NASA Earth Observatory, NASA GSFC, Reto Stöckli, Robert Simmon, VIIRS. Исходный TIFF облаков получен из зеркала, SHA-256 `d137775d8966ab8d443fd5126dc6e7ad72072bc1ed50555c5818d221735daf0f`. Кадры художественные. Движение камеры, расположение спутников, атмосферные эффекты и свет поставлены для обоев.

## Хрустальное Рождество, редакция noel_v2

```
python tools/pairs/studio.py collection noel_v2
python tools/final/checkMotion.py collection noel_v2
python tools/pairs/motion.py collection/noel_v2_phone.mp4
```

Процедурная сцена в noel2. Геометрия домов, часов, рельефа и ели задана в alpine.py. В pine.py построено объёмное поле освещения от гирлянд и окон. Для наружного вида canopy.py создаёт еловые ветви, а globe.frag рассчитывает отражения, преломление, световые блики и глубину резкости. Опубликована в списке 16 вместо noel_v1. Поле work осталось noel. Версия noel_v1 доступна в истории и по прежним именам файлов.

## Коллекция 15

```
python tools/pairs/studio.py collection noel_v1 hoarfrost_v1 horizon_v1 saturn_v1
python tools/final/checkMotion.py collection noel_v1 hoarfrost_v1 horizon_v1 saturn_v1
python tools/pairs/motion.py collection/noel_v1_phone.mp4 collection/hoarfrost_v1_phone.mp4 collection/horizon_v1_phone.mp4 collection/saturn_v1_phone.mp4
```

Сцены полностью процедурные. Для рендера нужны также NumPy и OpenGL 4.3. Общие параметры камер, шум и звёзды находятся в solstice.py и stellar.glsl.

- В «Хрустальном Рождестве» village.py строит трёхмерную деревню, заснеженные ели и гирлянду. Шейдер noel.frag добавляет снег, преломление света и грани ёлочной игрушки. Камера приближается к площади.
- В «Морозном дыхании» ice.py рисует ветвящиеся кристаллы в текстуру, где хранится момент появления каждой грани. В hoarfrost.frag иней растёт и отражает свет на фоне огней. Для стабильности тонких деталей ключевой кадр ставится в начале финальной выдержки.
- В «Горизонте событий» horizon.frag интегрирует траектории света в поле сферически симметричной чёрной дыры. Через диск видны искажённые изображения его обратной стороны. Цвет и яркость плазмы стилизованы.
- В «Кольцах Сатурна» saturn.frag рассчитывает пересечения лучей с планетой и кольцами, взаимные тени, движение частиц льда и пролёт камеры.

Для выпуска передать teasers.py список новых работ с предыдущим номером версии и папку collection с готовыми локальными файлами. Добавить полученные записи перед прежними элементами списка, сохранив прежние ID и имена файлов.

## Коллекция 12

```
python tools/pairs/studio.py collection cymatics_v1 velvet_v1 moire_v1
python tools/final/checkMotion.py collection cymatics_v1 velvet_v1 moire_v1
python tools/pairs/motion.py collection/cymatics_v1_phone.mp4 collection/velvet_v1_phone.mp4 collection/moire_v1_phone.mp4
```

Сцены запускаются через materials.py. Все три рендерятся на GPU без исходных изображений. Порядок включения и остановки фаз задан в studio.py. В центре первого кадра внутреннего экрана сохраняется геометрия последнего кадра внешнего. Для обычного телефона фазы перекрываются.

- «Киматика» использует 1 100 000 частиц. В cymatics.vert начальное рассеяние сменяется шестилучевой фигурой и переходом между модами с подъёмом частиц по глубине. Художественная стилизация фигур Хладни. Закладываем 17 кадров финальной позы внутри и на обычном смартфоне для стабилизации мелких деталей при сжатии.
- «Бархат» использует 820 000 ворсинок на общей поверхности. В pile.glsl рассчитываются направление ворса и освещение, в velvet.vert строятся сегменты от основания к кончику. Векторы направлений смешиваются до перехода к углам, чтобы не было шва по радиусу.
- «Муар» строится в moire.frag. На каждой из двух изогнутых поверхностей видны два набора нитей со сдвигом фаз. Производные экранных координат используются для сглаживания мелких линий.

## Коллекция 10

```
python tools/pairs/studio.py collection beyond_v1 leviathan_v1
python tools/final/checkMotion.py collection beyond_v1 leviathan_v1
python tools/pairs/motion.py collection/beyond_v1_phone.mp4 collection/leviathan_v1_phone.mp4
```

Обе пары используют полноэкранную композицию. В «По ту сторону» створки ворот открывают город над облаками. Шейдер `beyond.frag` совмещает текстуры ворот и города, свет, пыль и птиц. В «Левиафане» камера отдаляется от глаза кита. Геометрия тела, плавников и хвоста задана в `worlds.py` и `leviathan.vert`. За материалы и свет отвечают `leviathan.frag`, `ocean.frag` и `water.glsl`. В портретной версии угол камеры подобран для узкого экрана. Исходные текстуры из папки `art` нужны только при рендере. Для запуска также требуется NumPy.

## Коллекция 9

```
python tools/pairs/studio.py collection cascade_v1 domino_v1
python tools/final/checkMotion.py collection cascade_v1 domino_v1
python tools/pairs/motion.py collection/cascade_v1_phone.mp4 collection/domino_v1_phone.mp4
```

В surfaces.py заданы профили рёбер и пластин. В «Каскаде» 59 рёбер деформируются на общей поверхности, волна переходит в спираль. «Домино» использует поле 33 × 21 из объёмных графитовых пластин с золотыми гранями. Геометрия и свет рассчитываются в cascade.vert, cascade.frag, domino.vert и domino.frag. Оба дизайна используют один масштаб сцены на стыке и отдельное непрерывное движение для обычного телефона.

## Коллекция 8 и новые пары

Команды выполняются из корня проекта. Для новой пары используйте studio.py. Команды выше нужны для восстановления исторических ресурсов. Телефонные склейки из старого encode.py больше не публикуются.

```
python tools/pairs/studio.py collection kinetic_v1 infinity_v1
python tools/final/checkMotion.py collection kinetic_v1 infinity_v1
python tools/pairs/motion.py collection/kinetic_v1_phone.mp4 collection/infinity_v1_phone.mp4
```

- Кинетика использует сетку 36 × 22 из объёмных пластин с фасками. Поверхность разворачивается из сферы. В Бесконечности 60 вложенных рамок. Код мешей в solids.py, геометрия движения в kinetic.vert и infinity.vert, освещение в metal.frag.
- Для Fold поза конца внешнего видео и начала внутреннего совпадает. На обычных телефонах studio.py ведёт обе фазы одновременно в одной вертикальной сцене. Подбирать время перекрытия для каждого дизайна. В середине не должно быть остановки. motion.py проверяет среднее изменение изображения в скользящем окне из восьми кадров и замедление к финалу.
- Команды для воспроизведения исправленных телефонных версий. Для retime.py в папке collection нужны прежние alloy_3_phone.mp4, aurora_3_phone.mp4 и origami_3_phone.mp4. Скрипт перераспределяет кадры на участке замедления и сохраняет исходные позы. Файлы с суффиксом _continuous.mp4 публикуются как phone.

```
python tools/pairs/studio.py collection morphogenesis_v1 magnetism_v1 resonance_1 resonance_v2
python tools/pairs/retime.py collection
```

## Динамика запуска

При создании будущих пар закладывать ненулевую начальную скорость после общей позы. Проверять изменение картинки за первые 100 мс, отсутствие скачка на стыке и мягкую остановку. Предварительная подготовка и компенсация включаются приложением по типу видеопары. Остаточные задержки старых пар устранять индивидуально.

Для двух пар из 12.8.9 одобренные внутренние ролики опубликованы под суффиксом `_fast_inner.mp4`. Внешние ролики, склейки и обложки сохранены. Первоначальные файлы по прежним URL доступны. Для воспроизведения рендера в отдельной рабочей папке

```
python tools/pairs/render.py frames/quick-loop resonance --quick-inner
python tools/pairs/encode.py frames/quick-loop cuts resonance_v2 --quick-inner
python tools/pairs/render.py frames/quick-magnet magnetism --quick-inner
python tools/pairs/encode.py frames/quick-magnet cuts magnetism_v1 --quick-inner
python tools/pairs/checkLaunch.py cuts refs
```

В `refs` положить оригинальные файлы с суффиксами `_cover.mp4` и `_inner.mp4` из публичной коллекции. Без refs проверяются хеши, разгон, длительность и остановка. При новом рендере сверить стык, динамику, пороги движения и финальные кадры, затем обновить SHA-256 в проверках. Ролику без B-кадров требуется меньше переупорядочивания в начале. Общая поза в кадре 119 и остановка сохранены.

## Выпуск без APK

1. Назначать уникальные ID и имена файлов. Не переиспользовать URL для других байтов. В версии списка 7 «Магнетизм» и «Резонанс» с петлёй сохраняют ID для совместимости. Поле `inner` указывает на соответствующий `_fast_inner.mp4`. Старые волны выделены в `resonance_waves_v1`.
2. В `geszxvi/foldflow-codex-updates` сначала выложить в `collection/` три MP4 и две обложки JPG. Затем отдельным коммитом обновить `collection/collection.json`, поднять version и сохранить прежние записи. Обязательные поля видеопары — id, name, name_en, thumb, cover, inner, phone, phone_thumb. Указывать имена относительно `collection/`.
3. Дождаться Verify published collection. Он проверяет уникальность ID и байты публичного списка и изменённых пар. Не менять beta-app.json. Никаких видео и обложек в APK. В приватный проект сохранять генераторы и документацию с `[skip ci]`, если APK не меняется.

## Короткие превью и размеры загрузки

С версии списка 13 у каждой видеопары есть поля `work` (постоянное имя работы), `revision` (уникальная редакция), `preview`, `phone_preview` и размеры `cover_bytes`, `inner_bytes`, `phone_bytes`. Для новой редакции меняйте id и имена файлов, сохраняйте work. Для новой работы указывайте собственный уникальный work. В отдельной рабочей папке положите подготовленный список в input.json, передайте скрипту адрес папки с роликами и, при наличии, путь к локальным исходным MP4.

```
python /path/to/tools/pairs/teasers.py https://raw.githubusercontent.com/geszxvi/foldflow-codex-updates/main/collection /path/to/local/collection
```

Скрипт использует FFmpeg, создаёт недостающие файлы в collection и увеличивает версию списка на единицу в output.json. Публикуйте файлы до смены collection.json. В APK их не добавляйте. С версии списка 14 обязательны cover_preview и inner_preview. Они начинаются с первого кадра соответствующего оригинала. Плеер запускает внутренний ролик во время имитации раскрытия. Сохраняйте общее preview для версии 13.0 и непрерывное phone_preview для обычного смартфона.
