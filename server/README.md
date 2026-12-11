# Fold Flow 2 — сервер ИИ

Скрипты используют отдельный проект Google Cloud из переменной `FOLDFLOW2_PROJECT` и сервис Cloud Run `foldflow2`. Для перехода на собственный сервер потребуется развернуть его в этом проекте и указать его URL в конфигурации приложения.

Cloud Run (Node 20+), Firestore. Ключей в коде нет — только переменные окружения.

| Переменная | Что это | По умолчанию |
|---|---|---|
| GEMINI_API_KEY | ключ Gemini API (AI Studio) | — обязательно |
| ADMIN_KEY | пароль для ручного начисления генераций | — |
| MODEL | модель | gemini-nano-banana-2.1 |
| DAILY_CAP_IMAGES | потолок генераций в сутки на всё приложение | 125 (≈500 ₽) |
| PACKS | товары Google Play → число генераций | {"gen10":10,"gen30":30,"gen75":75} |
| DENY_COUNTRIES | страны без доступа (нет в списке регионов Gemini API) | RU,BY,CN,HK,MO,IR,KP,CU,AF,MM |
| PACKAGE_NAME | пакет приложения | com.george.w27wall |

Проверка без Google: `npm install && npm test`.

Деплой: `gcloud run deploy foldflow2 --source . --region europe-west1 --allow-unauthenticated`
