// Pure freshness logic, shared by the page and the Node tests.
(function (root) {
  const STALE_AFTER = 90; // seconds: three missed 30 s updates

  function evaluate(data, elapsedMs) {
    const now = Date.parse(data.server_time) + elapsedMs; // server clock, not the viewer's
    const age = (t) => (t ? Math.max(0, (now - Date.parse(t)) / 1000) : null);
    const contactAge = age(data.received_at);
    const fixAge = age(data.recorded_at);
    const online = contactAge !== null && contactAge <= STALE_AFTER;
    const fixFresh = fixAge !== null && fixAge <= STALE_AFTER;
    let level, label;
    if (contactAge === null) [level, label] = ['bad', 'No data received yet'];
    else if (!online) [level, label] = ['bad', 'STALE: phone is not reporting'];
    else if (data.gps_ok && fixFresh) [level, label] = ['good', 'Live'];
    else if (fixAge === null) [level, label] = ['warn', 'Phone online, waiting for first GPS fix'];
    else [level, label] = ['warn', 'Phone online, no GPS fix: showing old position'];
    return { level, label, online, fixFresh, contactAge, fixAge, gps: online && data.gps_ok && fixFresh };
  }

  function ago(s) {
    if (s === null) return '—';
    if (s < 60) return Math.floor(s) + ' s ago';
    if (s < 3600) return Math.floor(s / 60) + ' min ago';
    if (s < 86400) return Math.floor(s / 3600) + ' h ago';
    return Math.floor(s / 86400) + ' days ago';
  }

  const api = { evaluate, ago, STALE_AFTER };
  if (typeof module !== 'undefined') module.exports = api;
  else root.Status = api;
})(this);
