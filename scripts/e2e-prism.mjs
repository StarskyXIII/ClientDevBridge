import fs from 'node:fs/promises';
import path from 'node:path';
import net from 'node:net';
import os from 'node:os';
import {parseArgs} from 'node:util';
import {spawn} from 'node:child_process';
import {once} from 'node:events';
import {createHash} from 'node:crypto';
import assert from 'node:assert/strict';
import {Bridge, nodes, clickNode} from './bridge-client.mjs';

const {values, positionals} = parseArgs({
  allowPositionals: true,
  options: {
    dir: {type: 'string', short: 'd'},
    offline: {type: 'string'},
    profile: {type: 'string'},
    help: {type: 'boolean', short: 'h'}
  }
});
if (values.help) {
  console.log('Usage: node scripts/e2e-prism.mjs [-d prismDataDir] [--offline playerName] [--profile account] manifest.json [loader]');
  process.exit(0);
}
assert(positionals.length >= 1 && positionals.length <= 2, 'Expected a manifest and optional loader');
const manifest = JSON.parse(await fs.readFile(positionals[0], 'utf8'));
assert(['forge', 'fabric'].includes(manifest.loader));
if (positionals[1]) assert.equal(manifest.loader, positionals[1]);
for (const field of ['instance', 'world', 'session', 'mcVersion', 'gameDir', 'output']) {
  assert(typeof manifest[field] === 'string' && manifest[field].trim(), `Expected manifest.${field}`);
}
assert.equal(manifest.mcVersion, '1.20.1');
assert.match(manifest.instance, /^PT Bridge1201 /);
assert.match(manifest.world, /^CDB-E2E-/);
assert(Number.isInteger(manifest.port) && manifest.port > 0 && manifest.port < 65536, 'Invalid bridge port');
assert(Array.isArray(manifest.mods) && manifest.mods.length > 0, 'Expected manifest.mods');
const windows = process.platform === 'win32';
const launcherPath = manifest.prism ?? manifest.prismExecutable ?? manifest.launcher
  ?? (windows ? path.join(os.homedir(), '.local', 'bin', 'prism-agent-launch.exe') : 'prismlauncher');
if (windows) assert.equal(path.basename(launcherPath).toLowerCase(), 'prism-agent-launch.exe');
const capabilities = ['input.native', 'input.modifiers', 'input.chord', 'capture.afterFrame',
  'guard.window', 'identity', 'extensions'];
const canonical = async name => {
  const resolved = await fs.realpath(name);
  return windows ? resolved.toLowerCase() : resolved;
};
const gameDir = await canonical(manifest.gameDir);
const logPath = path.join(gameDir, 'logs', 'latest.log');
let pid;
function pidIsAlive() {
  try {
    process.kill(pid, 0);
    return true;
  } catch (error) {
    if (error.code === 'ESRCH') return false;
    throw error;
  }
}

const expectedJars = [];

async function identify(expectedPid) {
  const hello = await bridge.hello;
  assert.equal(hello.protocol, 1);
  assert.equal(hello.loader, manifest.loader);
  assert.equal(hello.mcVersion, manifest.mcVersion);
  assert.equal(hello.session, manifest.session);
  assert(Number.isSafeInteger(hello.pid) && hello.pid > 0);
  if (expectedPid !== undefined) assert.equal(hello.pid, expectedPid);
  assert.equal(await canonical(hello.gameDir), gameDir);
  for (const capability of capabilities) assert(hello.capabilities?.includes(capability), 'Missing capability: ' + capability);
  const identity = await bridge.call('bridge.identity', {hashes: true});
  for (const field of ['loader', 'mcVersion', 'session', 'pid']) {
    assert.equal(identity[field], hello[field]);
  }
  assert.equal(await canonical(identity.gameDir), gameDir);
  const liveJars = new Map();
  for (const [id, mod] of Object.entries(identity.mods ?? {})) {
    if (typeof mod.path !== 'string' || typeof mod.sha256 !== 'string') continue;
    const file = await canonical(mod.path).catch(error => {
      if (error.code === 'ENOENT' || error.code === 'ENOTDIR') return null;
      throw error;
    });
    if (!file) continue;
    if (!liveJars.has(file)) liveJars.set(file, []);
    liveJars.get(file).push({id, sha256: mod.sha256.toLowerCase()});
  }
  for (const {file, id, sha256} of expectedJars) {
    assert(liveJars.get(file)?.some(mod => mod.sha256 === sha256 && (id === undefined || mod.id === id)),
      'Live mod path and SHA-256 did not match: ' + file);
  }
  return {hello, identity};
}

