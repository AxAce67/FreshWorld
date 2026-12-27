// End-to-end test: starts a real Paper server, has FreshWorld make, generate and reset small worlds, and sends a
// mineflayer bot there. Run it through scripts/e2e-test.sh, which prepares the server.
// usage: node e2e.js <serverDir> <java> <botVersion> <chunky|chunkyborder|""> <main|ahead>
const { spawn } = require('child_process');
const http = require('http');
const fs = require('fs');
const path = require('path');
const mineflayer = require('mineflayer');
const [dir, java, version, plugins, scenario] = process.argv.slice(2);
const PORT = Number(process.env.E2E_PORT || 25660);
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const results = [];
const check = (name, ok, detail = '') => { results.push(!!ok); console.log(`${ok ? 'PASS' : 'FAIL'} ${name} ${detail}`); };
let server, log = '', all = '';

// Stands in for Discord and CraftShelf.
const posts = [];
const web = http.createServer((req, res) => {
  let body = '';
  req.on('data', (d) => { body += d; }).on('end', () => {
    if (req.method !== 'GET') posts.push({ method: req.method, url: req.url, body: JSON.parse(body) });
    // The first post is refused once, as Discord does when there are too many.
    if (posts.length === 1 && !web.refused) { web.refused = true; posts.pop(); res.writeHead(429, { 'Retry-After': '1' }); res.end('{}'); return; }
    res.end(req.method === 'GET' ? '{"number":"0.0.1"}' : '{"id":"777"}');
  });
}).listen(0, '127.0.0.1');
const titles = () => posts.map((p) => `${p.method} ${p.body.embeds[0].title}`);

