// node shot.mjs outPrefix '{"cam":"helm","hour":10}' '{"cam":"left"}' ...  -> outPrefix0.png, outPrefix1.png
import http from 'node:http'; import fs from 'node:fs'; import path from 'node:path'; import { spawn } from 'node:child_process'; import { fileURLToPath } from 'node:url';
const here = path.dirname(fileURLToPath(import.meta.url)), root = path.join(here, '..');
const MIME = { '.html': 'text/html', '.js': 'text/javascript', '.json': 'application/json', '.png': 'image/png', '.glb': 'model/gltf-binary' };
const srv = http.createServer((q, s) => { const f = path.join(root, decodeURIComponent(q.url.split('?')[0])); if (!f.startsWith(root) || !fs.existsSync(f)) { s.writeHead(404); return s.end() } s.writeHead(200, { 'content-type': MIME[path.extname(f)] || 'text/plain', 'cache-control': 'no-store' }); fs.createReadStream(f).pipe(s) });
await new Promise(r => srv.listen(0, '127.0.0.1', r)); const port = srv.address().port, dbg = 9300 + (process.pid % 600);
const prof = path.join(root, 'edge-profile-' + process.pid);
const edge = spawn('C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe', ['--headless=new', `--remote-debugging-port=${dbg}`, `--user-data-dir=${prof}`, '--use-angle=d3d11', '--ignore-gpu-blocklist', '--no-first-run', '--disable-extensions', '--disable-sync', '--disable-background-networking', '--force-device-scale-factor=1', 'about:blank'], { stdio: 'ignore' });
const wait = ms => new Promise(r => setTimeout(r, ms));
let code = 0;
try {
  let tab; for (let i = 0; i < 60 && !tab; i++) { await wait(150); try { tab = (await (await fetch(`http://127.0.0.1:${dbg}/json`)).json()).find(t => t.type === 'page') } catch { } }
  const ws = new WebSocket(tab.webSocketDebuggerUrl); await new Promise(r => ws.onopen = r); let id = 0; const pend = {};
  ws.onmessage = m => { const d = JSON.parse(m.data); if (pend[d.id]) { pend[d.id](d); delete pend[d.id] } else if (d.method === 'Runtime.consoleAPICalled') console.log('console:', d.params.args.map(a => a.value ?? a.description).join(' ')); else if (d.method === 'Runtime.exceptionThrown') console.log('exception:', d.params.exceptionDetails.exception?.description) };
  const send = (method, params = {}) => new Promise(r => { pend[++id] = r; ws.send(JSON.stringify({ id, method, params })) });
  const ev = async e => { const r = await send('Runtime.evaluate', { expression: e, awaitPromise: true, returnByValue: true }); if (r.result.exceptionDetails) throw Error(r.result.exceptionDetails.exception?.description || JSON.stringify(r.result.exceptionDetails)); return r.result.result.value };
  await send('Runtime.enable'); await send('Page.enable'); await send('Page.navigate', { url: `http://127.0.0.1:${port}/web/index.html` });
  for (let i = 0; i < 100; i++) { await wait(100); if (await ev('typeof window.ready') === 'object') break }
  const ok = await ev('window.ready'); if (ok !== 'ok') throw Error(ok);
  const [out, ...jobs] = process.argv.slice(2);
  for (let i = 0; i < jobs.length; i++) {
    const job = JSON.parse(fs.existsSync(jobs[i]) ? fs.readFileSync(jobs[i], 'utf8') : jobs[i]);
    const info = await ev(`JSON.stringify(render(${JSON.stringify(job)}))`);
    if (job.bench) { const ms = await ev(`(async()=>{const px=new Uint8Array(4);const q=${JSON.stringify(job)};let a=performance.now();for(let i=0;i<${job.bench};i++){q.t=10+i/60;render(q);gl.readPixels(0,0,1,1,gl.RGBA,gl.UNSIGNED_BYTE,px)}return (performance.now()-a)/${job.bench}})()`); console.log('ms per frame', ms.toFixed(2)) }
    const url = await ev(`document.getElementById('c').toDataURL('image/png')`); const file = `${out}${job.name || i}.png`; fs.writeFileSync(file, Buffer.from(url.split(',')[1], 'base64')); console.log(file.split(/[\\/]/).pop(), info);
  }
  await send('Browser.close').catch(() => { });
} catch (e) { console.log('ERROR', e.message); code = 1 }
await wait(300); edge.kill(); srv.close(); await wait(400); try { fs.rmSync(prof, { recursive: true, force: true, maxRetries: 5, retryDelay: 200 }) } catch { } process.exit(code);
