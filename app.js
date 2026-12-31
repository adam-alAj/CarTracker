(function () {
  const $ = (id) => document.getElementById(id);
  const POLL_MS = 15000;
  let key = readKey();
  let data = null, fetchedAt = 0, netError = '', map = null, marker = null, circle = null, shown = '';
  let timer = null, busy = false;

  function store(value) {
    try {
      value ? localStorage.setItem('ct-key', value) : localStorage.removeItem('ct-key');
    } catch (e) { /* private mode: key lasts for this tab only */ }
  }

  // A link ending in #k=<key> signs in once. The fragment never reaches any server.
  function readKey() {
    const m = location.hash.match(/^#k=([A-Za-z0-9_-]+)$/);
    if (m) {
      store(m[1]);
      history.replaceState(null, '', location.pathname);
      return m[1];
    }
    try { return localStorage.getItem('ct-key') || ''; } catch (e) { return ''; }
  }

  function showLogin(message) {
    clearTimeout(timer);
    data = null;
    $('app').hidden = true;
    $('login').hidden = false;
    $('login-error').textContent = message || '';
  }

  async function poll() {
    clearTimeout(timer);
    if (!key || busy) return;
    busy = true;
    const used = key;
    try {
      const res = await fetch(CONFIG.url + '/rest/v1/rpc/get_location', {
        method: 'POST',
        headers: { apikey: CONFIG.key, 'Content-Type': 'application/json' },
        body: JSON.stringify({ p_viewer_key: used }),
        cache: 'no-store',
        signal: AbortSignal.timeout(10000),
      });
      if (used !== key) return;
      if (res.status === 401 || res.status === 403) {
        key = '';
        store('');
        return showLogin('Access key rejected.');
      }
      if (!res.ok) throw new Error('server error ' + res.status);
      data = await res.json();
      fetchedAt = performance.now();
      netError = '';
    } catch (e) {
      netError = 'Cannot reach the server. Showing the last data received.';
    } finally {
      busy = false;
    }
    $('login').hidden = true;
    $('app').hidden = false;
    render();
    if (!document.hidden) timer = setTimeout(poll, POLL_MS);
  }

  function render() {
    $('net').textContent = netError;
    if (!data) {
      $('badge').textContent = netError ? 'Disconnected' : 'Loading';
      return;
    }
    const s = Status.evaluate(data, performance.now() - fetchedAt);
    $('badge').textContent = s.label;
    $('badge').className = s.level;
    const has = data.latitude !== null && data.longitude !== null;
    $('lat').textContent = has ? data.latitude.toFixed(6) : '—';
    $('lon').textContent = has ? data.longitude.toFixed(6) : '—';
    $('speed').textContent = s.gps && data.speed_mps !== null ? Math.round(data.speed_mps * 3.6) + ' km/h' : '—';
    $('accuracy').textContent = has && data.accuracy_m !== null ? '± ' + Math.round(data.accuracy_m) + ' m' : '—';
    $('fix').textContent = stamp(data.recorded_at, s.fixAge);
    $('contact').textContent = stamp(data.received_at, s.contactAge);
    $('open').hidden = !has;
    if (has) {
      $('open').href = 'https://www.google.com/maps/search/?api=1&query=' + data.latitude + ',' + data.longitude;
      draw(s.level === 'good' ? '#1565c0' : '#888');
    }
  }

  function stamp(iso, age) {
    return iso ? Status.ago(age) + ' (' + new Date(iso).toLocaleString() + ')' : '—';
  }

  function draw(color) {
    const pos = [data.latitude, data.longitude];
    if (!map) {
      map = L.map('map').setView(pos, 16);
      L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
        maxZoom: 19,
        referrerPolicy: 'strict-origin-when-cross-origin',
        attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors',
      }).addTo(map);
      circle = L.circle(pos, { radius: 0, weight: 1 }).addTo(map);
      marker = L.circleMarker(pos, { radius: 9, weight: 3, fillOpacity: 1, color: '#fff' }).addTo(map);
    }
    marker.setLatLng(pos).setStyle({ fillColor: color });
    circle.setLatLng(pos).setRadius(data.accuracy_m || 0).setStyle({ color });
    // Follow the car only when it moves, so the viewer can pan and zoom freely.
    if (shown !== String(pos)) map.panTo(pos);
    shown = String(pos);
    map.invalidateSize();
  }

  $('form').addEventListener('submit', (e) => {
    e.preventDefault();
    key = $('key').value.trim();
    if (!key) return;
    store(key);
    $('key').value = '';
    poll();
  });
  $('forget').addEventListener('click', () => {
    key = '';
    store('');
    location.reload();
  });
  document.addEventListener('visibilitychange', () => {
    if (document.hidden) clearTimeout(timer);
    else poll();
  });
  window.addEventListener('online', poll);
  setInterval(() => { if (data && !document.hidden) render(); }, 1000);

  key ? poll() : showLogin();
})();
