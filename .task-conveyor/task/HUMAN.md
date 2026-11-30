- После освобождения /tmp/fervotv-p0p3-host.lock выполнить ограниченные compile core/app-tv и фильтры PlayerSessionTest/ExternalPlayerTest из REPORT.md: единственная попытка завершилась до запуска Gradle (exit 124, 30.063s), автоматический повтор запрещён TASK.md. Нужен фактический host-результат до приёмки.

---

Унаследованный контекст эпики (сохранён без изменений):

- Остался только PlayerSettingsUiTest.displayAndAudioOutputControlsKeepSafeDefaults: на merged W3 HEAD 18c9bdc5aa4ef26c8e8da96627517b3880afea5f UI не стартовал, compileDebugUnitTestKotlin не разрешил androidx.concurrent:concurrent-futures:1.1.0 (concurrent-futures-1.1.0.jar отсутствует в прежнем offline cache). Для следующего отдельного назначения нужен доступный штатный JAR UI classpath и один этот UI-метод под прежними host-lock/runner720/env/init/heaps; без повторения API25/старых PASS. Точный DisplayPolicyTest.engineReceivesStereoAndBoundedPauseHonorsUserPauseAndDetach[25] закрыт JUnit:1 PASS/0 skip, API34 не запускался. Новый runner run-cobh4p4o exit1/365.335s, live_descendants=[],cleanup_errors=[]; повторов после ошибки нет. Evidence/команда/counts/PLR-023/014: F22-W3-CHECK.md и .gradle/scoped-check/w3-f25-remainder/. Полного host/фазы/hardware/tunneling PASS нет; FERVOTV-37 и FERVOTV-32 остаются отдельными.
