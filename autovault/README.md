# Auto Vault 1.2.0 — порты на Minecraft 26.2 и 26.3

Оригинал: [Auto Vault](https://modrinth.com/mod/auto-vault) by **Fix85**, лицензия MIT
(форк-порт с исправлениями, версия 1.1.0+mc26.1.2 → 1.2.0).

Автоматически открывает сейфы (vault) в испытательных комнатах, если внутри лежит нужный
предмет. Фильтр по предметам настраивается в меню (**K**), включение/выключение — **G**.

## Что лежит в папке

```
26.2/   полностью готовый Gradle-проект под Minecraft 26.2  (Fabric API 0.161.0+26.2, Loader 0.19.2)
26.3/   полностью готовый Gradle-проект под Minecraft 26.3  (Fabric API 0.167.0+26.3, Loader 0.20.1)
```

Готовые jar-файлы собирать не обязательно — они уже лежат рядом (`autovault-1.2.0+mcXX.jar`).

## Как собрать самому

Нужно: **JDK 25** и доступ в интернет (Gradle скачает Loom, Minecraft и Fabric API).

```bash
cd 26.2          # или 26.3
./gradlew build  # Windows: gradlew.bat build
```

Готовый jar: `26.2/build/libs/autovault-1.2.0+mc26.2.jar`.

Сборка идёт с `-Xlint:all -Werror`: любое предупреждение компилятора ломает сборку — это
специально, чтобы код не «зарастал» мелочами.

## Структура исходников

```
src/client/java/dev/fix85/AutoVaultClient.java              точка входа, клавиши, тик
src/client/java/dev/fix85/Config.java                       конфиг (атомарная запись, валидация)
src/client/java/dev/fix85/VaultAutoOpener.java              логика выбора сейфа и открытия
src/client/java/dev/fix85/gui/AutoVaultConfigScreen.java    экран настроек
src/main/resources/fabric.mod.json                          метаданные мода
src/main/resources/assets/autovault/                        иконка и локализации (en_us, ru_ru)
```

## Изменения относительно 1.1.0

См. `CHANGELOG.md` и полный разбор в `ANALIZ-AutoVault.md`.
