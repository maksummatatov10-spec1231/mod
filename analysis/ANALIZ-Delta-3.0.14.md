# Разбор `aethereal.jar` — что это и почему оно ломает все остальные моды

Файл: `analysis/aethereal.jar`
Размер: 52 677 487 байт
SHA-256: `c23089a67eabd6bfadef4b121923459a553ab8c1a4a9e182fedd5b4c1946ca61`
(файл с Google Drive, GitHub Release `123` и из коммита `0c6b56c` — **один и тот же**, хеши совпали)

---

## 1. Это не «Aethereal»

Внутри `fabric.mod.json`:

| Поле | Значение |
|---|---|
| `id` | **`delta`** |
| `version` | **3.0.14** |
| `name` | **Delta** |
| `description` | `https://deltadlc.xyz/` |
| `authors` | `dezzDev`, `fruz` |
| `environment` | `client` |
| `entrypoint` | `platform.Initializer` |
| `license` | `Minecraft EULA` |
| `contact.homepage` | `https://fabricmc.net/` (мусор от шаблона) |
| `suggests` | `{"another-mod": "*"}` (мусор от шаблона) |

`deltadlc.xyz` — это **платный чит-клиент Delta** для Minecraft. Название «Aethereal» — переименование при перепродаже: внутри jar есть строка `https://funpay.com/orders/` и `https://funpay.com`, то есть сборка продавалась через FunPay. Пакет обфусцированного ядра тоже назван `aethereal/` — так «переклеили» имя, но `fabric.mod.json` выдали настоящий исходник.

Дополнительные признаки пересборки/перепродажи:
- `offline/Diagnostics.class` с константой `OFFLINE_LIFECYCLE_REPAIR invoking original ModuleProvider.setup` — это патч «оффлайн-лицензии» (обход проверки лицензии).
- `exclusion/privacy/BlockedExternalOperations2aa4df801e86.class` — «мёртвый» класс-заглушка с текстом `External client operation disabled in this build` (антитампер).
- Манифест: `Fabric-Loom-Version: 1.15.4`, `Fabric-Loader-Version: 0.18.4`, `Fabric-Minecraft-Version: 1.21.11`, `Fabric-Mixin-Version: 0.17.0+mixin.0.8.7`, `Fabric-Mapping-Namespace: intermediary`.

---

## 2. Что внутри

| Что | Количество / детали |
|---|---|
| Всего `.class` | 963 |
| Ядро `aethereal/` | 804 класса (обфусцировано) |
| Каркас `platform/` | 135 (читаемые имена: `api`, `client/providers/draw/fonts`, `client/providers/cosmetics`) |
| Миксины | **82** обычных + **31** клиентских (из них 27 `@Accessor`, 2 `@Invoker`) |
| `delta.mixins.json` | `required: true`, `priority: 999`, `mixinPriority: 999`, `compatibilityLevel: JAVA_21`, `injectors.defaultRequire: 1` |
| Инъекторы в миксинах | 67 `@Inject`, **15 `@Redirect`**, 9 `@ModifyArg`, 9 `@ModifyReturnValue`, 4 `@ModifyExpressionValue`, 3 `@WrapOperation`, 3 `@ModifyVariable`, 1 `@ModifyConstant`, `@Overwrite` — 0 |
| `delta.accesswidener` | `accessWidener v1 intermediary`, 34 `accessible` + 7 `mutable` |
| Вложенные моды (JiJ) | `baritone-api-fabric-1.17.0` (id `baritone`), `geckolib-fabric-1.21.11-5.4.4` (id `geckolib`), `nether-pathfinder-1.6` (id `dev_babbaj_nether-pathfinder`) |
| Нативные библиотеки | `delta-native-121.dll` — **21.8 МБ**, PE x64, 13 секций (3 из них с мусорными именами: `.2Yi`, `.-hB`, `.pF&` — упаковщик); `win32-x86-64/discord-rpc.dll` — 392 КБ |
| Зависимости | `fabricloader >=0.16.5`, `minecraft ~1.21.11`, `java >=21`, `fabric-api *` |

### Ключевая находка: ядро зашифровано и «прибито» к нативной DLL

В манифесте написано, что мод собран в namespace `intermediary`, но в jar **нет ни одного** имени вида `net/minecraft/class_XXXX` (0 вхождений). Вместо них все внешние ссылки заменены на `g/…`:

- `g/Object`, `g/String`, `g/Integer`, `g/Boolean`, `g/invoke/MethodHandles$Lookup`
- `g/spongepowered/asm/mixin/Mixin`, `g/spongepowered/asm/mixin/injection/Inject`, `g/…/CallbackInfo`
- цели миксинов: `@Mixin(value = Lg/Cjr1lkFsK7HvUZM8;)` — **несуществующий пакет** `g/`, его нет в jar (0 записей)

