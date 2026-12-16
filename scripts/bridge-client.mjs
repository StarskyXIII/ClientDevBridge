import assert from 'node:assert/strict';

export class Bridge {
  constructor(port) {
    this.socket = new WebSocket(`ws://127.0.0.1:${port}`);
    this.sequence = 0;
    this.pending = new Map();
    this.hello = new Promise((resolve, reject) => {
      const fail = error => {
        this.failure ??= error instanceof Error ? error : new Error('Bridge connection closed');
        clearTimeout(timer);
        reject(this.failure);
        for (const request of this.pending.values()) {
          clearTimeout(request.timer);
          request.reject(this.failure);
        }
        this.pending.clear();
      };
      const timer = setTimeout(() => {
        fail(new Error('Handshake timed out'));
        this.socket.close();
      }, 10000);
      this.socket.addEventListener('message', event => {
        let message;
        try {
          message = JSON.parse(event.data);
        } catch (cause) {
          const error = new Error('Bridge returned invalid JSON', {cause});
          error.rawMessage = event.data;
          fail(error);
          this.socket.close();
          return;
        }
        if (message.method === 'hello') {
          clearTimeout(timer);
          resolve(message.params);
        }
        const request = this.pending.get(message.id);
        if (request) {
          clearTimeout(request.timer);
          this.pending.delete(message.id);
          if (message.error) request.reject(new Error(JSON.stringify(message.error)));
          else request.resolve(message.result);
        }
      });
      this.socket.addEventListener('close', fail);
      this.socket.addEventListener('error', fail);
    });
  }

  static async connect(port) {
    assert(Number.isInteger(port) && port > 0 && port < 65536);
    const bridge = new Bridge(port);
    try {
      await bridge.hello;
      return bridge;
    } catch (error) {
      bridge.close();
      throw error;
    }
  }

  call(method, params = {}, timeoutMs = 20000) {
    if (this.failure) return Promise.reject(this.failure);
    if (this.socket.readyState !== WebSocket.OPEN) return Promise.reject(new Error('Bridge connection closed'));
    const id = ++this.sequence;
    return new Promise((resolve, reject) => {
      const timer = setTimeout(() => {
        this.pending.delete(id);
        reject(new Error(`Timed out: ${method}`));
      }, timeoutMs);
      this.pending.set(id, {resolve, reject, timer});
      try {
        this.socket.send(JSON.stringify({jsonrpc: '2.0', id, method, params}));
      } catch (error) {
        clearTimeout(timer);
        this.pending.delete(id);
        reject(error);
      }
    });
  }

  close() { this.socket.close(); }
}

export function nodes(snapshot) {
  const result = [];
  function visit(node) {
    if (!node) return;
    result.push(node);
    for (const child of node.children ?? []) visit(child);
  }
  visit(snapshot.root);
  return result;
}

export async function clickNode(bridge, node) {
  assert(node?.bounds && node.active !== false, 'Expected active widget');
  const {x, y, w, h} = node.bounds;
  return bridge.call('input.mouseClick', {x: x + w / 2, y: y + h / 2, requireScreen: true});
}
