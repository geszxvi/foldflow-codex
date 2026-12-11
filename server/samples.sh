#!/usr/bin/env bash
# Fold Flow — сделать примеры для блока «Идеи» через наш сервер (Nano Banana) и отправить их в репозиторий.
# Запуск из Cloud Shell:  bash ~/w27/server/samples.sh
set -uo pipefail
export CLOUDSDK_CORE_PROJECT="${FOLDFLOW2_PROJECT:?Укажите отдельный проект Google Cloud для Fold Flow 2}"
REGION=europe-west1
UID_S=samples_device_00000001
U=$(gcloud run services describe foldflow2 --region "$REGION" --format='value(status.url)')
A=$(gcloud secrets versions access latest --secret=admin-key)
OUT=~/ff-samples; mkdir -p "$OUT"; rm -f "$OUT"/*.part   # уже готовые картинки не переделываем

# имя файла | описание (по-английски — так модель понимает точнее)
read -r -d '' LIST <<'EOF'
chrome|liquid chrome waves at night, deep navy and silver, glossy mirror reflections, abstract
neon|rain-soaked neon city street at night seen from above, magenta and cyan reflections, cinematic
aurora|aurora borealis over a frozen lake, green and violet ribbons of light, starry sky, calm
mountains|misty mountain ridges at dawn, layered silhouettes fading into soft blue haze
space|deep space nebula with a glowing ringed planet, purple and gold cosmic dust
silk|minimal abstract: a single sculpted silk ribbon floating on pure black, soft studio light
ocean|moonlit ocean waves seen from above, silver light on dark water
glass|macro of delicate glass flowers with dew drops, iridescent light, dark background
EOF

N=$(printf '%s\n' "$LIST" | grep -c '|')
NEED=0; while IFS='|' read -r name prompt; do [ -n "$name" ] && [ ! -s "$OUT/$name.jpg" ] && NEED=$((NEED+1)); done <<< "$LIST"
echo "== Уже готово: $((N-NEED)) из $N. Нужно сделать: $NEED"
if [ "$NEED" -gt 0 ]; then
echo "== Начисляю $NEED генераций тестовому устройству…"
curl -s -X POST "$U/v1/admin/grant" -H "x-admin-key: $A" -H "Content-Type: application/json" \
  -d "{\"uid\":\"$UID_S\",\"credits\":$NEED}"; echo
fi

ok=0
while IFS='|' read -r name prompt; do
  [ -z "$name" ] && continue
  if [ -s "$OUT/$name.jpg" ]; then ok=$((ok+1)); echo "== $name — уже есть"; continue; fi
  printf '== %-10s … ' "$name"
  code=$(curl -s -X POST "$U/v1/generate" -H "Content-Type: application/json" \
    -d "{\"uid\":\"$UID_S\",\"prompt\":\"$prompt\",\"aspect\":\"9:16\",\"size\":\"1K\"}" \
    -o "$OUT/$name.part" -w '%{http_code}')
  if [ "$code" = "200" ]; then mv "$OUT/$name.part" "$OUT/$name.jpg"; ok=$((ok+1)); echo "готово ($(du -k "$OUT/$name.jpg" | cut -f1) КБ)";
  else echo "ОШИБКА $code: $(head -c 300 "$OUT/$name.part")"; rm -f "$OUT/$name.part"; fi
  sleep 4
done <<< "$LIST"

echo "== Получилось: $ok из $N"
[ "$ok" -gt 0 ] || exit 1

echo "== Отправляю картинки в репозиторий (ветка ai-samples)…"
TMP=$(mktemp -d)
git clone -q --depth 1 https://github.com/geszxvi/foldflow-codex-updates.git "$TMP/r" && cd "$TMP/r" || exit 1
git checkout -q --orphan ai-samples && git rm -rq . 2>/dev/null
cp "$OUT"/*.jpg . && git add *.jpg
git -c user.name="Fold Flow 2" -c user.email="foldflow@users.noreply.github.com" commit -qm "AI samples" \
  && git push -qf origin ai-samples && echo "== ГОТОВО: картинки отправлены"