При этом `platform/` использует нормальные имена (`java/lang/Object`), а `aethereal/` — искажённые. То есть исходная сборка была нормально отремаплена, а потом **упаковщик переписал все внешние ссылки в приватный namespace `g/`** и зашифровал строки (все вызовы идут через `invokedynamic` с мусорными именами bootstrap-методов: `r7phwgd`, `m4dtlkuyu`, `crb6rb3pbei`…).

Расшифровка имён живёт в DLL: `aethereal/NativeMethodLookup` содержит нативный метод `jc$bind()[B` (таблица соответствий), `lookupIn(String)` (через `String.replace(char, char)` и `Class.forName`) и `MethodHandles.privateLookupIn`, плюс жёстко зашитый build-id `6f9000-1fb0c6d7`.

**Практический вывод:** jar без `delta-native-121.dll` неработоспособен вообще, а DLL — только Windows x64. Ни одна строка кода ядра не может быть прочитана/поправлена без реверса упаковщика.

### Второй явный баг сборки

`offline/Diagnostics.class` скомпилирован под **Java 25** (major version **69**), при том что мод объявляет `"java": ">=21"`, а все остальные 962 класса — Java 21 (major 65). На стандартной для MC 1.21.11 Java 21 этот класс даёт `UnsupportedClassVersionError` при загрузке. Вызывается он из `aethereal/dg/c.class` (ModuleProvider) на инициализации — то есть падение происходит сразу на старте.

Ещё: в jar лежат классы `org/json/JSONObject` (используются в 5 классах: `aethereal/dg/c`, `aethereal/ac/c`, `aethereal/bu/a`), но самого `org/json` в jar **нет** (0 записей) и нет его ни в одном вложенном jar. То есть либо автор рассчитывал найти его в classpath (чего в ваниле нет), либо это ещё один сломанный участок сборки.

---

## 3. Почему «все остальные моды становятся несовместимыми»

Причин шесть, и они складываются. Три дают именно экран **«Incompatible mods found»**, три — краш с обвинением чужого мода.

### 3.1. Вложенные `geckolib` и `baritone` — конфликт версий (главная причина экрана «несовместимо»)

Мод тащит внутри себя полноценные моды с теми же id: **`geckolib` 5.4.4** и **`baritone` 1.17.0**.

Fabric при загрузке сливает их с тем, что лежит у вас в `mods/`. Дальше:
- если у вас стоит другая версия GeckoLib (а её требует половина модпака — GeckoLib есть у ~30 % модов), Fabric выбирает одну версию из двух, и мод, которому нужна другая, объявляется **несовместимым**;
- вложенный GeckoLib объявляет `minecraft >=1.21.11` и `fabric-api >=0.139.4+1.21.11` — если у вас GeckoLib стоит отдельно и он старее, вы получите «требуется … , найдено …»;
- если у вас уже есть Baritone (свой или из другого клиента) — тот же id `baritone`, конфликт по версии.

Именно это и выглядит как «поставил один мод — и все остальные стали несовместимы».

### 3.2. Жёсткий пин версий

`minecraft: "~1.21.11"` — работает **только** на 1.21.11 (на 1.21.10/1.22 не запустится), `fabricloader >=0.16.5`, `java >=21`. Любое расхождение → мод-виновник попадает в список несовместимых, а Fabric любит показывать в этом списке соседей.

### 3.3. `required: true` + 82 обязательных миксина с `defaultRequire: 1`

`defaultRequire: 1` означает: если **хоть одна** точка инъекции не применилась — это фатальная ошибка, а не предупреждение. А у мода **15 `@Redirect`**, 9 `@ModifyArg`, 9 `@ModifyReturnValue`, 4 `@ModifyExpressionValue` и 3 `@WrapOperation` на горячих ванильных методах.

Два мода, делающие `@Redirect` на **один и тот же** вызов, несовместимы в принципе — Mixin падает с `Critical injection failure` / `Redirect conflict`. Так как `priority: 999` (применяется последним), Delta перебивает чужие инъекции, и краш-отчёт указывает на **другой** мод как на нарушителя. Это ровно ваш симптом «этот мод делает все остальные несовместимыми».

### 3.4. Access widener на 41 член

`delta.accesswidener` глобально расширяет доступ к 34 членам и разрешает менять 7 полей (`mutable`). Это меняет поведение для **всех** модов сразу: чужой миксин, рассчитывавший на `final`/`private`, ломается или начинает вести себя иначе. Плюс формат `v1` — устаревший.

### 3.5. Нативные библиотеки только под Windows x64

`delta-native-121.dll` + `win32-x86-64/discord-rpc.dll`. На Linux/macOS (Steam Deck, macOS) — мгновенный краш. DLL ещё и распаковывается в `java.io.tmpdir` с проверкой размера и CRC и сверкой build-id: если файл в jar тронут — `aethereal: failed to load native library`.

### 3.6. Только клиент + чит-функции

`environment: client` — на сервере не запустится. И это чит-клиент: killaura/ESP/scaffold и т.п. на любом сервере с анти-читом = бан, а на серверах с мод-проверкой — отказ в подключении.

