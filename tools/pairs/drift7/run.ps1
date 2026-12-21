param([string]$script="scene.py")
$root=$PSScriptRoot
$env:UE_SKIP_UBT_SDK_SETUP='1'
$env:PYTHONPATH=''
${env:UE-LocalDataCachePath} = "$root/DDC"
$exe="E:/Epic Games/UE_5.9/Engine/Binaries/Win64/UnrealEditor-Cmd.exe"
& $exe "$root/Pass.uproject" -unattended -nop4 -nosplash -nosound -NoAnalytics -NoCrashDialog -NoLiveCoding -NoLogTimes -NoZenAutoLaunch -ddc=FFProbe "-UserDir=$root/User" -NoAssetRegistryCache -stdout -FullStdOutLogOutput -AllowCommandletRendering -RenderOffscreen -NoLoadingScreen -NoTurnkey -NoAutoSDK -NoSourceControl -NoVerifyGC -nocrashreports -NoEditorDomain -NoAssetRegistryCacheRead -DisableAllPythonWarnings -NoCompile -NoHotReloadFromIDE "-abslog=$root/jobUE.log" "-ExecutePythonScript=$root/$script" *> "$root/std.log"
Get-Content "$root/jobUE.log" -Tail 4
