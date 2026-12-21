# Porsche 911 · Snow Drift, рабочая редакция v7

Сцена Unreal Engine 5.9. Сведения о происхождении модели и фонов см. в [редакции 26](../README.md#коллекция-26). Подготовка Blender 5.3, Python, FFmpeg и соседнего каталога drift4 описана в [редакции 29](../README.md#коллекция-29). Для воспроизведения используйте чистую рабочую папку. Материалы, модель и автоматически записанный после запуска редактора конфиг не загружайте в Git.

```powershell
$job = "work/studio/drift7"
Copy-Item tools/pairs/drift7 $job -Recurse
Copy-Item tools/pairs/drift4/fir.py,tools/pairs/drift4/land.py $job
New-Item -ItemType Directory -Path "$job/Content","$job/User" -Force
blender -b --factory-startup --disable-autoexec --python-exit-code 1 --python "$job/export.py"
foreach ($file in 'flakes','forest','alpine') {
    blender -b --factory-startup --disable-autoexec --python-exit-code 1 --python "$job/$file.py"
}
& "$job/run.ps1" assets.py
python "$job/take.py" fold --build
& "$job/run.ps1" scene.py
python "$job/take.py" phone
& "$job/run.ps1" scene.py
$env:PYTHONPATH = (Resolve-Path .agents/skills/fold-flow-wallpaper-studio/scripts).Path
python "$job/pack.py"
python "$job/continuity.py"
```

[Траектория](motion.py) задаёт замедление на входе в поворот, занос с пиком около 17 градусов, контрруление и набор скорости. Камера уступает машине дорогу. Геометрия проезда и углы заданы вручную. Полноценной симуляции подвески и сцепления шин нет. Время рождения частиц и следы шин рассчитываются по тем же координатам в flakes.hlsl и road.hlsl.

У камеры диафрагма f/3,35, сила размытия в движении 0,45 и восемь временных выборок на кадр без TAA. Кузов и фары нужно дополнительно проверять на кадрах закодированных MP4 в масштабе 1:1. Отдельно проверять боковой ракурс, где автомобиль занимает почти всю ширину. Рельеф и деревья генерируют alpine.py и forest.py. Дальний горный план и небо по-прежнему используют фотографии.

Два прохода по 316 кадров записываются в fold7 и phone7. На стыке Fold используется один и тот же кадр ue_0112.png. В phone ход времени непрерывный. Результаты pack.py лежат в release7/collection. Значения из continuity.py описывают изменение яркости в области машины и сами по себе не подтверждают реализм.