---

## 4. Можно ли починить, чтобы другие моды стали совместимы?

Коротко: **практически нет.** По пунктам.

| Проблема | Технически исправимо? | Реальность |
|---|---|---|
| Вложенные GeckoLib/Baritone | Да, вырезать `META-INF/jars/*` и записи `"jars"` | Но `geckolib` нужен самому Delta: 4 класса (`platform/client/providers/cosmetics/Cosmetic`, `CosmeticsGeoModel`, `CosmeticsProvider`, `CosmeticsRenderer`) ссылаются на `software/bernie`. `baritone` нужен 5 классам. Вырезав — получите `NoClassDefFoundError` при открытии меню косметики/Bot. Полурабочий мод |
| Пины версий | Да, отредактировать `fabric.mod.json` | Бесполезно: код собран под конкретные intermediary-имена 1.21.11 и приватный namespace `g/`. Смена пина ничего не чинит |
| 113 обязательных миксинов, `priority 999` | Только `required: false` | Это отключит **все** инъекции Delta без разбора — клиент просто перестанет работать (все его функции висят на этих миксинах) |
| `@Redirect`-конфликты | Только правка байткода каждого миксина | Байткод зашифрован упаковщиком, имена — `g/…`, восстановление = полный реверс |
| Java 25 класс `offline/Diagnostics` | Формально да (перекомпилировать под 21) | Это часть патча оффлайн-лицензии; плюс любая правка меняет CRC/jar-identity, а загрузчик нативной библиотеки сверяет build-id (`6f9000-1fb0c6d7`) и откажется работать |
| Нативные DLL под Windows | Нет | Нужны сборки под Linux/macOS, которых в jar нет |

Три «блокера», которые делают патч бессмысленным:

1. **Ядро зашифровано.** Все 804 класса `aethereal/` ссылаются на несуществующий пакет `g/`; соответствие «`g/…` → настоящий класс» отдаёт нативная DLL через `jc$bind()`. Без реверса DLL вы не можете ни прочитать, ни изменить ни одного миксина.
2. **Антитампер.** `exclusion/privacy/BlockedExternalOperations…`, build-id в загрузчике, проверка размера/CRC нативной библиотеки, `offline/Diagnostics` как отдельный загрузочный слой. Любая правка → «aethereal: failed to load native library» или отказ инициализации.
3. **Это закрытый платный продукт.** Лицензия в манифесте — `Minecraft EULA`; распространение/модификация чужого платного клиента нарушает и EULA, и авторские права. Плюс сам файл — перепакованная «оффлайн»-версия с обходом лицензии, то есть доверять 21 МБ natively-упакованного кода без исходников нельзя в принципе (анализ показал: строки зашифрованы, сетевой активности в открытом виде нет, но и проверить её невозможно).

**Вердикт:** мод нельзя «подружить» с остальными. Это не баг конфигурации, а конструкция: приватный namespace, нативный распаковщик, 113 обязательных инъекций с максимальным приоритетом и три вложенных мода с фиксированными версиями. Максимум, чего можно добиться — вырезать `META-INF/jars/*` и поставить `required: false`; получится неработающий Delta и, возможно, живой остальной модпак. Для чит-клиента это бессмысленный обмен.

---

## 5. Что делать

1. **Не ставить этот jar в основной инстанс.** Если он нужен — отдельный профиль/инстанс **только** с ним, Fabric Loader ≥0.16.5, Java 21, MC строго 1.21.11, Windows x64.
2. **Не собирать модпак вокруг него.** Конфликт с GeckoLib/Baritone и `@Redirect`-конфликты не лечатся настройками.
3. Понимать риски: чит-клиент = бан на серверах; сборка с обходом лицензии и нативным упаковщиком = непроверяемый код; перепродажа через FunPay = никакой поддержки и обновлений под новые версии.
4. Если нужны функции (косметика, оптимизация, HUD) — брать открытые аналоги: Sodium, Iris, Lithium, FerriteCore, ModernFix, Zoomify и т.д.
5. Если хочется точно узнать, что именно Fabric назвал несовместимым — пришлите `crash-reports/crash-*.txt` или `logs/latest.log`: по нему видно, это «Incompatible mods» (пункты 3.1/3.2) или «Critical injection failure» (пункт 3.3).

---

## 6. Сводка одной строкой

`aethereal.jar` = переименованный **Delta 3.0.14** (чит-клиент с deltadlc.xyz, перепродажа через FunPay), собранный под MC 1.21.11 / Java 21, но с ядром, зашифрованным нативным упаковщиком (21.8 МБ DLL, приватный namespace `g/`), 113 обязательными миксинами с приоритетом 999, access widener'ом на 41 член, вложенными GeckoLib 5.4.4 и Baritone 1.17.0 и одним классом под Java 25. Совместимость с другими модами не восстанавливается — ни настройками, ни патчем jar.
