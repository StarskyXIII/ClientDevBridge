import test from 'node:test';
import assert from 'node:assert/strict';
import {Bridge} from './bridge-client.mjs';

test('invalid JSON rejects pending calls and preserves the failed packet', async () => {
  const original = globalThis.WebSocket;
  class FakeSocket extends EventTarget {
    static OPEN = 1;
    readyState = 1;
    send() {}
    close() {this.readyState = 3; this.dispatchEvent(new Event('close'));}
    message(data) {this.dispatchEvent(new MessageEvent('message', {data}));}
  }
  globalThis.WebSocket = FakeSocket;
  try {
    const bridge = new Bridge(25599);
    bridge.socket.message('{"method":"hello","params":{"protocol":1}}');
    await bridge.hello;
    const pending = bridge.call('status');
    const raw = '{"result":{"mouse":[NaN,NaN]}}';
    const rejected = assert.rejects(pending, error => error.rawMessage === raw);
    bridge.socket.message(raw);
    await rejected;
    await assert.rejects(bridge.call('status'), /invalid JSON/);
    assert.equal(bridge.pending.size, 0);
    assert.equal(bridge.socket.readyState, 3);
  } finally {
    globalThis.WebSocket = original;
  }
});
