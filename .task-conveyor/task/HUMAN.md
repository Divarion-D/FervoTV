
## FERVOTV-29 — требуется разбор арбитра

- После освобождения общего `/tmp/fervotv-p0p3-host.lock` разрешить один новый ограниченный build androidTest/APK: предыдущая попытка exit 124 через 30.088s, Gradle не стартовал. Затем выполнить только семь новых методов по одному в phone/phone-forced-tv, deadline 300s, serial-lock, Awake и owned server/reverse cleanup; команды и границы в `.task-conveyor/task/F29-CHECK.md`. Компиляция и все device-сценарии пока BLOCKED; не считать задачу принятой.
- После сборки дополнить проверку настоящих системных SAF OpenDocument/CreateDocument/grants и OS PiP/Activity lifecycle: текущие тесты покрывают content URI, PiP layout и session lifecycle напрямую, системный маршрут ими не доказан.
- Нужна акустическая проверка синтетического MKV-DTS/остальных форматов человеком на телефоне; выбранный audio track/AudioTrack не подтверждает слышимый звук. Для issue #1 нужен Android 15: доступный телефон API33, issue не закрывать по его результату.
- USB audio и physical TV/HDMI/ARC/HDR требуют соответствующего оборудования; оставить отдельными manual gates, без PASS по forced-TV UI.