const folder = path.resolve(manifest.output, new Date().toISOString().replaceAll(/[:.]/g, '-'));
await fs.mkdir(folder, {recursive: true});
const report = {status: 'running', started: new Date().toISOString(), manifest, checks: []};
let bridge, identified = false;
const sleep = ms => new Promise(resolve => setTimeout(resolve, ms));
const save = () => fs.writeFile(path.join(folder, 'result.json'), JSON.stringify(report, null, 2));
async function occupied() {
  return new Promise((resolve, reject) => {
    const socket = net.connect({host: '127.0.0.1', port: manifest.port});
    socket.setTimeout(1000);
    socket.once('connect', () => {socket.destroy(); resolve(true);});
    socket.once('error', error => {
      if (error.code === 'ECONNREFUSED') resolve(false);
      else reject(error);
    });
    socket.once('timeout', () => {socket.destroy(); reject(new Error('Port probe timed out'));});
  });
}
async function check(name, action) {
  const started = Date.now();
  const detail = await action();
  report.checks.push({name, status: 'passed', milliseconds: Date.now() - started, detail});
  await save();
  console.log(JSON.stringify({check: name, status: 'passed'}));
}
const call = (method, params, timeout) => bridge.call(method, params, timeout);
const ticks = (ticks = 3) => call('wait.ticks', {ticks});
const snap = () => call('screen.snapshot', {includeHidden: true});
async function command(command) {
  const result = await call('world.command', {command});
  assert.equal(result.success, true, `${command}: ${JSON.stringify(result)}`);
  assert.match(result.thread, /Server thread/);
  return result;
}
async function expectBlock(pos, expected) {
  const deadline = performance.now() + 2000;
  let block;
  do {
    const remaining = Math.max(1, Math.ceil(deadline - performance.now()));
    ({block} = await call('world.block', pos, remaining));
    if (block === expected) return;
    const delay = Math.min(100, deadline - performance.now());
    if (delay <= 0) break;
    await sleep(delay);
  } while (performance.now() < deadline);
  assert.equal(block, expected, `Client block at ${pos.x},${pos.y},${pos.z} did not sync to ${expected}`);
}
async function shot(name, params = {}) {
  const result = await call('screenshot', params);
  const bytes = Buffer.from(result.png, 'base64');
  assert.equal(bytes.subarray(1, 4).toString(), 'PNG');
  assert.equal(bytes.readUInt32BE(16), result.width);
  assert.equal(bytes.readUInt32BE(20), result.height);
  await fs.writeFile(path.join(folder, name + '.png'), bytes);
  for (const field of ['guiScale', 'guiWidth', 'guiHeight', 'pixelWidth', 'pixelHeight']) {
    assert(Number.isFinite(result[field]) && result[field] > 0, field);
  }
  return {width: result.width, height: result.height, bytes: bytes.length};
}

