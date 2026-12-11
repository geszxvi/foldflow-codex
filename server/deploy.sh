#!/usr/bin/env bash
# Fold Flow — запуск сервера в Google Cloud одной командой (из Cloud Shell).
# Ключ Gemini спрашивается при запуске и хранится в Secret Manager, в коде его нет.
set -euo pipefail
export CLOUDSDK_CORE_PROJECT="${FOLDFLOW2_PROJECT:?Укажите отдельный проект Google Cloud для Fold Flow 2}"
cd "$(dirname "$0")"

PROJECT=$(gcloud config get-value project 2>/dev/null)
REGION=europe-west1
[ -n "$PROJECT" ] || { echo "Не выбран проект. Выполните: gcloud config set project ID_ПРОЕКТА"; exit 1; }
echo "== Проект: $PROJECT, регион: $REGION"

if ! gcloud secrets describe gemini-key --quiet >/dev/null 2>&1; then
  GEMINI_API_KEY=""
  for i in 1 2 3 4 5; do
    read -rp "Вставьте ключ Gemini и нажмите Enter: " GEMINI_API_KEY
    GEMINI_API_KEY=$(printf %s "$GEMINI_API_KEY" | tr -d '[:space:]')
    [ -n "$GEMINI_API_KEY" ] && break
    echo "Пусто — попробуйте вставить ещё раз."
  done
  [ -n "$GEMINI_API_KEY" ] || { echo "Ключ так и не получен — остановка."; exit 1; }
  clear; echo "Ключ получен (${#GEMINI_API_KEY} символов)."
fi

echo "== 1/5 Включаю сервисы Google (1–2 минуты)…"
gcloud services enable run.googleapis.com cloudbuild.googleapis.com artifactregistry.googleapis.com \
  firestore.googleapis.com secretmanager.googleapis.com --quiet

echo "== 2/5 Выдаю серверу права…"
PN=$(gcloud projects describe "$PROJECT" --format='value(projectNumber)')
SA="$PN-compute@developer.gserviceaccount.com"
for R in roles/run.builder roles/datastore.user roles/secretmanager.secretAccessor roles/logging.logWriter; do
  gcloud projects add-iam-policy-binding "$PROJECT" --member="serviceAccount:$SA" --role="$R" --condition=None --quiet >/dev/null
done

echo "== 3/5 База данных…"
if ! gcloud firestore databases describe --database='(default)' >/dev/null 2>&1; then
  gcloud firestore databases create --location="$REGION" --type=firestore-native --quiet
fi

echo "== 4/5 Секреты…"
if ! gcloud secrets describe gemini-key --quiet >/dev/null 2>&1; then
  printf %s "$GEMINI_API_KEY" | gcloud secrets create gemini-key --data-file=- --replication-policy=automatic --quiet
fi
if ! gcloud secrets describe admin-key --quiet >/dev/null 2>&1; then
  openssl rand -hex 16 | tr -d '\n' | gcloud secrets create admin-key --data-file=- --replication-policy=automatic --quiet
fi
sleep 20   # права в Google применяются не мгновенно

echo "== 5/5 Собираю и запускаю сервер (3–5 минут)…"
gcloud run deploy foldflow2 --source . --region "$REGION" --no-invoker-iam-check \
  --set-secrets "GEMINI_API_KEY=gemini-key:latest,ADMIN_KEY=admin-key:latest" \
  --memory 512Mi --max-instances 3 --timeout 180 --quiet

URL=$(gcloud run services describe foldflow2 --region "$REGION" --format='value(status.url)')
echo
echo "================ ГОТОВО ================"
echo "Адрес сервера: $URL"
echo "Проверка: $(curl -s "$URL/")"
echo "Пароль администратора: $(gcloud secrets versions access latest --secret=admin-key)"
echo "========================================"
