# Leonware 0.0.5 — разбор и починка (ошибка `VerifyError`)

**Файл для установки:** `leonware-0.0.5-fixed.jar` (45 638 978 байт)
SHA-256: `9b69a21cad92854292383c6a347b489263c42dbd7db075d18d5d879e7f001f1c`

Исходник: `📎leonware 0.0.5.jar` (45 717 836 байт), коммит `e7daece` ветки `main`.
Ваш крашлог: `crash-2026-12-04_10.18.04-client.txt`.

---

## 1. Что за мод

| Параметр | Значение |
|---|---|
| `id` | **`holyclient`** |
| `name` | **HolyClient** |
| `version` | 1.0.0 (в патче — `1.0.1`) |
| Пакет | `holy.ru` |
| Точка входа | `holy.ru.Engine` (в `main` **и** в `client` — инициализируется дважды) |
| `environment` | `client` |
| Зависимости | `fabricloader >=0.19.2`, `minecraft 1.21.11` (точная версия), `java >=21`, `fabric-api *` |

Незакрытые следы шаблона `fabric-example-mod`: `"description": "This is an example description! Tell everyone what your mod is about!"`, `"authors": ["Me!"]`, ссылки на `fabricmc.net` / `github.com/FabricMC/fabric-example-mod`.

**Содержимое:** 1 127 записей, 779 классов, 343 ресурса в `assets/`, 63 миксина (все на месте).

- `holy/ru/api` — 388 классов, `holy/ru/utils` — 276, `holy/ru/mixin` — 66, `holy/ru/screens` — 43.
- Модули: `AuraModule`, `AimAssist`, `AutoCrystal`, `HitBoxModule`, `Velocity`, `TriggerBot`, `AutoTotem`, `AutoGApple`, `AntiBot`, `MaceTarget`… (55 combat, 44 visual, 17 misc, 17 player, 14 movement).
- **Лицензирование:** `com/adl/nativeprotect/User` — `getUsername()`, `getHwid()`, `getRole()`, `getUid()`, `getSubsTime()`, `profile()`, `safe()`; `com/adl/nativeprotect/Native.critical()`. То есть HWID-привязка к подписке.
- **Телеметрия (обезврежена):** `holy/ru/utils/client/ThreadFactoryProvider` — `DISCORD_WEBHOOK_URL`, `CHARS`, `KILL_PHRASE_LENGTH = 10`, `currentKillPhrase`, `buildDiagnosticPayload()`, `incrementDailyLaunchCount(LocalDate)`, `sendKillPhraseToDiscord(String, boolean)`, `checkKillPhrase(String)`, `generateRandomPhrase()`. Смысл: раз в сутки считать запуски и сливать «диагностику» + фразы после убийств в Discord-вебхук.

**Итог по идентичности:** это чит-клиент HolyClient, перепродажа под именем «Leonware 0.0.5», с HWID-лицензией и Discord-логгером.

---

## 2. Причина ошибки

```
java.lang.VerifyError: Expecting a stack map frame
  Location: holy/ru/utils/client/ThreadFactoryProvider.initializePool()V @1: nop
  Bytecode: 0000000: b100 0000 0000 0000 00
```

Тело метода в байткоде выглядит так: `b1` (`return`) и **девять байт `0x00` (`nop`)**. Стек-мэп-фрейма нет. JVM-верификатор для class-файлов версии 65 (Java 21) требует стек-мэп-фрейм на **каждую** инструкцию, до которой нельзя дойти по потоку управления, — а после `return` следующие 9 байт недостижимы. Отсюда `Expecting a stack map frame`.

Верификация класса — операция «всё или ничего»: JVM отвергает весь класс, `Manager.initClient()` (строка 53) падает, точка входа `holy.ru.Engine` не выполняется, Fabric показывает «Could not execute entrypoint stage 'client'».

Таких методов в классе **пять**, все с вырезанным телом:

| Метод | Осталось | max_locals | exception_table |
|---|---|---|---|
| `initializePool()V` | `b1` + 8 nop | 1 | 0 |
| `executeWorker()V` | `b1` + 80 nop | 4 | 1 (указывает в мёртвый код) |
| `generateAndSendKillPhrase()V` | `b1` + 40 nop | 3 | 0 |
| `sendKillPhraseToDiscord(String,Z)V` | `b1` + 185 nop | 12 | 1 (указывает в мёртвый код) |
| `checkKillPhrase(String)V` | `b1` + 47 nop | 3 | 0 |

Больше ни в одном из 779 классов подобных повреждений нет (проверено сканером всех `Code`-атрибутов).

### Откуда это взялось

Jar **перепакован и переподписан** сторонним инструментом:

```
Manifest-Version: 1.0
Built-By: Signflinger
Created-By: Android Gradle 8.0.2
```
плюс `META-INF/ANDROID.SF` и `META-INF/ANDROID.RSA` и манифест на 121 КБ с SHA1-дайджестами всех 1126 записей.

