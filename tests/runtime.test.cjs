const test = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const fs = require('node:fs');
const source = fs.readFileSync('app/src/main/assets/runtime.js', 'utf8');
function runtime() {
  const messages = [];
  const context = vm.createContext({
    XyuHost: { post: value => messages.push(JSON.parse(value)), crypto: () => '{}' },
    addEventListener() {},
  });
  vm.runInContext(source, context);
  context.__xyuSetup({name: 'fixture', rawScript: 'test'});
  return {context, messages};
}
const settle = () => new Promise(resolve => setImmediate(resolve));
test('routes async source results and rejections', async () => {
  const {context, messages} = runtime();
  context.__xyuRun("lx.on(lx.EVENT_NAMES.request, async ({info}) => {if(info.fail) throw new Error('failed');return 'https://example.com/audio.mp3'});lx.send(lx.EVENT_NAMES.inited,{sources:{wy:{actions:['musicUrl']}}})");
  context.__xyuRequest('1', {info: {}});
  context.__xyuRequest('2', {info: {fail: true}});
  await settle();
  assert.equal(messages.find(value => value.id === '1').value, 'https://example.com/audio.mp3');
  assert.equal(messages.find(value => value.id === '2').error, 'failed');
  assert.equal(messages[0].event, 'inited');
  assert.equal(context.lx.env, 'mobile');
});
test('passes response and body to HTTP callback once', () => {
  const {context, messages} = runtime();
  vm.runInContext("globalThis.calls=[];lx.request('https://example.com',{method:'POST',body:new Uint8Array([0,255])},(err,response,body)=>calls.push([err,response,body]))", context);
  const request = messages.find(value => value.type === 'http');
  assert.deepEqual(request.options.body, [0,255]);
  context.__xyuHttp(request.id, null, {statusCode: 200, body: {ok: true}});
  context.__xyuHttp(request.id, null, {body: 'duplicate'});
  assert.equal(context.calls.length, 1);
  assert.equal(context.calls[0][1].statusCode, 200);
  assert.equal(context.calls[0][2].ok, true);
});
test('cancelled HTTP callbacks stay cancelled', () => {
  const {context, messages} = runtime();
  vm.runInContext("globalThis.called=false; const cancel=lx.request('https://example.com',{},()=>called=true);cancel()", context);
  const request = messages.find(value => value.type === 'http');
  context.__xyuHttp(request.id, null, {body: 'late'});
  assert.equal(context.called, false);
  assert.equal(messages.at(-1).type, 'cancel');
});
test('reports syntax errors before source initialization', () => {
  const {context, messages} = runtime();
  context.__xyuRun('this is invalid !');
  assert.equal(messages[0].type, 'error');
  assert.ok(messages[0].message);
});
