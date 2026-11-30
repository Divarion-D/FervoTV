# FERVOTV-22: восстановление слияния W1

База эпики: `40005b523492de3a7efff6ada33711e79247cf9c`. Рабочее дерево перед работой чистое, незавершённого мержа нет. Обе проверки `git merge-base --is-ancestor feature/FERVOTV-24 HEAD` и `feature/FERVOTV-23 HEAD` вернули 1.

Последовательно выполнены `git merge --no-ff --no-commit` и коммиты после просмотра staged diff:
- FERVOTV-24 `d09467f7717ca00e647a3d93d90ed1957261ca3b` → merge `d21163e`.
- FERVOTV-23 `e4dfe6710fa6c1555e3d936f9c9ec5701cb9b8be` → merge `af5235d`.

Оба слияния автоматические: конфликт не воспроизвёлся на текущих вершинах. Ручных изменений production/тестов нет. F24 меняет SubtitlePickerUiTest, F23 — core player и его тесты; пересечение только в миграции документов конвейера. Сохранены F24-CHECK и дополнения F23 в REPORT/PLAN. Другие feature-ветки не сливались и не изменялись.

Проверки по TASK: сверены критерии, ownership и cleanup в отчётах подзадач. F24-CHECK сообщает compile app Kotlin и 3 SAF host PASS; REPORT F23 сообщает compile core и 8 host PASS, во всех описанных успешных запусках live_descendants=[], cleanup_errors=[]. Это результаты подзадач, не новые прогоны объединённой ветки. Staged diff --check чистый, конфликтных маркеров в изменённых Kotlin/PLAN/F24-CHECK нет.

Повторные Gradle/host/ADB проверки неизменённого кода пропущены согласно TASK. Полный suite, release gate, deployment, эмуляторы не запускались. Собственных фоновых процессов не создавалось.

Границы: F24 принят в SAF-scope; runtime subtitle offset остаётся FERVOTV-35/36/29. Явный Auto/Stereo и tunneling переданы FERVOTV-25. Phone/forced-TV, физический TV/ресивер, HDMI/ARC/Bluetooth и реальные задержки этим слиянием не проверены. Остальные волны не реализовывались; передача эпики в In Review по запросу владельца не означает их завершения.
