import assert from 'node:assert/strict';
import childProcess from 'node:child_process';
import {createHash} from 'node:crypto';
import {once, EventEmitter} from 'node:events';
import {appendFileSync, mkdirSync, writeFileSync} from 'node:fs';
import fs from 'node:fs/promises';
import {syncBuiltinESMExports} from 'node:module';
import net from 'node:net';
import os from 'node:os';
import path from 'node:path';
import {test} from 'node:test';
import {fileURLToPath} from 'node:url';
import {promisify} from 'node:util';

const required = ['input.native', 'input.modifiers', 'input.chord', 'capture.afterFrame',
  'guard.window', 'identity', 'extensions'];

if (process.env.CDB_PRISM_MOCK) {
  const {manifest, scenario, rpcLog} = JSON.parse(process.env.CDB_PRISM_MOCK);
  const identity = {session: manifest.session, pid: process.pid, gameDir: manifest.gameDir,
    loader: manifest.loader, mcVersion: manifest.mcVersion, ready: true};
  const jar = manifest.mods[0];
  let connections = 0;
  let blockReads = 0;
  let frames = 0;
  const quit = {translate: 'menu.quit'};
  const screen = {root: {
    active: true, bounds: {x: 10, y: 20, w: 40, h: 10},
    extra: {component: scenario === 'quit-object' ? quit : JSON.stringify(quit)}
  }};
  const png = Buffer.alloc(20001);
  png.write('PNG', 1);
  png.writeUInt32BE(854, 16);
  png.writeUInt32BE(480, 20);
  const rpcResults = {
    'window.resize': {},
    'wait.ticks': {},
    'screenshot': {png: png.toString('base64'), width: 854, height: 480,
      guiScale: 2, guiWidth: 427, guiHeight: 240, pixelWidth: 854, pixelHeight: 480},
    'world.reset': {world: manifest.world},
    'world.command': {success: true, thread: 'Server thread'},
    'world.leave': {},
    'screen.snapshot': screen
  };
  childProcess.spawn = (_file, _args, {detached}) => {
    const windows = process.platform === 'win32';
    assert.equal(detached, !windows);
    const launcher = new EventEmitter();
    launcher.unref = () => assert(!windows, 'The Windows helper must stay referenced until exit');
    launcher.exitCode = scenario === 'helper-exit' ? 1 : 0;
    if (scenario === 'helper-exit') {
      queueMicrotask(() => launcher.emit('exit', 1, null));
      return launcher;
    }
    mkdirSync(path.join(manifest.gameDir, 'logs'), {recursive: true});
    writeFileSync(path.join(manifest.gameDir, 'logs/latest.log'), 'Fixture started');
    net.createServer(socket => socket.destroy()).listen(manifest.port, '127.0.0.1',
      () => {
        launcher.emit('spawn');
        if (windows) launcher.emit('exit', 0, null);
      }).unref();
    return launcher;
  };
  syncBuiltinESMExports();

  globalThis.WebSocket = class extends EventTarget {
    static OPEN = 1;
    readyState = 1;

    constructor() {
      super();
      this.connection = ++connections;
      queueMicrotask(() => this.message({method: 'hello', params: {
        ...identity, protocol: 1, evalEnabled: false,
        capabilities: scenario === 'capability' ? required.slice(1) : required
      }}));
    }

    send(data) {
      const {id, method, params} = JSON.parse(data);
      appendFileSync(rpcLog, JSON.stringify({method, params}) + '\n');
      queueMicrotask(() => {
        if (method === 'bridge.identity') {
          const badHash = scenario === 'hash' || (scenario === 'reconnect' && this.connection > 1);
          this.message({id, result: {...identity, mods: {fixture: {
            path: scenario === 'path' ? path.join(manifest.gameDir, jar.file)
              : path.join(manifest.gameDir, 'mods', jar.file),
            sha256: badHash ? '0'.repeat(64) : jar.sha256
          }}}});
        } else if (method === 'status') {
          this.message({id, result: {gameDir: manifest.gameDir, loaded: true,
            frame: ++frames, window: {iconified: false, framebuffer: [854, 480]}}});
        } else if (method === 'eval' && scenario === 'reconnect') {
          this.close();
        } else if (method === 'eval') {
          this.message({id, error: {code: -32003, message: 'Disabled in fixture'}});
        } else if (method === 'world.block' && scenario === 'delayed-block') {
          this.message({id, result: {block: ++blockReads === 1 ? 'minecraft:air' : 'minecraft:crafting_table'}});
        } else if (method === 'input.mouseClick') {
          this.message({id, error: {code: -32601, message: 'Fixture recorded Quit click'}});
        } else if (Object.hasOwn(rpcResults, method) && !(scenario === 'quit-object' && method === 'window.resize')) {
          this.message({id, result: rpcResults[method]});
        } else {
          this.message({id, error: {code: -32601, message: 'Unexpected mock RPC'}});
        }
      });
    }

    message(message) {
      this.dispatchEvent(new MessageEvent('message', {data: JSON.stringify(message)}));
    }

    close() {
      if (this.readyState === 3) return;
      this.readyState = 3;
      this.dispatchEvent(new Event('close'));
    }
  };
} else {
  const execFile = promisify(childProcess.execFile);
  const cleanup = ['world.leave', 'wait.ticks', 'screen.snapshot', 'input.mouseClick'];
  for (const [scenario, expected, methods, description] of [
    ['capability', 'Missing capability', []],
    ['hash', 'Live mod path and SHA-256 did not match', ['bridge.identity']],
    ['path', 'Live mod path and SHA-256 did not match', ['bridge.identity']],
    ['reconnect', 'Live mod path and SHA-256 did not match', ['bridge.identity', 'status', 'eval', 'bridge.identity']],
    ...(process.platform === 'win32' ? [['helper-exit', 'Prism launcher exited with code 1', []]] : []),
    ['quit-object', 'Fixture recorded Quit click',
      ['bridge.identity', 'status', 'eval', 'status', 'window.resize', ...cleanup],
      'clicks Quit when the snapshot component is a parsed object'],
    ['delayed-block', '{"check":"world-reset-and-server-command","status":"passed"}',
      ['bridge.identity', 'status', 'eval', 'status', 'window.resize', 'wait.ticks', 'screenshot', 'status',
        'world.reset', 'world.command', 'world.command', 'world.command', 'world.block', 'world.block',
        'screen.open', ...cleanup],
      'waits until the client sees the block placed by the server']
  ]) {
    test(description ?? `refuses mutating cleanup after failed ${scenario} verification`, async t => {
      const gameDir = await fs.mkdtemp(path.join(os.tmpdir(), 'cdb-prism-mock-'));
      t.after(() => fs.rm(gameDir, {recursive: true, force: true}));
      const listener = net.createServer().listen(0, '127.0.0.1');
      await once(listener, 'listening');
      const {port} = listener.address();
      await new Promise(resolve => listener.close(resolve));
      const payload = 'fixture';
      const jar = {file: 'fixture.jar', sha256: createHash('sha256').update(payload).digest('hex')};
      const manifest = {loader: 'fabric', mcVersion: '1.20.1', session: 'test-session', instance: 'PT Bridge1201 Mock',
        gameDir, output: path.join(gameDir, 'reports'), port, world: 'CDB-E2E-Mock', mods: [jar]};
      const manifestFile = path.join(gameDir, 'manifest.json');
      const rpcLog = path.join(gameDir, 'rpc.jsonl');
      await fs.mkdir(path.join(gameDir, 'mods'));
      await fs.writeFile(path.join(gameDir, 'mods', jar.file), payload);
      await fs.writeFile(path.join(gameDir, jar.file), payload);
      await fs.writeFile(manifestFile, JSON.stringify(manifest));
      await fs.writeFile(rpcLog, '');
      await assert.rejects(execFile(process.execPath,
        ['--import', import.meta.url, fileURLToPath(new URL('./e2e-prism.mjs', import.meta.url)), manifestFile], {
          env: {...process.env, CDB_PRISM_MOCK: JSON.stringify({manifest, scenario, rpcLog})},
          timeout: 5000
        }), error => error.code === 1 && error.stdout.includes(expected));
      const calls = (await fs.readFile(rpcLog, 'utf8')).trim().split('\n').filter(Boolean).map(line => JSON.parse(line));
      assert.deepEqual(calls.map(call => call.method), methods);
      for (const call of calls.filter(call => call.method === 'bridge.identity')) {
        assert.deepEqual(call.params, {hashes: true});
      }
      if (scenario === 'quit-object') {
        assert.deepEqual(calls.at(-1).params, {x: 30, y: 25, requireScreen: true});
      }
      for (const call of calls.filter(call => call.method === 'world.block')) {
        assert.deepEqual(call.params, {x: 0, y: 4, z: 2});
      }
    });
  }
}