То есть кто-то прогнал официальную сборку через упаковщик, который вычистил «опасную» часть — тела методов Discord-логгера и сам URL вебхука (`DISCORD_WEBHOOK_URL` и `CHARS` теперь пустые строки). Вычистил грубо: тела заменил на `return` + нули, не поправив ни `exception_table`, ни стек-мэп-фреймы. Работоспособный код превратился в невалидный байткод.

---

## 3. Что именно исправлено

1. **Восстановлен валидный байткод** в пяти методах `holy/ru/utils/client/ThreadFactoryProvider`:
   `max_stack = 0`, `max_locals` — как было, код — одна инструкция `return`, `exception_table_length = 0`, атрибутов нет. Для прямолинейного кода без ветвлений стек-мэп-фреймы не нужны, поэтому класс проходит верификатор.
   Размер `Code`-атрибута: 13 байт вместо 59/223/153/516/157.
2. **Снята сломанная подпись.** Изменение любого байта ломает SHA1-дайджесты, и тогда JVM выдаёт `SecurityException: SHA1 digest error for ...`. Удалены `META-INF/ANDROID.SF`, `META-INF/ANDROID.RSA`, манифест пересобран без per-entry дайджестов.
3. **Версия** `1.0.0` → `1.0.1`, чтобы в Mod Menu было видно, что сборка пропатчена.

Ничего больше не тронуто: 1125 записей вместо 1127 (минус два файла подписи), порядок и содержимое остальных записей сохранены, `testzip()` — без ошибок, дубликатов нет, все 63 миксина на месте.

### Семантика заглушек

Все пять методов возвращают `void`, поэтому пустое тело не может дать `NullPointerException` у вызывающего кода. Что перестаёт работать:

- ежедневный счётчик запусков и отправка «диагностики» в Discord;
- «kill phrase» — случайная фраза после убийства и её отправка в вебхук;
- фоновый воркер (`executeWorker`).

Для игры это не важно, а для приватности — плюс: канал утечки данных закрыт. Сам URL вебхука в jar уже был пустой строкой, так что даже без патча отправка не сработала бы.

---

## 4. Доказательство, что патч рабочий

В песочнице поднят реальный JDK 25 (`jdk4py`) и написан крошечный верификатор `V.class` (грузит класс по имени; JVM прогоняет верификацию). Это ровно тот шаг, на котором падала игра.

| Проверка | Оригинал | Патч |
|---|---|---|
| `java -Xverify:all … V holy.ru.utils.client.ThreadFactoryProvider` | `VerifyError: Expecting a stack map frame … initializePool()V @1: nop` — **байт-в-байт как в вашем крашлоге** | `VERIFIED` |
| Тот же класс, загруженный **из самого jar** | — | `VERIFIED` (значит, подпись снята корректно, `SecurityException` нет) |
| Полный свип всех 779 классов | 586 OK, **1 BAD**, 192 SKIP | **587 OK, 0 BAD**, 192 SKIP |

`SKIP` (192 класса) — это классы, которые ссылаются на Minecraft, а его в тестовом classpath нет (`NoClassDefFoundError` / `ClassNotFoundException`); к целостности байткода это отношения не имеет.

Инструменты лежат в `analysis/tools/`: `cf.py` (парсер class-файлов), `mkverifier.py` (генератор верификатора), `patch_leonware.py` (патч + пересборка jar). Патч воспроизводим одной командой: `python3 analysis/tools/patch_leonware.py`.

---

## 5. Установка

1. Удалить из `mods/` старый `📎leonware 0.0.5.jar` (два мода с одним `id` Fabric не загрузит).
2. Положить `leonware-0.0.5-fixed.jar` в `mods/`.
3. Требования совпадают с профилем из крашлога: MC **1.21.11**, Fabric Loader **0.20.1** (нужно `>=0.19.2`), Fabric API `0.141.6+1.21.11`, Java **21**, Windows.

Проверка, что взяли правильный файл: в Mod Menu версия `HolyClient 1.0.1`, размер 45 638 978 байт, SHA-256 `9b69a21cad92854292383c6a347b489263c42dbd7db075d18d5d879e7f001f1c`.

Если после установки будет **другая** ошибка (уже не `VerifyError`) — пришлите новый крашлог: в этом jar осталась HWID-проверка `com/adl/nativeprotect`, и на пропатченной сборке она теоретически может отказать в запуске.

---

## 6. О чём стоит помнить

- **Это чит-клиент** (aura, aimassist, autocrystal, hitbox, velocity, triggers). На серверах с анти-читом — бан, на серверах с проверкой модов — кик.
- **HWID-привязка подписки** (`NativeProtect`, `getHwid`/`getSubsTime`) осталась нетронутой: пропатченный файл может потребовать действующую подписку либо отказать.
- **Перепаковка и переподпись** сторонним тулчейном означает, что содержимое могло меняться не только в этом классе. В данном случае проверены все 779 классов — других повреждений нет, но доверия к сборке это не добавляет.
- Оригинальный jar **не запускается вообще ни на какой машине** (ошибка детерминированная, не зависит от других модов и версии Java) — то есть проблема была не в совместимости, а в самом файле.