try {
  assert.equal(await occupied(), false, 'Port already in use');
  const filenames = (await fs.readdir(path.join(gameDir, 'mods'))).filter(f => /\.jar$/i.test(f)).sort();
  assert.deepEqual(filenames, manifest.mods.map(m => m.file).sort());
  for (const mod of manifest.mods) {
    assert.match(mod.sha256, /^[a-f0-9]{64}$/i);
    const file = await canonical(path.join(gameDir, 'mods', mod.file));
    assert.equal(path.dirname(file), await canonical(path.join(gameDir, 'mods')));
    const sha256 = mod.sha256.toLowerCase();
    assert.equal(createHash('sha256').update(await fs.readFile(file)).digest('hex'), sha256, mod.file);
    expectedJars.push({file, id: mod.id, sha256});
  }
  const args = [];
  const dataDir = values.dir ?? manifest.prismDataDir;
  const offline = values.offline ?? manifest.offline;
  const profile = values.profile ?? manifest.profile;
  if (dataDir) args.push('--dir', path.resolve(dataDir));
  args.push('--launch', manifest.instance);
  if (offline) args.push('--offline', offline);
  if (profile) args.push('--profile', profile);

  const launchedAt = Date.now();
  const deadline = launchedAt + 180000;
  const launcher = spawn(launcherPath, args, {detached: !windows, stdio: 'ignore', windowsHide: true});
  if (windows) {
    // The Windows helper exits after submitting the launch request to Prism.
    const [code, signal] = await once(launcher, 'exit');
    assert.equal(code, 0, `Prism launcher exited with ${signal ?? `code ${code}`}`);
  } else {
    await once(launcher, 'spawn');
    launcher.unref();
  }
  while (!await occupied()) {
    assert(launcher.exitCode === null || launcher.exitCode === 0,
      `Prism launcher exited with code ${launcher.exitCode}`);
    assert(Date.now() < deadline, 'Bridge startup timed out');
    await sleep(500);
  }
  bridge = await Bridge.connect(manifest.port);
  const {hello, identity} = await identify();
  report.hello = hello;
  pid = hello.pid;
  assert(pidIsAlive(), 'Expected a live Minecraft process');
  assert.equal(report.hello.evalEnabled, false);
  let status = await call('status');
  assert.equal(await canonical(status.gameDir), gameDir);
  assert((await fs.stat(logPath)).mtimeMs >= launchedAt, 'Expected a fresh Minecraft log');
  while (!status.loaded) {
    assert(Date.now() < deadline, 'Client loading timed out');
    await sleep(500);
    status = await call('status');
  }
  assert.equal(await canonical(status.gameDir), gameDir);
  if (!identity.ready) assert.equal((await call('bridge.identity')).ready, true);
  identified = true;
  await check('identity-and-disabled-eval', async () => {
    await assert.rejects(call('eval', {language: 'groovy', code: '1+1'}), /-32003/);
    return report.hello;
  });
  await check('title-and-framebuffer', async () => {
    const before = await call('status');
    await call('window.resize', {width: 854, height: 480, guiScale: 2});
    await ticks();
    const result = await shot('title');
    assert.equal(result.width, 854);
    assert.equal(result.height, 480);
    assert(result.bytes > 20000);
    const after = await call('status');
    assert(after.frame > before.frame);
    assert.equal(after.window.iconified, false);
    assert.deepEqual(after.window.framebuffer, [854, 480]);
    return result;
  });
  await check('world-reset-and-server-command', async () => {
    const result = await call('world.reset', {name: manifest.world}, 120000);
    assert.equal(result.world, manifest.world);
    await command('setblock 0 4 2 minecraft:crafting_table');
    await command('setblock 2 4 2 minecraft:chest');
    await command('give @s minecraft:diamond 5');
    await expectBlock({x: 0, y: 4, z: 2}, 'minecraft:crafting_table');
    return result;
  });
  await check('native-block-open-snapshot-tooltip-click', async () => {
    await call('screen.open', {blockPos: [0, 4, 2]});
    let state = await snap();
    assert.equal(state.container.slots.length, 46);
    const diamond = state.container.slots.find(s => s.item === 'minecraft:diamond');
    assert.equal(diamond.count, 5);
    const tooltip = await call('screen.tooltip', {x: diamond.x + 8, y: diamond.y + 8});
    assert.match(tooltip.lines.join(' '), /Diamond/i);
    const before = state.container.leftPos;
    const button = nodes(state).find(n => n.extra?.kind === 'imageButton');
    await clickNode(bridge, button);
    await ticks();
    state = await snap();
    assert.notEqual(state.container.leftPos, before);
    await shot('crafting');
    await call('screen.close');
    return {slots: state.container.slots.length, tooltip};
  });
  await check('native-shift-click', async () => {
    await call('screen.open', {blockPos: [2, 4, 2]});
    const before = await snap();
    const source = before.container.slots.find(s => s.item === 'minecraft:diamond');
    await call('input.mouseClick', {x: source.x + 8, y: source.y + 8, modifiers: 1, requireScreen: true});
    await ticks();
    const after = await snap();
    assert.equal(after.container.slots.find(s => s.index === source.index).item, null);
    assert.equal(after.container.slots.find(s => s.index === 0).item, 'minecraft:diamond');
    await call('screen.close');
    return {source: source.index, destination: 0};
  });
  const itemFixtures = manifest.itemFixtures ?? [
    'give @s minecraft:written_book{title:"T",author:"A",pages:[\'{"text":"hello 世界"}\']} 1',
    'give @s minecraft:shulker_box{BlockEntityTag:{Items:[{Slot:0b,id:"minecraft:diamond",Count:3b}]}} 1'
  ];
  await check('book-and-shulker-data', async () => {
    for (const commandText of itemFixtures) await command(commandText);
    await ticks();
    const inv = await call('player.inventory');
    const book = inv.slots.find(s => s.item === 'minecraft:written_book');
    const box = inv.slots.find(s => s.item === 'minecraft:shulker_box');
    assert.match(book.components, /hello 世界/);
    assert(box.details.contains.includes('minecraft:diamond x3'));
    assert.equal(box.details.places, 'minecraft:shulker_box');
    return {book, box};
  });
  await check('unicode-native-keyboard', async () => {
    await assert.rejects(call('input.key', {key: 'E', requireScreen: true}), /-32001/);
    await assert.rejects(call('input.chord', {keys: [65]}), /-32602/);
    await call('input.key', {key: 'T'});
    await ticks();
    await call('input.type', {text: 'replace me'});
    await call('input.chord', {keys: ['LEFT_CONTROL', 'A']});
    await call('input.type', {text: '中文測試 驱动器'});
    const state = await snap();
    assert(nodes(state).some(n => n.value === '中文測試 驱动器'));
    await shot('unicode');
    await call('input.key', {key: 'ESCAPE', requireScreen: true});
    await ticks();
    assert.equal((await snap()).screenClass, null);
  });
  await check('creative-native-scroll-and-drag', async () => {
    await call('input.key', {key: 'E'});
    await ticks();
    const top = await snap();
    const {leftPos: left, topPos: y} = top.container;
    const first = s => s.container.slots.find(slot => slot.index === 0).item;
    await call('input.scroll', {x: left + 80, y: y + 70, dy: -3, requireScreen: true});
    await ticks();
    const scrolled = await snap();
    assert.notEqual(first(scrolled), first(top));
    await call('input.mouseDrag', {from: [left + 181, y + 20], to: [left + 181, y + 126], steps: 12});
    await ticks();
    const dragged = await snap();
    assert.notEqual(first(dragged), first(scrolled));
    assert.notEqual(first(dragged), first(top));
    await shot('creative-drag');
    await call('screen.close');
    await call('player.hotbar', {slot: 0});
    await call('input.scroll', {x: 100, y: 100, dy: -1});
    assert.equal((await call('player.inventory')).selected, 1);
    await call('input.scroll', {x: 100, y: 100, dy: 1});
    assert.equal((await call('player.inventory')).selected, 0);
    return {top: first(top), scrolled: first(scrolled), dragged: first(dragged)};
  });
  await check('directed-block-interaction', async () => {
    await command('setblock 4 4 2 minecraft:chiseled_bookshelf[facing=south]');
    await command('item replace entity @s weapon.mainhand with minecraft:book 6');
    await call('world.use', {blockPos: [4, 4, 2], at: [4.2, 4.8, 3]});
    await call('world.use', {blockPos: [4, 4, 2], at: [4.8, 4.2, 3]});
    const shelf = await call('world.block', {x: 4, y: 4, z: 2});
    const occupiedSlots = Object.entries(shelf.properties).filter(([key, value]) => key.startsWith('slot_') && String(value) === 'true').map(([key]) => Number(key[5]));
    assert(occupiedSlots.some(s => s < 3) && occupiedSlots.some(s => s >= 3));
    await command('setblock 6 4 2 minecraft:stone');
    await command('item replace entity @s weapon.mainhand with minecraft:torch 4');
    await call('world.use', {blockPos: [6, 4, 2], face: 'north'});
    assert.match((await call('world.block', {x: 6, y: 4, z: 1})).block, /torch$/);
    const status = await call('status');
    assert(status.player.pos[2] < 2);
    await command('item replace entity @s weapon.mainhand with minecraft:air');
    return {occupiedSlots, player: status.player};
  });
  if (report.hello.mods.includes('integrateddynamics')) {
    await check('multipart-server-raytrace', async () => {
      await command('setblock 0 4 2 integrateddynamics:cable');
      await command('item replace entity @s weapon.mainhand with integrateddynamics:part_redstone_writer 1');
      await call('world.use', {blockPos: [0, 4, 2], face: 'up'});
      await command('item replace entity @s weapon.mainhand with integrateddynamics:part_redstone_reader 1');
      await call('world.use', {blockPos: [0, 4, 2], face: 'north'});
      const cable = await call('world.block', {x: 0, y: 4, z: 2, nbt: true});
      assert.match(cable.blockEntity.nbt, /redstone_writer/);
      assert.match(cable.blockEntity.nbt, /redstone_reader/);
      await command('item replace entity @s weapon.mainhand with minecraft:air');
      const opened = [];
      for (const [face, title] of [['up', 'Redstone Writer'], ['north', 'Redstone Reader']]) {
        await call('screen.open', {blockPos: [0, 4, 2], face});
        const state = await snap();
        assert.match(JSON.stringify(state), new RegExp(title, 'i'));
        opened.push({face, title: state.title, screenClass: state.screenClass});
        await shot('multipart-' + face);
        await call('screen.close');
      }
      assert.notEqual(opened[0].screenClass, opened[1].screenClass);
      return {cable, opened};
    });
  }
  await check('save-leave-reload', async () => {
    await call('world.leave', {}, 60000);
    assert.equal((await call('status')).inWorld, false);
    assert((await call('world.list')).worlds.includes(manifest.world));
    await call('world.load', {name: manifest.world}, 120000);
    assert.equal((await call('world.block', {x: 2, y: 4, z: 2})).block, 'minecraft:chest');
    return await shot('reloaded');
  });
  await check('closed-connection-cleanup', async () => {
    await new Promise((resolve, reject) => {
      const timer = setTimeout(() => reject(new Error('Connection did not close')), 5000);
      bridge.socket.addEventListener('close', () => {clearTimeout(timer); resolve();}, {once: true});
      bridge.close();
    });
    return {closed: true};
  });
  report.status = 'passed';
} catch (error) {
  report.status = 'failed';
  report.error = error.stack;
  if (error.rawMessage) await fs.writeFile(path.join(folder, 'invalid-wire-message.txt'), error.rawMessage);
  process.exitCode = 1;
} finally {
  if (identified) {
    try {
      if (bridge.socket.readyState !== WebSocket.OPEN) {
        bridge = await Bridge.connect(manifest.port);
        await identify(pid);
        assert(pidIsAlive(), 'Expected a live Minecraft process');
        report.reconnectedForCleanup = true;
      }
      await call('world.leave', {}, 60000);
      await ticks();
      const buttons = nodes(await snap()).filter(n => {
        const raw = n.extra?.component;
        const component = typeof raw === 'string' ? JSON.parse(raw) : raw;
        return component?.translate === 'menu.quit';
      });
      assert.equal(buttons.length, 1, 'Expected title quit button');
      try {await clickNode(bridge, buttons[0]);} catch (error) {
        if (!String(error).includes('connection closed')) throw error;
      }
      const deadline = Date.now() + 20000;
      while (pidIsAlive() || await occupied()) {
        assert(Date.now() < deadline, 'Client did not shut down');
        await sleep(500);
      }
      const log = await fs.readFile(logPath, 'utf8');
      assert.match(log, /Stopping!/);
      await fs.writeFile(path.join(folder, 'latest.log'), log);
      report.cleanup = 'normal-quit';
    } catch (error) {
      report.cleanupError = error.stack;
      report.status = 'failed';
      process.exitCode = 1;
    }
  }
  bridge?.close();
  if (report.cleanup !== 'normal-quit') {
    report.status = 'failed';
    report.cleanupError ??= 'Normal client shutdown was not confirmed';
    process.exitCode = 1;
  }
  report.finished = new Date().toISOString();
  await save();
  console.log(JSON.stringify({status: report.status, folder, error: report.error, cleanupError: report.cleanupError}));
}
