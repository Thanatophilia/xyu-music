(() => {
  'use strict';
  const host = globalThis.XyuHost;
  const handlers = new Map();
  const requests = new Map();
  let sequence = 0;
  const post = (type, data = {}) => host.post(JSON.stringify({type, ...data}));
  const errorText = error => error && error.message ? error.message : String(error);
  const plain = value => ArrayBuffer.isView(value) ? Array.from(value) : value;
  const utility = data => {
    const result = JSON.parse(host.crypto(JSON.stringify(data)));
    if (result.error) throw new Error(result.error);
    return result.value;
  };
  const bytes = values => new Uint8Array(values);
  const buffer = {
    from: (data, format = 'utf8') => bytes(utility({op: 'from', data: plain(data), format})),
    bufToString: (data, format = 'utf8') => utility({op: 'string', data: plain(data), format}),
  };
  const crypto = {
    md5: data => utility({op: 'md5', data}),
    randomBytes: size => bytes(utility({op: 'random', size})),
    aesEncrypt: (data, mode, key, iv = []) => bytes(utility({op: 'aes', data: plain(data), mode, key: plain(key), iv: plain(iv)})),
    rsaEncrypt: (data, key) => bytes(utility({op: 'rsa', data: plain(data), key})),
  };
  const EVENT_NAMES = Object.freeze({inited: 'inited', request: 'request', updateAlert: 'updateAlert'});
  globalThis.__xyuSetup = info => {
    globalThis.lx = Object.freeze({
      env: 'mobile', version: '2.0.0', currentScriptInfo: Object.freeze(info), EVENT_NAMES,
      utils: Object.freeze({buffer: Object.freeze(buffer), crypto: Object.freeze(crypto)}),
      on: (event, callback) => {
        if (event !== 'request' || typeof callback !== 'function') throw new Error('不支持的事件');
        handlers.set(event, callback);
      },
      send: (event, data) => {
        if (event !== 'inited' && event !== 'updateAlert') return Promise.reject(new Error('不支持的事件'));
        post('event', {event, data}); return Promise.resolve();
      },
      request: (url, options, callback) => {
        if (typeof options === 'function') { callback = options; options = {}; }
        if (typeof callback !== 'function') throw new Error('缺少请求回调');
        const id = String(++sequence);
        requests.set(id, callback);
        const normalized = {...(options || {})};
        if (normalized.body) normalized.body = plain(normalized.body);
        post('http', {id, url, options: normalized});
        return () => { requests.delete(id); post('cancel', {id}); };
      },
    });
  };
  globalThis.__xyuHttp = (id, error, response) => {
    const callback = requests.get(id);
    requests.delete(id);
    if (!callback) return;
    try { callback(error ? new Error(error) : null, response, response ? response.body : undefined); }
    catch (error) { post('error', {message: errorText(error)}); }
  };
  globalThis.__xyuRequest = (id, data) => {
    const handler = handlers.get('request');
    Promise.resolve().then(() => {
      if (!handler) throw new Error('音源没有注册 request 事件');
      return handler(data);
    }).then(value => post('result', {id, value}), error => post('result', {id, error: errorText(error)}));
  };
  globalThis.__xyuRun = script => {
    try { (0, eval)(script); } catch (error) { post('error', {message: errorText(error)}); }
  };
  globalThis.addEventListener('error', event => post('error', {message: event.message}));
  globalThis.addEventListener('unhandledrejection', event => post('error', {message: errorText(event.reason)}));
})();
