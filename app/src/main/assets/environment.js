// Document-level compatibility settings. This code is local to each HTTPS frame.
(config => {
  'use strict';
  const getter = (object, name, value) =>
    Object.defineProperty(object, name, {configurable: true, get: () => value});
  const d = config.device || {};
  const deny = () => { throw new DOMException('Disabled for this profile', 'SecurityError'); };
  const replace = (obj, key, fn) => {
    if (obj && typeof obj[key] === 'function') {
      Object.defineProperty(obj, key, {value: fn, writable: true, configurable: true});
    }
  };
  if (d.threads != null) getter(navigator, 'hardwareConcurrency', d.threads);
  if (d.memory != null) getter(navigator, 'deviceMemory', d.memory);
  if (d.touch != null) getter(navigator, 'maxTouchPoints', d.touch);
  if (d.ratio != null) getter(window, 'devicePixelRatio', d.ratio);
  if (d.doNotTrack) getter(navigator, 'doNotTrack', '1');
  if (d.hideMedia) replace(navigator.mediaDevices, 'enumerateDevices', async () => []);
  if (d.blockLocal) Object.defineProperty(window, 'localStorage', {configurable: true, get: deny});
  if (d.blockDatabase) getter(window, 'indexedDB', undefined);
  if (d.blockCanvasRead) {
    const html = window.HTMLCanvasElement?.prototype;
    replace(html, 'toDataURL', deny);
    replace(html, 'toBlob', deny);
    replace(window.CanvasRenderingContext2D?.prototype, 'getImageData', deny);
    replace(window.OffscreenCanvasRenderingContext2D?.prototype, 'getImageData', deny);
    replace(window.OffscreenCanvas?.prototype, 'convertToBlob', async () => deny());
  }
  if (d.blockOfflineAudio) {
    for (const key of ['OfflineAudioContext', 'webkitOfflineAudioContext']) {
      if (key in window) getter(window, key, undefined);
    }
  }
  if (config.navigator) getter(navigator, 'platform', config.navigator);
  if (config.language) {
    const tag = Intl.getCanonicalLocales(config.language)[0];
    getter(navigator, 'language', tag);
    getter(navigator, 'languages', Object.freeze([...new Set([tag, tag.split('-')[0]])]));
  }
  if (config.width) {
    for (const name of ['width', 'availWidth']) getter(screen, name, config.width);
    for (const name of ['height', 'availHeight']) getter(screen, name, config.height);
  }

  if (config.rtc === 'OFF') {
    for (const key of ['RTCPeerConnection', 'webkitRTCPeerConnection', 'RTCDataChannel']) {
      if (key in window) getter(window, key, undefined);
    }
  } else if (config.rtc === 'RELAY' && window.RTCPeerConnection) {
    const Base = window.RTCPeerConnection;
    const relay = options => ({...options, iceTransportPolicy: 'relay'});
    class RelayConnection extends Base {
      constructor(options, ...args) { super(relay(options), ...args); }
      setConfiguration(options) { return super.setConfiguration(relay(options)); }
    }
    window.RTCPeerConnection = RelayConnection;
    if (window.webkitRTCPeerConnection) window.webkitRTCPeerConnection = RelayConnection;
  }

  if (config.graphics === 'OFF' || config.graphics === 'WEBGL1') {
    for (const Canvas of [window.HTMLCanvasElement, window.OffscreenCanvas]) {
      if (!Canvas) continue;
      const original = Canvas.prototype.getContext;
      Canvas.prototype.getContext = function(type, ...args) {
        if (type === 'webgl2' || (config.graphics === 'OFF' &&
          (type === 'webgl' || type === 'experimental-webgl'))) return null;
        return original.call(this, type, ...args);
      };
    }
  }
  if (config.graphics === 'CUSTOM') {
    for (const GL of [window.WebGLRenderingContext, window.WebGL2RenderingContext]) {
      if (!GL) continue;
      const original = GL.prototype.getParameter;
      GL.prototype.getParameter = function(key) {
        if (key === this.VENDOR || key === 0x9245) return config.vendor;
        if (key === this.RENDERER || key === 0x9246) return config.renderer;
        return original.call(this, key);
      };
    }
  }

  if (config.lat !== undefined && window.isSecureContext && navigator.geolocation) {
    const position = () => ({
      coords: {
        latitude: config.lat, longitude: config.lon, accuracy: 50, altitude: null,
        altitudeAccuracy: null, heading: null, speed: null
      },
      timestamp: Date.now()
    });
    const geo = navigator.geolocation;
    const watches = new Map();
    let next = 0;
    geo.getCurrentPosition = success => { setTimeout(() => success(position()), 0); };
    geo.watchPosition = success => {
      const id = ++next;
      watches.set(id, setTimeout(() => { watches.delete(id); success(position()); }, 0));
      return id;
    };
    geo.clearWatch = id => {
      if (watches.has(id)) clearTimeout(watches.get(id));
      watches.delete(id);
    };
  }

  const zone = config.zone;
  const locale = config.language || undefined;
  const NativeFormat = Intl.DateTimeFormat;
  const optionsFor = opts => zone && opts?.timeZone === undefined ?
    {...opts, timeZone: zone} : opts;
  if (zone || locale) {
    const formatArgs = ([locales, options]) => [locales ?? locale, optionsFor(options)];
    Intl.DateTimeFormat = new Proxy(NativeFormat, {
      construct(target, args, ctor) { return Reflect.construct(target, formatArgs(args), ctor); },
      apply(target, receiver, args) { return Reflect.apply(target, receiver, formatArgs(args)); }
    });
    for (const key of ['toLocaleString', 'toLocaleDateString', 'toLocaleTimeString']) {
      const original = Date.prototype[key];
      Date.prototype[key] = function(locales, options) {
        return original.call(this, locales ?? locale, optionsFor(options));
      };
    }
  }
  if (zone) {
    // Compute the wall clock from the instant on every call, including DST transitions.
    const clock = new NativeFormat('en-US', {
      timeZone: zone, year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit',
      minute: '2-digit', second: '2-digit', hourCycle: 'h23'
    });
    function local(date) {
      if (!Number.isFinite(date.getTime())) return new Date(NaN);
      const p = Object.fromEntries(clock.formatToParts(date).map(({type,value}) => [type, value]));
      return new Date(Date.UTC(+p.year, p.month - 1, +p.day, +p.hour, +p.minute, +p.second,
        date.getUTCMilliseconds()));
    }
    for (const unit of ['FullYear','Month','Date','Day','Hours','Minutes','Seconds']) {
      Date.prototype['get' + unit] = function() { return local(this)['getUTC' + unit](); };
    }
    Date.prototype.getTimezoneOffset = function() { return (this - local(this)) / 60000; };
    Date.prototype.toDateString = function() {
      if (!Number.isFinite(this.getTime())) return 'Invalid Date';
      const [day, num, month, year] = local(this).toUTCString().split(' ');
      return [day.slice(0,3), month, num, year].join(' ');
    };
    Date.prototype.toTimeString = function() {
      if (!Number.isFinite(this.getTime())) return 'Invalid Date';
      const pad = x => String(x).padStart(2, '0');
      const offset = -this.getTimezoneOffset();
      const minutes = Math.abs(offset);
      return local(this).toISOString().slice(11,19) + ' GMT' + (offset >= 0 ? '+' : '-') +
        pad(Math.floor(minutes / 60)) + pad(minutes % 60) + ' (' + zone + ')';
    };
    Date.prototype.toString = function() {
      return Number.isFinite(this.getTime()) ? this.toDateString() + ' ' + this.toTimeString() : 'Invalid Date';
    };
  }
})
