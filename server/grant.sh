#!/usr/bin/env bash
# Начислить генерации устройству. Номер — в приложении: Настройки → долгое нажатие на версию → «Диагностика».
# Можно сразу в команде:  bash server/grant.sh НОМЕР [СКОЛЬКО]
set -uo pipefail
export CLOUDSDK_CORE_PROJECT="${FOLDFLOW2_PROJECT:?Укажите отдельный проект Google Cloud для Fold Flow 2}"
U=$(gcloud run services describe foldflow2 --region europe-west1 --format='value(status.url)')
A=$(gcloud secrets versions access latest --secret=admin-key)
ID=${1:-}
N=${2:-}
if [ -z "$ID" ]; then read -rp "Вставьте номер устройства и нажмите Enter: " ID; fi
ID=$(printf %s "$ID" | grep -o 'ff_[A-Za-z0-9]*' | head -1)
if [ -z "$ID" ]; then echo "Номер не найден. Он начинается с ff_ — вставьте его прямо в команду: bash server/grant.sh ff_... 10"; exit 1; fi
if [ -z "$N" ]; then read -rp "Сколько генераций начислить (Enter — 10): " N; fi
N=${N:-10}
echo "Номер: $ID, начисляю: $N"
echo "Ответ сервера: $(curl -s -X POST "$U/v1/admin/grant" -H "x-admin-key: $A" -H "Content-Type: application/json" -d "{\"uid\":\"$ID\",\"credits\":$N}")"
