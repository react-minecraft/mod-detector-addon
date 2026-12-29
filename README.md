<div align="center">

<a href="https://git.io/typing-svg"><img src="https://readme-typing-svg.demolab.com?font=Manrope&weight=700&size=38&pause=1000&color=782DFF&background=FFFFFF00&center=true&vCenter=true&width=700&lines=Mod+Detector+Addon" alt="Mod Detector Addon Typing SVG"/></a>

<p>Пассивное определение модов для React</p>

<p>
  <a href="https://github.com/react-minecraft/mod-detector-addon/blob/master/LICENSE">
    <img src="https://img.shields.io/github/license/react-minecraft/mod-detector-addon?style=plastic&logo=opensourceinitiative&logoColor=white" alt="License">
  </a>
  <a href="https://github.com/react-minecraft/mod-detector-addon/actions/workflows/build.yml">
    <img src="https://img.shields.io/github/actions/workflow/status/react-minecraft/mod-detector-addon/build.yml?branch=master&style=plastic&logo=github&logoColor=white" alt="Build">
  </a>
</p>

<p>
  <a href="https://react-ac.space"><img src="https://img.shields.io/badge/Website-EB2544?style=plastic&logo=googlechrome&logoColor=white" alt="Website"/></a>
  <a href="https://t.me/react_ac"><img src="https://img.shields.io/badge/Telegram-26A5E4?style=plastic&logo=telegram&logoColor=white" alt="Telegram"/></a>
  <a href="https://t.me/react_ac_support"><img src="https://img.shields.io/badge/Support-555555?style=plastic&logo=telegram&logoColor=white" alt="Support"/></a>
</p>

</div>

---

## Что это?

Аддон для [React](https://github.com/react-minecraft/plugin) на Paper и Folia. Через PacketEvents читает бренд клиента, регистрацию каналов и идентификаторы входящих сообщений. Не отправляет запросов клиенту и не сохраняет содержимое пакетов.

Совпадение означает лишь, что клиент сообщил известный идентификатор. Его можно подменить. Скрытый мод, который не сообщает о себе, не виден. По умолчанию аддон только оповещает наблюдателей.

**Baritone.** На Minecraft 1.21.11 чистый Fabric и Fabric с Baritone прислали одинаковый бренд. По нему нельзя установить наличие мода. [Что проверили и как повторить тест](docs/baritone.md).

## Команды

Можно использовать `/md` или `/moddetector`.

| Команда | Право | Что делает |
|---|---|---|
| `/md list <игрок>` | `react.moddetector.list` | Показывает совпадения текущего подключения |
| `/md history <игрок>` | `react.moddetector.history` | Показывает последние находки по нику, в том числе после выхода |
| `/md menu <игрок>` | `react.moddetector.list` | Открывает список модов при наличии [Menu Addon](https://github.com/react-minecraft/menu-addon) с MenuAPI |
| `/md reload` | `react.moddetector.reload` | Перечитывает конфиг и сбрасывает текущий список совпадений |

Для оповещений нужен включённый канал React Alerts и право `react.alerts`. Обход React и `react.bypass.mod-detector` отключают действия, начисление нарушений и запись в историю. При ошибке загрузки остаётся предыдущий конфиг.

## Конфиг

Файл `plugins/React/addons/mod-detector-addon/config.yml`. Пример с разными действиями для одного мода

```yaml
violations: false
alert: 'Клиент сообщил идентификатор мода — {mod}'
history:
  days: 30
  limit: 20

mods:
  Example:
    forbidden: false
    actions: [alert]
    signatures:
      - 'brand:example'
      - 'namespace:example'
      - id: 'channel:example:main'
        actions:
          - alert
          - command: 'say %player% — %mod%'
          - kick: 'Отключите %mod% перед входом'
```

- `channel` задаёт полный канал, `namespace` — часть до двоеточия, `brand` — бренд целиком. Приоритет у точного канала. Из сообщений о бренде учитывается первое.
- Список `actions` у сигнатуры заменяет общий список мода. Если оба отсутствуют, действует `[alert]`. Первое совпадение выбирает действия один раз на мод за подключение, в том числе при повторных пакетах и после `/md reload`.
- `alert` отправляет оповещение через React. `command` выполняется от консоли без начального слеша. `kick` отключает игрока с указанным сообщением после команд. Подстановки `%player%` и `%mod%` берутся из имени игрока и названия мода в конфиге. Для команд и истории принимаются только ники из 1–16 латинских букв, цифр и символов `_`.
- `[none]` оставляет совпадение в списке и истории без действий и нарушений. При `violations: true` проверка `mod-detector` может добавить 1 VL, только если совпали бренд и канал одного мода с `forbidden: true`.
- Локальная папка `history/` хранит по нику мод, время UTC и версию клиента. Запись асинхронная, без IP. `days` задаёт срок хранения от 1 до 3650 дней, `limit` — от 1 до 100 записей на игрока. Очистка выполняется при загрузке, раз в час и при обращении к истории.

## Установка

1. Установите React с API 2 и PacketEvents на Paper 1.16.5+ или Folia. Для меню добавьте Menu Addon. Остальные команды работают без него.
2. Соберите аддон или скачайте артефакт `react-artifacts` из [GitHub Actions](https://github.com/react-minecraft/mod-detector-addon/actions/workflows/build.yml).
3. Положите `mod-detector-addon-bukkit-<версия>.jar` в `plugins/React/addons/`.
4. Перезапустите сервер или выполните `/react reboot addons`.

## Сборка

Для сборки нужен JDK 25.

```bash
./gradlew clean build
```

Готовый JAR лежит в `platform/bukkit/build/libs/`.

## Лицензия

См. [LICENSE](LICENSE).
