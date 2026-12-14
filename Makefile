# Fervo TV — сборка, тесты и выпуск. `make` или `make help` — список целей.
# Обёртка над ./gradlew. Ключ подписи release — из signing/ (в git не попадает) или переменных FERVO_* (см. docs/BUILD.md).

JAVA_HOME    ?= $(HOME)/.local/share/jdk-17
ANDROID_HOME ?= $(HOME)/Android/Sdk
export JAVA_HOME ANDROID_HOME
export PATH := $(JAVA_HOME)/bin:$(PATH)

GRADLE    := ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain
# Agents set TEST_FILTER; ordinary human commands retain their full test selection.
CHECK_DEADLINE ?= 720
DEVICE_DEADLINE ?= 300
TEST_FILTER ?=
DEVICE_MODE ?=
SCOPED = tools/run-scoped-check.py --deadline $(CHECK_DEADLINE)
HOST = $(SCOPED) --filter all --
TEST_ARGS ?=
ADB       := $(ANDROID_HOME)/platform-tools/adb
APKSIGNER  = $(lastword $(sort $(wildcard $(ANDROID_HOME)/build-tools/*/apksigner)))
PKG       := io.github.divarion_d.fervotv
PKG_DEBUG := $(PKG).debug
ACTIVITY  := app.iptvplayer.MainActivity
VERSION   := $(shell sed -n 's/.*versionName = "\(.*\)".*/\1/p' build.gradle.kts)
DIST      := dist
MEDIA_BIND ?= 0.0.0.0
MEDIA_PORT ?= 8765

APK_RELEASE := platforms/android/build/outputs/apk/release/app-tv-release.apk
APK_DEBUG   := platforms/android/build/outputs/apk/debug/app-tv-debug.apk

.DEFAULT_GOAL := help
.PHONY: help version test test-fast test-ui test-ui-host test-ui-build test-ui-device test-media-fixtures lint check check-hardcoded-text media-fixtures media-serve ffmpeg-audio debug release bundle dist ci-release \
        verify install install-debug uninstall uninstall-debug run run-debug devices clean

help: ## Список целей
	@echo "Fervo TV $(VERSION). Использование: make <цель>"
	@grep -E '^[a-z-]+:.*## ' $(MAKEFILE_LIST) | awk 'BEGIN{FS=":.*## "}{printf "  %-15s %s\n",$$1,$$2}'

version: ## Текущая версия (versionName из build.gradle.kts)
	@echo $(VERSION)

local.properties:
	@echo "sdk.dir=$(ANDROID_HOME)" > $@

# --- Тесты и проверки ---

test: local.properties ## Все unit-тесты (debug и release, все модули)
	$(HOST) $(GRADLE) test

test-fast: local.properties ## Unit-тесты только ядра, debug — быстрый прогон
	$(SCOPED) --filter "$(if $(strip $(TEST_FILTER)),$(TEST_FILTER),all)" -- $(GRADLE) :core:testDebugUnitTest $(if $(strip $(TEST_FILTER)),--tests "$(TEST_FILTER)") $(TEST_ARGS)

test-ui: test-ui-host ## Совместимый псевдоним для test-ui-host

test-ui-host: local.properties ## Host UI-тесты универсального app-tv, debug
	$(SCOPED) --filter "$(if $(strip $(TEST_FILTER)),$(TEST_FILTER),all)" -- $(GRADLE) :app-tv:testDebugUnitTest $(if $(strip $(TEST_FILTER)),--tests "$(TEST_FILTER)") $(TEST_ARGS)

test-ui-build: local.properties ## Собрать изолированное .uitest-приложение и instrumentation APK без устройства
	$(HOST) $(GRADLE) :app-tv:assembleUiTest :app-tv:assembleUiTestAndroidTest $(TEST_ARGS)

test-ui-device: ## Один Class#method из TEST_FILTER, готовые APK; сначала test-ui-build
	@test -n "$(strip $(ANDROID_SERIAL))" || { echo "Укажите устройство: make test-ui-device ANDROID_SERIAL=<serial>"; exit 2; }
	ANDROID_SERIAL="$(ANDROID_SERIAL)" ADB="$(ADB)" tools/run-scoped-check.py --kind device --deadline $(DEVICE_DEADLINE) --filter "$(TEST_FILTER)" $(if $(DEVICE_MODE),--mode $(DEVICE_MODE))

lint: local.properties ## Lint всех модулей
	$(HOST) $(GRADLE) lint

check: local.properties ## То же, что CI на каждый коммит: тесты + lint + debug-сборка
	$(HOST) $(GRADLE) testDebugUnitTest lintDebug assembleDebug

check-hardcoded-text: ## Найти строки интерфейса, заданные прямо в коде и XML
	python3 tools/check-hardcoded-text.py

test-media-fixtures: ## Тесты медиастенда с реальным кодированием и HTTP (нужны ffmpeg и ffprobe)
	$(SCOPED) --kind media --filter all -- python3 -m unittest discover -s tools/tests -p 'test_media*.py' -v

media-fixtures: ## Постоянный набор форматов видео, аудио и субтитров для проверок
	$(SCOPED) --kind media --filter finite-fixtures -- python3 tools/media-fixtures.py --reuse-existing

media-serve: media-fixtures ## HTTP-медиастенд на CHECK_DEADLINE секунд, отдельный lock (порт 8765)
	$(SCOPED) --kind server --filter http-fixtures -- python3 tools/media-test-server.py --bind $(MEDIA_BIND) --port $(MEDIA_PORT)

ffmpeg-audio: ## Пересобрать Media3 FFmpeg AAR (NDK r26b, LGPL audio decoders)
	$(HOST) tools/build-media3-ffmpeg.sh

# --- Сборки ---

debug: local.properties ## Универсальный debug APK для TV и телефонов
	$(HOST) $(GRADLE) :app-tv:assembleDebug
	@ls -lh $(APK_DEBUG)

release: local.properties ## Подписанный универсальный release APK → dist/
	$(HOST) $(GRADLE) :app-tv:assembleRelease
	@test -f $(APK_RELEASE) || { echo "Нет подписанного APK: настройте ключ (docs/BUILD.md → «Ключ подписи»)"; exit 1; }
	@mkdir -p $(DIST)
	cp $(APK_RELEASE) $(DIST)/FervoTV-$(VERSION).apk
	@ls -lh $(DIST)/*.apk

bundle: local.properties ## AAB для Google Play (app-tv) → dist/
	$(HOST) $(GRADLE) :app-tv:bundleRelease
	@mkdir -p $(DIST)
	cp platforms/android/build/outputs/bundle/release/app-tv-release.aab $(DIST)/FervoTV-$(VERSION).aab
	@ls -lh $(DIST)/*.aab

dist: release bundle verify ## APK + AAB + проверка подписи → dist/

ci-release: local.properties ## Как release.yml: тесты, lint, APK, проверка подписи → dist/
	$(HOST) $(GRADLE) testReleaseUnitTest lintRelease
	$(MAKE) release
	$(MAKE) verify

verify: ## Проверить подпись APK в dist/
	@ls $(DIST)/*.apk >/dev/null 2>&1 || { echo "В $(DIST)/ нет APK: сначала make release"; exit 1; }
	@for f in $(DIST)/*.apk; do echo "== $$f"; "$(APKSIGNER)" verify --print-certs "$$f" | grep -E "DN|SHA-256"; done

# --- Устройство (adb) ---

devices: ## Подключённые устройства
	$(ADB) devices -l

install: release ## Собрать и поставить release на устройство (данные сохраняются)
	$(ADB) install -r $(APK_RELEASE)

install-debug: local.properties ## Собрать и поставить debug — отдельное приложение «Fervo TV debug» рядом с release
	$(HOST) $(GRADLE) :app-tv:assembleDebug
	$(ADB) install -r $(APK_DEBUG)

uninstall: ## Удалить приложение с устройства (вместе с данными!)
	$(ADB) uninstall $(PKG)

uninstall-debug: ## Удалить debug-приложение с устройства
	$(ADB) uninstall $(PKG_DEBUG)

run: ## Запустить приложение на устройстве
	$(ADB) shell am start -n $(PKG)/$(ACTIVITY)

run-debug: ## Запустить debug-приложение на устройстве
	$(ADB) shell am start -n $(PKG_DEBUG)/$(ACTIVITY)

# --- Уборка ---

clean: ## Удалить результаты сборки и dist/ (на NTFS gradle clean иногда не может удалить lint-cache — это не страшно)
	-$(HOST) $(GRADLE) clean
	rm -rf $(DIST)
