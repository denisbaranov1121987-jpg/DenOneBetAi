# DenOneBet AI — сборка APK через GitHub Actions

## Что это

Полный проект Android-приложения: WebView-обёртка вокруг DenOneBet AI
(приложение целиком лежит в app/src/main/assets/denonebet_ai.html).

## Как собрать APK

1. Загрузите ВСЕ файлы и папки этого архива в корень репозитория GitHub
   (Add file → Upload files, можно перетащить всё сразу).
   В корне должны лежать: settings.gradle, build.gradle, gradle.properties,
   папки app/ и .github/.
2. Откройте вкладку Actions. Сборка запустится автоматически после push.
   Если нет — выберите "Build APK" слева и нажмите Run workflow.
3. Дождитесь зелёной галочки (обычно 3–10 минут).
4. Откройте завершённую сборку → внизу блок Artifacts → скачайте
   DenOneBet-APK → распакуйте → получите app-debug.apk.
5. Установите APK на телефон (разрешив установку из неизвестных источников).

## Как обновить приложение в будущем

Внесите изменения в app/src/main/assets/denonebet_ai.html на GitHub
(Add file → Upload files → замените файл) и сделайте Commit —
Actions соберёт новый APK автоматически.

## Технические параметры

- Пакет: com.denonebet.ai
- minSdk 24 (Android 7.0), targetSdk 34
- Java 17, Gradle 8.7, Android Gradle Plugin 8.2.2
- Разрешение: только INTERNET (для запросов к GigaChat/OpenAI из приложения)

## Примечание

Обновления приложения происходят только через пересборку APK в GitHub:
новый html заменяет старый в assets. Локальный файл обновлений
(«Способ 2» через «Загрузки») в этой сборке не задействован —
WebView читает html прямо из ресурсов APK, это надёжнее.