async function startServer(...more) {
  if (!web.listening) await new Promise((r) => web.once('listening', r));
  const at = `http://127.0.0.1:${web.address().port}`;
  log = '';
  server = spawn(java, ['-Xms1G', '-Xmx1500M', '-Duser.language=en', `-Dfreshworld.updates=${at}`, `-Dfreshworld.discord=${at}/hook`,
    ...more, '-jar', 'paper.jar', 'nogui'], { cwd: dir });
  for (const s of [server.stdout, server.stderr]) s.on('data', (d) => { log += d; all += d; });
  await waitLog(/Done \(/, 240000);
}
const plain = (s) => s.replace(/\x1b\[[0-9;]*m/g, '');
async function waitLog(re, timeout = 20000) {
  const end = Date.now() + timeout;
  while (Date.now() < end) { if (re.test(plain(log))) return true; await sleep(100); }
  throw new Error('timeout waiting for ' + re);
}
const cmd = (c) => server.stdin.write(c + '\n');
async function ask(c, re, wait = 700) { log = ''; cmd(c); await sleep(wait); return re.exec(plain(log)); }
async function stop(signal) {
  const gone = new Promise((r) => server.once('exit', r));
  if (signal) server.kill(signal); else cmd('stop');
  await gone;
}
// Set by commands.ready in the config, so it comes after everything else of a reset.
const ready = (n) => waitLog(new RegExp(`HOOK ready resource ${n}\\b`), 120000);

const told = [];
async function join(name) {
  const bot = mineflayer.createBot({ host: '127.0.0.1', port: PORT, username: name, version, auth: 'offline' });
  bot.on('messagestr', (m) => told.push(m));
  await new Promise((res, rej) => {
    bot.once('spawn', res);
    bot.once('kicked', (r) => rej(new Error('kicked ' + JSON.stringify(r))));
    bot.once('error', rej);
  });
  await sleep(2500);
  return bot;
}
const where = async () => ((await ask('data get entity Tester Dimension', /entity data: "([^"]+)"/)) || [])[1];
async function whereSoon(dim, seconds = 15) {
  for (let i = 0; i < seconds; i++) { if (await where() === dim) return true; await sleep(300); }
  return false;
}
const heard = async (re, what, wait = 1500) => { told.length = 0; await what(); await sleep(wait); return told.find((l) => re.test(l)); };

const config = (more) => fs.writeFileSync(path.join(dir, 'plugins/FreshWorld/config.yml'), `
language: en
worlds:
  resource:
    schedule: every 30 days 04:00
    dimensions: [normal, nether, the_end]
    radius: ${more.radius || 96}
    prepare-ahead: "${more.ahead || ''}"
    border: ${more.border !== false}
    nether-radius: 64
    end-radius: 64
  taken:
    schedule: never
    dimensions: [normal]
    radius: 64
entry:
  mode: ${more.mode || 'command'}
  while-preparing: ${more.preparing || 'wait'}
  place: random
  wait: 1
warnings: [15s, 5s]
discord:
  webhook: https://discord.com/api/webhooks/1/test
  mention: "@here"
commands:
  closing: ["say HOOK closing {set} {season}"]
  created: ["say HOOK created {world} {nether} {end}"]
  ready: ["/say HOOK ready {set} {season}"]
`);
// Since 26.1 worlds are inside the main one.
const nested = () => fs.existsSync(path.join(dir, 'world/dimensions/minecraft/overworld'));
const folder = (name) => path.join(dir, nested() ? 'world/dimensions/minecraft' : '.', name);
const seedOf = () => (/^seed: (-?\d+)/m.exec(fs.readFileSync(path.join(dir, 'plugins/FreshWorld/data/resource.yml'), 'utf8')) || [])[1];
const regions = () => { const f = folder('resource'); return fs.existsSync(path.join(f, 'region')) ? fs.readdirSync(path.join(f, 'region')).length : 0; };

async function main() {
  fs.mkdirSync(path.join(dir, 'plugins/FreshWorld'), { recursive: true });
  config({});
  await startServer();
  cmd('gamerule doImmediateRespawn true'); cmd('gamerule immediate_respawn true');

  // 1. nothing is made without being asked, and nobody else's world is touched
  check('nothing is made by itself', !fs.existsSync(folder('resource')) && !!(await ask('freshworld', /not made yet/)));
  fs.mkdirSync(path.join(folder('taken'), 'region'), { recursive: true });
  fs.writeFileSync(path.join(folder('taken'), 'region/r.0.0.mca'), 'homes');
  check('a world it did not make is refused', !!(await ask('freshworld create taken', /already another world with this name/)));
  await sleep(1500);
  check('and is still there', fs.readFileSync(path.join(folder('taken'), 'region/r.0.0.mca'), 'utf8') === 'homes'
    && !fs.existsSync(path.join(folder('taken'), 'freshworld.txt')));

  // 2. the worlds are made and generated
  log = ''; cmd('freshworld create resource');
  await waitLog(/HOOK created resource resource_nether resource_the_end/, 60000);
  const bot = await join('Tester');
  check('nobody gets in while it is generated', !!(await heard(/not ready yet|being made new/, () => bot.chat('/resource'))) || /HOOK ready/.test(plain(log)));
  if (!/HOOK ready/.test(plain(log))) {
    cmd('execute in minecraft:resource run tp Tester 0 200 0'); await sleep(600);
    check('nor by other ways', await where() === 'minecraft:overworld' || /HOOK ready/.test(plain(log)));
  }
  await ready(1);
  check('the worlds are made', ['resource', 'resource_nether', 'resource_the_end'].every((w) => fs.existsSync(path.join(folder(w), 'freshworld.txt'))));
  check('the steps came in order', /HOOK closing resource 0[\s\S]*HOOK created[\s\S]*HOOK ready resource 1/.test(plain(all)));
  if (plugins) check('Chunky generated them', /\[Chunky\].*resource/.test(plain(all)) || /Task (started|finished|running).*resource/.test(plain(all)));
  if (plugins === 'chunkyborder') {
    check('ChunkyBorder has the border', !!(await ask('chunky border list', /resource.*96/)));
  } else {
    const b = await ask('execute in minecraft:resource run worldborder get', /([\d.]+) block/);
    check('the world has a border', !!b && Number(b[1]) >= 191 && Number(b[1]) <= 193, b ? b[1] : '');
  }
  check('the server did not hang', !/has not responded|Can't keep up/.test(plain(all)));

  // 3. in, through the portals, and back
  cmd('gamemode creative Tester');
  check('/resource takes a player there', !!(await heard(/You are in resource/, () => bot.chat('/resource'), 4000)) && await where() === 'minecraft:resource');
  const pos = await ask('data get entity Tester Pos', /\[(-?[\d.]+)d, (-?[\d.]+)d, (-?[\d.]+)d\]/);
  check('to firm ground inside the border', !!pos && Math.abs(+pos[1]) <= 96 && Math.abs(+pos[3]) <= 96 && +pos[2] > -60, pos ? pos[0] : '');
  const portal = (block) => cmd(`execute at Tester run setblock ~ ~ ~ ${block}`);
  // With its frame: a single portal block breaks when something next to it changes.
  const nether = async (to, seconds) => {
    cmd('execute at Tester run fill ~-1 ~-1 ~ ~2 ~3 ~ obsidian'); cmd('execute at Tester run fill ~ ~ ~ ~1 ~2 ~ nether_portal[axis=x]');
    if (await whereSoon(to, seconds)) return true;
    const there = await ask('execute at Tester if block ~ ~ ~ nether_portal run say PORTAL', /PORTAL/);
    console.log(there ? 'FAIL the portal stands, but does nothing' : 'FAIL the portal is gone');
    return false;
  };
  check('a Nether portal leads to its own Nether', await nether('minecraft:resource_nether', 15));
  await sleep(1000);
  // Out of the portal and into a new one: a player who just arrived stays put until leaving it.
  cmd('execute at Tester run tp Tester ~3 ~ ~'); await sleep(1500); cmd('execute at Tester run fill ~-1 ~ ~-1 ~1 ~1 ~1 air'); await sleep(14000);
  check('and one there back to its overworld', await nether('minecraft:resource', 25));
  cmd('execute at Tester run tp Tester ~3 ~ ~'); await sleep(1500);
  portal('end_portal');
  check('an End portal leads to its own End', await whereSoon('minecraft:resource_the_end'));
  check('onto the platform', !!(await ask('execute in minecraft:resource_the_end if block 100 48 0 obsidian run say PLATFORM', /PLATFORM/)));
  await sleep(1000); cmd('execute in minecraft:resource_the_end run tp Tester 104 60 0'); await sleep(500);
  portal('end_portal');
  check('and back from there', await whereSoon('minecraft:resource'));
  // Someone still landing has the trip cancelled, is told so, and tries again. Any other reason is a failure.
  const home = async () => {
    for (let i = 0; i < 3; i++) {
      told.length = 0; bot.chat('/resource');
      if (await whereSoon('minecraft:overworld', 6)) return true;
      console.log('     not moved, told: ' + JSON.stringify(told));
      if (!told.some((l) => /you moved or were hurt/i.test(l))) return false;
    }
    return false;
  };
  check('/resource again goes back', await home());

  // 4. a reset with a player inside
  cmd('execute in minecraft:resource run gamerule keepInventory true'); cmd('execute in minecraft:resource run gamerule keep_inventory true');
  cmd('execute in minecraft:resource run difficulty hard');
  fs.appendFileSync(path.join(folder('resource'), 'paper-world.yml'), '\nentities:\n  behavior:\n    pillager-patrols:\n      disable: true\n');
  bot.chat('/resource'); await whereSoon('minecraft:resource');
  const before = seedOf();
  check('a reset wants a yes', !!(await ask('freshworld reset resource', /deletes everything/)) && seedOf() === before);
  log = ''; cmd('freshworld reset resource confirm');
  await waitLog(/HOOK created/, 60000);
  check('the player is out', await where() === 'minecraft:overworld');
  check('the seed is another', seedOf() !== before, `${before} -> ${seedOf()}`);
  await ready(2);
  check('game rules are carried over', !!(await ask('execute in minecraft:resource run gamerule keepInventory', /true/))
    || !!(await ask('execute in minecraft:resource run gamerule keep_inventory', /true/)));
  check('and the settings of Paper', fs.readFileSync(path.join(folder('resource'), 'paper-world.yml'), 'utf8').includes('disable: true'));

  // 5. a player who left there before a reset, after the config got another radius that the world does not have yet
  config({ radius: 3000 }); await ask('freshworld reload', /reloaded/i);
  bot.chat('/resource'); await whereSoon('minecraft:resource');
  const old = await ask('data get entity Tester Pos', /\[(-?[\d.]+)d, (-?[\d.]+)d, (-?[\d.]+)d\]/);
  check('a new radius waits for the next world', !!old && Math.abs(+old[1]) <= 96 && Math.abs(+old[3]) <= 96, old ? old[0] : '');
  config({}); await ask('freshworld reload', /reloaded/i);
  bot.quit(); await sleep(1500);
  log = ''; cmd('freshworld reset resource confirm');
  await waitLog(/HOOK created/, 60000);

  // 6. the server dies while it generates
  await sleep(700);
  const half = /HOOK ready/.test(plain(log)) ? 'was already done' : '';
  await stop('SIGKILL');
  const first = posts.splice(0);
  await startServer();
  if (!half) {
    await ready(3); await sleep(1000);
    check('the message on Discord goes on after a crash', posts.some((p) => p.method === 'PATCH' && p.url.endsWith('/messages/777')), titles().join(', '));
  }
  posts.unshift(...first);
  check('it goes on after a crash', !!(await ask('freshworld', /open[\s\S]*no\. 3/)), half);
  let bot2 = await join('Tester');
  check('a player of the old world starts in the main one', await where() === 'minecraft:overworld');
  bot2.quit(); await sleep(500);

  // 7. crash right after the start of a reset, then the time comes while the server is off
  log = ''; cmd('freshworld reset resource confirm'); await waitLog(/HOOK closing resource 3/);
  await stop('SIGKILL');
  await startServer();
  await ready(4);
  check('also when it crashed at the very start', regions() > 0);
  await stop();
  const data = path.join(dir, 'plugins/FreshWorld/data/resource.yml');
  fs.writeFileSync(data, fs.readFileSync(data, 'utf8').replace(/^next: \d+/m, `next: ${Date.now() + 75000}`));
  await startServer();
  bot2 = await join('Tester');
  told.length = 0;
  await waitLog(/HOOK closing resource 4/, 90000);
  check('it warns before the time comes', told.filter((l) => /will be made new in 15 seconds|will be made new in 5 seconds/.test(l)).length === 2, JSON.stringify(told.slice(0, 4)));
  await ready(5);
  const next = /^next: (\d+)/m.exec(fs.readFileSync(data, 'utf8'));
  check('the next one is planned', !!next && +next[1] > Date.now() + 28 * 86400e3);
  const skipped = await ask('freshworld skip resource', /is left out/);
  check('it can be skipped', !!skipped && +/^next: (\d+)/m.exec(fs.readFileSync(data, 'utf8'))[1] > +next[1] + 28 * 86400e3);

  // 8. a server that is only for resources
  config({ mode: 'join' }); cmd('freshworld reload'); await sleep(500); bot2.quit(); await sleep(1000);
  bot2 = await join('Tester');
  check('everyone who joins is in the resource world', await whereSoon('minecraft:resource'));
  log = ''; cmd('freshworld reset resource confirm'); await waitLog(/HOOK created/, 60000);
  check('waits in the main world', await where() === 'minecraft:overworld' || /HOOK ready/.test(plain(log)));
  await ready(6);
  check('and goes back in when it is ready', await whereSoon('minecraft:resource'));
  config({ mode: 'join', preparing: 'kick', border: false }); cmd('freshworld reload'); await sleep(500);
  let kicked = null; bot2.once('kicked', (r) => { kicked = JSON.stringify(r); });
  log = ''; cmd('freshworld reset resource confirm'); await waitLog(/HOOK created/, 60000);
  check('or is sent off the server', !!kicked && /being made new/.test(kicked), kicked || '');
  const refused = await join('Tester').then((b) => { b.quit(); return ''; }, (e) => e.message);
  check('and cannot join until then', /being made new/.test(refused) || /HOOK ready/.test(plain(log)), refused.slice(0, 160));
  // Without a plugin for permissions, all players get it.
  const permissions = (text) => { fs.writeFileSync(path.join(dir, 'permissions.yml'), text); cmd('bukkit:reload permissions'); return sleep(400); };
  await permissions('e2e.everyone:\n  default: true\n  children:\n    freshworld.bypass: true\n');
  const late = /HOOK ready/.test(plain(log)) ? 'was already open' : '';
  const helper = await join('Helper').then((b) => { b.quit(); return ''; }, (e) => e.message);
  check('but those with freshworld.bypass can', !helper, helper.slice(0, 160) + late);
  await permissions('');
  await ready(7);
  if (plugins === 'chunkyborder') {
    check('without a border ChunkyBorder forgets the old one', !(await ask('chunky border list', /resource:? /)), plain(log).slice(0, 200));
  } else {
    const b = await ask('execute in minecraft:resource run worldborder get', /([\d.]+) block/);
    check('without a border there is none', !!b && Number(b[1]) > 1e6, b ? b[1] : '');
  }
  bot2 = await join('Tester');
  check('then can', await whereSoon('minecraft:resource'));

  // 9. Discord
  await sleep(1500);
  const t = titles().filter((x, i, l) => !x.startsWith('PATCH') || x !== l[i - 1]); // how often the progress changes depends on the machine
  check('Discord heard of it in order', t[0] === 'POST resource is being made' && t[1] === 'PATCH resource is being made' && t[2] === 'POST resource is open', t.slice(0, 4).join(', '));
  check('and of the warnings', t.filter((x) => x === 'POST resource will be made new soon').length === 2);
  check('mentions only where they belong', posts.every((p) => !p.body.content || /soon|open/.test(p.body.embeds[0].title)) && posts.some((p) => p.body.content === '@here'));
  check('the webhook is not in the log', !/webhooks\/1/.test(all));
  bot2.quit(); await sleep(500);
}

// The next worlds, made while players are in the ones of now.
async function ahead() {
  const data = path.join(dir, 'plugins/FreshWorld/data/resource.yml');
  const yml = () => fs.readFileSync(data, 'utf8');
  const aheadSeed = () => (/^ahead:\n(?: .*\n)*?  seed: (-?\d+)/m.exec(yml()) || [])[1];
  const next = (minutes) => fs.writeFileSync(data, yml().replace(/^next: \d+/m, `next: ${Date.now() + minutes * 60000}`));
  const isReady = () => waitLog(/The next worlds of resource are ready/, 120000);
  const all3 = (name) => ['', '_nether', '_the_end'].map((x) => folder(name + x));
  fs.mkdirSync(path.join(dir, 'plugins/FreshWorld'), { recursive: true });
  config({ ahead: '1h' });
  await startServer();
  cmd('freshworld create resource');
  await ready(1);
  check('nothing is made ahead before it is time', !fs.existsSync(folder('resource_next')));
  await stop();

  // 1. made while a player is in the worlds of now
  next(50);
  await startServer();
  let bot = await join('Tester');
  cmd('gamemode creative Tester');
  bot.chat('/resource');
  check('players still get in', await whereSoon('minecraft:resource'));
  if (!/are ready/.test(plain(all))) {
    cmd('execute in minecraft:resource_next run tp Tester 0 200 0'); await sleep(600);
    check('but not into the next ones', await where() === 'minecraft:resource');
  }
  if (!/The next worlds of resource are ready/.test(plain(all))) await isReady();
  check('the next worlds are made while they play', await where() === 'minecraft:resource' && all3('resource_next').every((f) => fs.existsSync(f)));
  check('the admins see it', !!(await ask('freshworld', /next worlds are ready/)));
  const before = seedOf(), coming = aheadSeed();
  cmd('execute in minecraft:resource run gamerule keepInventory true'); cmd('execute in minecraft:resource run gamerule keep_inventory true');
  await sleep(300);
  log = ''; const t0 = Date.now(); cmd('freshworld reset resource confirm');
  await ready(2);
  const took = (Date.now() - t0) / 1000;
  check('a reset only swaps them', took < 15 && seedOf() === coming && coming !== before, `${took.toFixed(1)} s`);
  check('the player is out', await where() === 'minecraft:overworld');
  check('the terrain is there', regions() > 0 && !fs.existsSync(folder('resource_next')) && !aheadSeed());
  check('game rules come along', !!(await ask('execute in minecraft:resource run gamerule keepInventory', /true/))
    || !!(await ask('execute in minecraft:resource run gamerule keep_inventory', /true/)));
  check('and players get in', !!(await heard(/You are in resource/, () => bot.chat('/resource'), 4000)) && await where() === 'minecraft:resource');
  check('the world has that seed', !!(await ask('execute in minecraft:resource run seed', new RegExp(coming.replace('-', '\\-')))));
  if (process.env.PAPI_JAR) {
    check('placeholders', !!(await ask('papi parse --null %freshworld_state%/%freshworld_season%/%freshworld_state_taken%', /open\/2\/not made yet/)), plain(log).slice(0, 160));
    const left = await ask('papi parse --null L%freshworld_seconds%', /L(\d+)/);
    check('and the time that is left', !!left && +left[1] > 28 * 86400 && !!(await ask('papi parse --null %freshworld_left%', /\d+ days/)), plain(log).slice(0, 160));
  }
  bot.quit(); await stop();

  // 2. the server dies while it makes them, and again in the middle of the swap
  next(50);
  await startServer();
  for (let i = 0; i < 300 && !fs.existsSync(folder('resource_next')); i++) await sleep(50);
  await sleep(1500);
  const half = /are ready/.test(plain(log)) ? 'were already done' : '';
  await stop('SIGKILL');
  await startServer();
  if (!half) await isReady();
  check('they go on after a crash', /^  ready: true/m.test(yml()), half);
  await stop('SIGKILL');
  const third = aheadSeed();
  all3('resource').forEach((f) => fs.rmSync(f, { recursive: true }));
  fs.renameSync(folder('resource_next'), folder('resource'));
  fs.writeFileSync(data, yml().replace(/^phase: .*/m, 'phase: SWAPPING'));
  await startServer();
  await ready(3);
  check('a swap goes on after a crash', seedOf() === third && all3('resource').every((f) => fs.existsSync(f)) && !fs.existsSync(folder('resource_next_nether')));
  await stop();

  // 3. a reset before they are done takes what there is
  next(50);
  await startServer();
  for (let i = 0; i < 300 && !fs.existsSync(folder('resource_next_the_end')); i++) await sleep(50);
  await sleep(700);
  const early = /are ready/.test(plain(log)) ? 'were already done' : '';
  const fourth = aheadSeed();
  log = ''; cmd('freshworld reset resource confirm');
  await ready(4);
  check('worlds that are not done are finished after the reset', seedOf() === fourth && !fs.existsSync(folder('resource_next')), early);
  await stop();

  // 4. turned off again
  next(50);
  await startServer();
  await isReady();
  config({}); log = ''; cmd('freshworld reload'); await sleep(4000);
  check('turned off, they are deleted', all3('resource_next').every((f) => !fs.existsSync(f)) && !aheadSeed() && fs.existsSync(folder('resource')));
  await stop();

  // 5. a disk that is almost full
  config({ ahead: '1h' });
  next(50);
  await startServer('-Dfreshworld.free=1000000');
  await sleep(4000);
  const kept = seedOf();
  check('nothing is made ahead without the space', /not made ahead for now: not enough space/.test(plain(log)) && !fs.existsSync(folder('resource_next')));
  check('and nothing is deleted', !!(await ask('freshworld reset resource confirm', /Not enough space on the disk/)) && seedOf() === kept && regions() > 0
    && !!(await ask('freshworld', /open/)));
}

(async () => {
  try {
    await (scenario === 'ahead' ? ahead : main)();
    const errors = plain(all).split('\n').filter((l) => /(ERROR\]|Exception|SEVERE)/.test(l) && !/There is already a world taken|not enough space on the disk|No key layers|RCON/.test(l));
    check('no errors in the log', errors.length === 0, errors.slice(0, 4).join(' | '));
    await stop();
    if (scenario !== 'ahead') check('the other world is still there', fs.readFileSync(path.join(folder('taken'), 'region/r.0.0.mca'), 'utf8') === 'homes');
  } catch (e) {
    check('the test ran to its end', false, e.stack);
    fs.writeFileSync(path.join(dir, 'last.txt'), plain(log));
    if (server && server.exitCode === null) server.kill('SIGKILL');
  }
  const failed = results.filter((r) => !r).length;
  console.log(failed ? `${failed} FAILED` : `ALL PASSED (${results.length})`);
  process.exit(failed ? 1 : 0);
})();
