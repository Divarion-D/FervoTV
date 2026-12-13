'use strict';
window.Pilot = (function () {
    var port, counter = 0, pending = Object.create(null);
    var ready = new Promise(function (resolve, reject) {
        var startup = setTimeout(function () { reject(new Error('BRIDGE_TIMEOUT')); }, 8000);
        window.addEventListener('message', function (event) {
            if (port || event.data !== 'fervo-pilot-v1' || event.ports.length !== 1) return;
            port = event.ports[0];
            port.onmessage = function (message) {
                var response = JSON.parse(message.data);
                var finish = pending[response.id];
                if (response.v === 1 && finish) finish(response);
            };
            clearTimeout(startup);
            resolve();
        });
    });
    function call(op, args) {
        return (port ? Promise.resolve() : ready).then(function () {
            return new Promise(function (resolve, reject) {
                var id = String(++counter);
                var timer = setTimeout(function () {
                    delete pending[id];
                    reject(new Error('TIMEOUT'));
                }, 15000);
                pending[id] = function (response) {
                    delete pending[id];
                    clearTimeout(timer);
                    if (response.error) reject(new Error(response.error));
                    else resolve(response.value);
                };
                port.postMessage(JSON.stringify({v: 1, id: id, op: op, args: args || {}}));
            });
        });
    }
    return {call: call};
}());
