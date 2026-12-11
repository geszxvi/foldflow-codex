#!/usr/bin/env bash
# Режим владельца для устройства: генерации не списываются, в приложении видны траты месяца.
# bash server/owner.sh НОМЕР        — включить
# bash server/owner.sh НОМЕР off    — выключить
set -uo pipefail
export CLOUDSDK_CORE_PROJECT="${FOLDFLOW2_PROJECT:?Укажите отдельный проект Google Cloud для Fold Flow 2}"
U=$(gcloud run services describe foldflow2 --region europe-west1 --format='value(status.url)')
A=$(gcloud secrets versions access latest --secret=admin-key)
ID=${1:-}
if [ -z "$ID" ]; then read -rp "Вставьте номер устройства и нажмите Enter: " ID; fi
ID=$(printf %s "$ID" | grep -o 'ff_[A-Za-z0-9]*' | head -1)
if [ -z "$ID" ]; then echo "Номер не найден. Он начинается с ff_ — вставьте его прямо в команду: bash server/owner.sh ff_..."; exit 1; fi
ON=true; [ "${2:-}" = "off" ] && ON=false
echo "Номер: $ID, владелец: $ON"
echo "Ответ сервера: $(curl -s -X POST "$U/v1/admin/owner" -H "x-admin-key: $A" -H "Content-Type: application/json" -d "{\"uid\":\"$ID\",\"owner\":$ON}")"
