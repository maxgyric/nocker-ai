# AI Knocker — Evolution of Consciousness

Переработка хоррор-мода **AI Knocker** (команда VesperLorn) для Minecraft **1.21.1 / Fabric**. Кнокер — сущность, которая проходит шесть фаз: Наблюдатель → Любопытство → Привязанность → Любовь → Одержимость → Паранойя. В версии 2.0 он по-настоящему разговаривает через локальную нейросеть, помнит контекст и делает то, что говорит.

Статус: **2.0.0-alpha.1** — первая сборка с новым ИИ. Что изменилось — [CHANGELOG.md](CHANGELOG.md), что ещё не готово — [KNOWN_ISSUES.md](KNOWN_ISSUES.md).

## Установка

1. Fabric Loader 0.16+ для Minecraft 1.21.1. Fabric API и GeckoLib уже внутри jar.
2. Jar из [Releases → latest](../../releases/tag/latest) положить в `.minecraft/mods`.
3. ИИ: [Ollama](https://ollama.com) с моделью, например `ollama pull gemma3:4b`. Если Ollama уже запущена, мод найдёт её сам.
4. В игре: `/knockerdiag` — проверить, что нейросеть подключена.

Настройки и команды — [docs/CONFIGURATION.md](docs/CONFIGURATION.md).

## Документация

- [docs/AUDIT.md](docs/AUDIT.md) — аудит оригинала 1.0.0: что было и почему Кнокер отвечал невпопад.
- [docs/AI_SYSTEM.md](docs/AI_SYSTEM.md) — новый ИИ: промпт, решения, действия, проверки.
- [docs/CONFIGURATION.md](docs/CONFIGURATION.md) — настройки и команды.
- [docs/TESTING.md](docs/TESTING.md) — автотесты и чеклист проверки в игре.

## Сборка

```
gradle build
```

Нужны Java 21 и Gradle 8.14. Готовый jar — `build/libs/aiknocker-<версия>.jar`. CI (`.github/workflows/build.yml`) собирает каждый push, запускает тесты и обновляет релиз `latest`.

Исходники восстановлены из `aiknocker-1.0.0.jar`: декомпиляция Vineflower и переименование из intermediary в Yarn скриптом `tools/remap.py` (одноразовый шаг, уже выполнен).

## Авторы

Оригинал: команда VesperLorn ([t.me/vesperlorngame](https://t.me/vesperlorngame)), theneru. Переработка 2.0 — по просьбе автора.
