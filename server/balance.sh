#!/usr/bin/env bash
# Сверка трат с Google: впишите остаток кредита из Google Cloud → Billing → How you pay («Credit balance»).
# bash server/balance.sh 4.47
set -uo pipefail
export CLOUDSDK_CORE_PROJECT="${FOLDFLOW2_PROJECT:?Укажите отдельный проект Google Cloud для Fold Flow 2}"
U=$(gcloud run services describe foldflow2 --region europe-west1 --format='value(status.url)')
A=$(gcloud secrets versions access latest --secret=admin-key)
E=${1:-}
if [ -z "$E" ]; then read -rp "Остаток кредита в евро (например 4.47): " E; fi
E=$(printf %s "$E" | tr ',' '.' | grep -o '[0-9]*\.\?[0-9]*' | head -1)
if [ -z "$E" ]; then echo "Число не распознано. Пример: bash server/balance.sh 4.47"; exit 1; fi
echo "Остаток: €$E"
echo "Ответ сервера: $(curl -s -X POST "$U/v1/admin/balance" -H "x-admin-key: $A" -H "Content-Type: application/json" -d "{\"eur\":$E}")"
