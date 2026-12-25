// LocalNetworks server: world list, password check, tunnel aur chat. Chalao: node server.js
const net = require('net');
const PORT = +process.env.PORT || 25599;
const worlds = new Map(), pending = new Map(), chatters = new Set();
let next = 1;
const fs = require('fs'), NAMES = process.env.NAMES || __dirname + '/names.json';
const names = new Map(fs.existsSync(NAMES) ? JSON.parse(fs.readFileSync(NAMES)) : []); // world key -> {owner, name, ownerName, version}
const clean = s => String(s ?? '').replace(/[\t\r\n§]/g, ' ').slice(0, 200);

function pipe(a, b) { a.pipe(b); b.pipe(a); a.on('close', () => b.destroy()); b.on('close', () => a.destroy()); }

const server = net.createServer(sock => {
  sock.on('error', () => {});
  let buf = Buffer.alloc(0);
  const onFirst = chunk => {
    buf = Buffer.concat([buf, chunk]);
    const i = buf.indexOf(10);
    if (i < 0) { if (buf.length > 1024) sock.destroy(); return; }
    sock.removeListener('data', onFirst);
    sock.pause();
    const rest = buf.subarray(i + 1);
    const p = buf.subarray(0, i).toString('utf8').replace(/\r$/, '').split('\t');
    handle(sock, p, rest);
  };
  sock.on('data', onFirst);
  sock.setTimeout(15000, () => sock.destroy()); // pehli line jaldi aani chahiye
});

function handle(sock, p, rest) {
  const cmd = p[0];
  if (cmd === 'LIST') {
    for (const [id, w] of worlds) sock.write(`W\t${id}\t${w.name}\t${w.owner}\t${w.version}\n`);
    const online = new Set([...worlds.values()].map(w => w.name.trim().toLowerCase()));
    for (const [key, n] of names) // offline worlds ki id 0
      if (!online.has(key)) sock.write(`W\t0\t${n.name}\t${n.ownerName}\t${n.version}\n`);
    return sock.end('END\n');
  }
  if (cmd === 'HOST') {
    const key = clean(p[1]).trim().toLowerCase(), who = clean(p[4]).toLowerCase();
    const live = [...worlds.values()].some(w => w.name.trim().toLowerCase() === key);
    if (!key || live || (names.has(key) && names.get(key).owner !== who))
      return sock.end('ERR\tYe world naam pehle se liya hua hai\n');
    names.set(key, { owner: who, name: clean(p[1]), ownerName: clean(p[4]), version: clean(p[3]) });
    fs.writeFileSync(NAMES, JSON.stringify([...names]));
    const id = String(next++);
    worlds.set(id, { sock, name: clean(p[1]), pass: p[2] ?? '', version: clean(p[3]), owner: clean(p[4]) });
    sock.setTimeout(0); sock.setKeepAlive(true, 30000);
    sock.on('close', () => worlds.delete(id));
    sock.resume();
    return sock.write(`OK\t${id}\n`);
  }
  if (cmd === 'JOIN') {
    const w = worlds.get(p[1]);
    if (!w) return sock.end('ERR\tWorld band ho gayi\n');
    if ((p[2] ?? '') !== w.pass) return setTimeout(() => sock.end('ERR\tGalat password\n'), 1000);
    const cid = require('crypto').randomUUID();
    pending.set(cid, { sock, rest });
    sock.on('close', () => pending.delete(cid));
    return w.sock.write(`CONN\t${cid}\n`);
  }
  if (cmd === 'DATA') {
    const g = pending.get(p[1]);
    if (!g) return sock.destroy();
    pending.delete(p[1]);
    sock.setTimeout(0); g.sock.setTimeout(0);
    g.sock.write('OK\n');
    if (g.rest.length) sock.write(g.rest);
    if (rest.length) g.sock.write(rest);
    return pipe(sock, g.sock);
  }
  if (cmd === 'CHAT') {
    const name = clean(p[1]), cc = /^[A-Z]{2}$/.test(p[2]) ? p[2] : '??';
    sock.setTimeout(0); chatters.add(sock);
    sock.on('close', () => chatters.delete(sock));
    let text = rest.toString('utf8'), last = 0;
    sock.setEncoding('utf8');
    sock.on('data', d => {
      text += d;
      if (text.length > 4000) return sock.destroy();
      let i;
      while ((i = text.indexOf('\n')) >= 0) {
        const line = clean(text.slice(0, i)).trim(); text = text.slice(i + 1);
        if (!line || Date.now() - last < 700) continue; // spam rok
        last = Date.now();
        for (const c of chatters) c.write(`M\t${cc}\t${name}\t${line}\n`);
      }
    });
    sock.resume();
    return sock.write('OK\n');
  }
  sock.destroy();
}

server.listen(PORT, () => console.log('LocalNetworks server port ' + PORT));
