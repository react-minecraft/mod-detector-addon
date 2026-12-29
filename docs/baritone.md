# Можно ли определить Baritone на Paper и Folia?

По данным, которые получает Mod Detector при обычном подключении, надёжно отличить клиент с Baritone нельзя. Правило по бренду Fabric затронуло бы и игроков без Baritone. Наличие Meteor также не доказывает установку или запуск Baritone.

## Проверка на Minecraft 1.21.11

Три клиента подключались к локальному стенду протокола 774 без запроса списка модов. Загрузку [Baritone Standalone Fabric 1.17.0](https://github.com/cabaletta/baritone/releases/tag/v1.17.0) проверили по журналу Fabric Loader. Сравнили клиентские `PLUGIN_MESSAGE` за фазу Configuration и первые семь секунд Play. Каждый клиент передал только бренд, без регистрации дополнительных каналов. Маршрут и добычу блоков не запускали.

| Клиент | Полученный `minecraft:brand` | Результат со штатным конфигом |
|---|---|---|
| Vanilla | `vanilla` | Нет совпадений |
| Fabric Loader 0.18.5 | `fabric` | Только Fabric |
| Тот же Fabric с Baritone 1.17.0 | `fabric` | Только Fabric |

Два сообщения Fabric совпали побайтно. Правило по этому признаку либо пропустит мод, либо сработает на обоих клиентах. Выборка демонстрирует риск ложного срабатывания, но не позволяет оценить частоту ошибок на других сборках.

## Откуда берутся идентификаторы

[DetectorListener](../platform/bukkit/src/main/java/com/g4vrk/modDetectorAddon/session/DetectorListener.java) передаёт в [PayloadScanner](../common/src/main/java/com/g4vrk/modDetectorAddon/match/PayloadScanner.java) клиентские `PLUGIN_MESSAGE` в Configuration и Play. Сканер учитывает первый бренд, список каналов из `minecraft:register` и идентификатор отдельного сообщения. Он игнорирует `minecraft:unregister` и не ищет названия модов внутри произвольных данных.

На 29 декабря 2026 года проверили исходники 38 [релизов Baritone](https://github.com/cabaletta/baritone/releases) от v1.6.3 до v1.20.0 и 21 ветки под Minecraft 1.16.5–26.3. В сетевых вызовах, миксинах и коде инициализации не нашли собственного сетевого бренда или канала Baritone. Версии мода и игры различаются, например [v1.17.0](https://github.com/cabaletta/baritone/blob/v1.17.0/gradle.properties) относится к Minecraft 1.21.11.

- **Fabric.** Значение `baritone` в [fabric.mod.json](https://github.com/cabaletta/baritone/blob/v1.17.0/fabric/src/main/resources/fabric.mod.json#L3) идентифицирует мод локально. [Fabric Loader](https://github.com/FabricMC/fabric-loader/blob/0.18.5/minecraft/src/main/java/net/fabricmc/loader/impl/game/minecraft/Hooks.java#L33-L44) подставляет в бренд `fabric`.
- **Forge.** В [mods.toml](https://github.com/cabaletta/baritone/blob/v1.17.0/forge/src/main/resources/META-INF/mods.toml#L16) записано `baritoe`. Список модов может прийти при специальном обмене Forge. В [1.20.1](https://github.com/MinecraftForge/MinecraftForge/blob/1.20.1/src/main/java/net/minecraftforge/network/HandshakeHandler.java#L211) клиент отвечает в Login, в [1.21.11](https://github.com/MinecraftForge/MinecraftForge/blob/1.21.11/src/main/java/net/minecraftforge/network/ForgePacketHandler.java#L91-L108) отвечает на `ModVersions` в Configuration. Обычный Paper/Folia такой обмен не инициирует. Само имя канала Forge не раскрывает список модов.
- **NeoForge.** В [neoforge.mods.toml](https://github.com/cabaletta/baritone/blob/v1.17.0/neoforge/src/main/resources/META-INF/neoforge.mods.toml#L16) тоже указано `baritoe`. При подключении к обычному серверу [клиент регистрирует каналы](https://github.com/neoforged/NeoForge/blob/21.11/src/client/java/net/neoforged/neoforge/client/network/registration/ClientNetworkRegistry.java#L256-L263). Локальный ID сам по себе туда не попадает.
- **Команды и движение.** [Обработчик команд](https://github.com/cabaletta/baritone/blob/v1.17.0/src/main/java/baritone/command/ExampleBaritoneControl.java#L61-L74) отменяет отправку распознанной команды в [миксине чата](https://github.com/cabaletta/baritone/blob/v1.17.0/src/launch/java/baritone/launch/mixins/MixinClientPlayNetHandler.java#L82-L97). Игрок может сам написать похожий текст. [Сетевой миксин](https://github.com/cabaletta/baritone/blob/v1.17.0/src/launch/java/baritone/launch/mixins/MixinNetworkManager.java#L51-L81) вызывает внутренние обработчики. [Повороты](https://github.com/cabaletta/baritone/blob/v1.17.0/src/main/java/baritone/behavior/LookBehavior.java#L137-L146) и [действия с блоками](https://github.com/cabaletta/baritone/blob/v1.17.0/src/main/java/baritone/utils/player/BaritonePlayerController.java#L60-L94) используют обычные механизмы игры. Схожие действия доступны игрокам и другим модам.

## Регрессия

На JDK 25 выполните `./gradlew :common:test --tests '*DefaultClientSignalsTest'`. [Тест](../common/src/test/java/com/g4vrk/modDetectorAddon/match/DefaultClientSignalsTest.java) читает штатный [config.yml](../common/src/main/resources/config.yml) и воспроизводит байты сообщений после ID пакета. Для Forge, NeoForge, LabyMod, Meteor, Simple Voice Chat и WorldEdit CUI используются синтетические входы. Отдельно проверяются подставленные локальные ID и текст в теле сообщения. Тест сравнивает полный список находок, отсутствие оснований для VL и политику оповещений без команд и кика.

Чтобы проверить другую версию, сравните два подключения с одинаковыми загрузчиком, настройками и набором модов, меняя только наличие Baritone. Убедитесь по журналу клиента, что мод загрузился. Сравните бренды и каналы по фазам соединения. Даже если отдельная сборка добровольно сообщит идентификатор, это самоотчёт клиента. Он не подтверждает использование автоматизации.
