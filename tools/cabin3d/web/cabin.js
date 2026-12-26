// Test viewer for the Captain's Deck. Same shaders, meshes and textures as the Android renderer.
const V = {
  add: (a, b) => a.map((x, i) => x + b[i]), sub: (a, b) => a.map((x, i) => x - b[i]), mul: (a, k) => a.map(x => x * k),
  dot: (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2], len: a => Math.hypot(...a), norm: a => { const l = Math.hypot(...a) || 1; return a.map(x => x / l) },
  cross: (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]], lerp: (a, b, t) => a.map((x, i) => x + (b[i] - x) * t),
};
const RAD = Math.PI / 180;
const M = {   // column-major
  id: () => [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1],
  mul(a, b) { const o = new Array(16); for (let c = 0; c < 4; c++) for (let r = 0; r < 4; r++) o[c * 4 + r] = a[r] * b[c * 4] + a[4 + r] * b[c * 4 + 1] + a[8 + r] * b[c * 4 + 2] + a[12 + r] * b[c * 4 + 3]; return o },
  trans: (x, y, z) => [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, x, y, z, 1], scale: s => [s, 0, 0, 0, 0, s, 0, 0, 0, 0, s, 0, 0, 0, 0, 1],
  rot(ax, a) { const [x, y, z] = V.norm(ax), c = Math.cos(a), s = Math.sin(a), t = 1 - c; return [t * x * x + c, t * x * y + s * z, t * x * z - s * y, 0, t * x * y - s * z, t * y * y + c, t * y * z + s * x, 0, t * x * z + s * y, t * y * z - s * x, t * z * z + c, 0, 0, 0, 0, 1] },
  persp(fov, asp, n, f) { const k = 1 / Math.tan(fov / 2); return [k / asp, 0, 0, 0, 0, k, 0, 0, 0, 0, (f + n) / (n - f), -1, 0, 0, 2 * f * n / (n - f), 0] },
  look(e, r, u, f) { return [r[0], u[0], -f[0], 0, r[1], u[1], -f[1], 0, r[2], u[2], -f[2], 0, -V.dot(r, e), -V.dot(u, e), V.dot(f, e), 1] },
  apply(m, p, w = 1) { const o = [0, 1, 2, 3].map(r => m[r] * p[0] + m[4 + r] * p[1] + m[8 + r] * p[2] + m[12 + r] * w); return o },
  inv(m) { const a = []; for (let r = 0; r < 4; r++) { a.push([m[r], m[4 + r], m[8 + r], m[12 + r], ...[0, 1, 2, 3].map(k => +(k === r))]) }
    for (let c = 0; c < 4; c++) { let p = c; for (let r = c; r < 4; r++) if (Math.abs(a[r][c]) > Math.abs(a[p][c])) p = r; [a[c], a[p]] = [a[p], a[c]]; const d = a[c][c]; a[c] = a[c].map(x => x / d); for (let r = 0; r < 4; r++) if (r !== c) { const k = a[r][c]; a[r] = a[r].map((x, i) => x - k * a[c][i]) } }
    const o = []; for (let c = 0; c < 4; c++) for (let r = 0; r < 4; r++) o.push(a[r][4 + c]); return o },
  m3: m => [m[0], m[1], m[2], m[4], m[5], m[6], m[8], m[9], m[10]],
};
const cv = document.getElementById('c');
const gl = cv.getContext('webgl2', { antialias: true, preserveDrawingBuffer: true, alpha: false, powerPreference: 'high-performance' });
const text = u => fetch(u + '?' + Math.random()).then(r => { if (!r.ok) throw Error(u); return r.text() });
const buf = u => fetch(u + '?' + Math.random()).then(r => { if (!r.ok) throw Error(u); return r.arrayBuffer() });
const img = async u => createImageBitmap(await fetch(u + '?' + Math.random()).then(r => { if (!r.ok) throw Error(u); return r.blob() }), { premultiplyAlpha: 'none', colorSpaceConversion: 'none' });

let common;
async function program(name, frag = name) {
  const head = '#version 300 es\nprecision highp float;\nprecision highp int;\nprecision highp sampler2DArray;\nuniform sampler2D u_lightMap;\nuniform sampler2D u_duskMap;\n#define CABIN\n#ifdef FRAGMENT\nuniform float u_low;\n#endif\n#define BAKED(uv) vec3(mix(texture(u_lightMap, uv).r, texture(u_duskMap, uv).r, u_low), texture(u_lightMap, uv).gb)\n';
  const mk = (t, s) => { const o = gl.createShader(t); gl.shaderSource(o, s); gl.compileShader(o); if (!gl.getShaderParameter(o, gl.COMPILE_STATUS)) throw Error(name + ': ' + gl.getShaderInfoLog(o)); return o };
  const p = gl.createProgram(); gl.attachShader(p, mk(gl.VERTEX_SHADER, head + common + await text(`../shaders/${name}.vert`))); gl.attachShader(p, mk(gl.FRAGMENT_SHADER, head.replace('#define CABIN\n', '#define CABIN\n#define FRAGMENT\n') + common + await text(`../shaders/${frag}.frag`)));
  gl.linkProgram(p); if (!gl.getProgramParameter(p, gl.LINK_STATUS)) throw Error(name + ': ' + gl.getProgramInfoLog(p));
  const u = {}; for (let i = 0; i < gl.getProgramParameter(p, gl.ACTIVE_UNIFORMS); i++) { const a = gl.getActiveUniform(p, i); u[a.name.replace('[0]', '')] = [gl.getUniformLocation(p, a.name), a.type] }
  return { p, u, set(o) { for (const k in o) { const e = u[k]; if (!e) continue; const [l, t] = e, v = o[k];
    if (t === gl.FLOAT) gl.uniform1f(l, v); else if (t === gl.FLOAT_VEC2) gl.uniform2fv(l, v); else if (t === gl.FLOAT_VEC3) gl.uniform3fv(l, v); else if (t === gl.FLOAT_VEC4) gl.uniform4fv(l, v);
    else if (t === gl.FLOAT_VEC4 && 0) 0; else if (t === gl.FLOAT_MAT3) gl.uniformMatrix3fv(l, false, v); else if (t === gl.FLOAT_MAT4) gl.uniformMatrix4fv(l, false, v); else gl.uniform1i(l, v) } } };
}
function tex2d(im, { srgb = false, repeat = false, alpha = true } = {}) {
  const t = gl.createTexture(); gl.bindTexture(gl.TEXTURE_2D, t); gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL, false); gl.pixelStorei(gl.UNPACK_COLORSPACE_CONVERSION_WEBGL, gl.NONE);
  gl.texImage2D(gl.TEXTURE_2D, 0, srgb ? gl.SRGB8_ALPHA8 : gl.RGBA8, gl.RGBA, gl.UNSIGNED_BYTE, im); gl.generateMipmap(gl.TEXTURE_2D);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR_MIPMAP_LINEAR); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, repeat ? gl.REPEAT : gl.CLAMP_TO_EDGE); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, repeat ? gl.REPEAT : gl.CLAMP_TO_EDGE);
  return t;
}
const S = { parts: {}, chunks: [] };
async function load() {
  common = await text('../shaders/common.glsl');
  const names = ['ship', 'cloth', 'sea', 'sky', 'sprite', 'mote', 'shaft'];
  S.prog = Object.fromEntries(await Promise.all(names.map(async n => [n, await program(n)])));
  S.keys = JSON.parse(await text('../light_cabin.json')).keys;
  const [trim, pics, light, mat, water, dusk] = await Promise.all(['trim', 'pics', 'light', 'matcap', 'water', 'dusk'].map(n => img(`../tex/${n}.png`)));
  const arr = gl.createTexture(); gl.bindTexture(gl.TEXTURE_2D_ARRAY, arr); gl.texStorage3D(gl.TEXTURE_2D_ARRAY, 12, gl.SRGB8_ALPHA8, 2048, 2048, 2);
  gl.pixelStorei(gl.UNPACK_COLORSPACE_CONVERSION_WEBGL, gl.NONE);
  [trim, pics].forEach((im, i) => gl.texSubImage3D(gl.TEXTURE_2D_ARRAY, 0, 0, 0, i, 2048, 2048, 1, gl.RGBA, gl.UNSIGNED_BYTE, im)); gl.generateMipmap(gl.TEXTURE_2D_ARRAY);
  gl.texParameteri(gl.TEXTURE_2D_ARRAY, gl.TEXTURE_MIN_FILTER, gl.LINEAR_MIPMAP_LINEAR); gl.texParameteri(gl.TEXTURE_2D_ARRAY, gl.TEXTURE_WRAP_S, gl.REPEAT); gl.texParameteri(gl.TEXTURE_2D_ARRAY, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
  const an = gl.getExtension('EXT_texture_filter_anisotropic'); if (an) gl.texParameterf(gl.TEXTURE_2D_ARRAY, an.TEXTURE_MAX_ANISOTROPY_EXT, 4);
  S.tex = { dusk: tex2d(dusk), sheet: arr, light: tex2d(light), matcap: tex2d(mat, { srgb: true }), water: tex2d(water, { repeat: true }) };
  for (const n of ['clouds', 'isles']) { try { S.tex[n] = tex2d(await img(`../tex/${n}.png`)); S.atlas = S.atlas || {}; S.atlas[n] = JSON.parse(await text(`../tex/${n}.json`)) } catch (e) { S.tex[n] = null } }
  const b = await buf('../tex/captains_cabin.glb'), dv = new DataView(b), jl = dv.getUint32(12, true), js = JSON.parse(new TextDecoder().decode(new Uint8Array(b, 20, jl))), bin = new Uint8Array(b, 28 + jl);
  S.lights = js.extras.lights;
  const LOC = { POSITION: 0, NORMAL: 1, TEXCOORD_0: 2, TEXCOORD_1: 3, COLOR_0: 4, _PARAM: 5, _LIGHT: 6 }, N = { VEC2: 2, VEC3: 3, VEC4: 4 };
  for (const n of js.nodes) {
    const pr = js.meshes[n.mesh].primitives[0], vao = gl.createVertexArray(); gl.bindVertexArray(vao);
    const a0 = js.accessors[pr.attributes.POSITION], bv = js.bufferViews[a0.bufferView], vb = gl.createBuffer(); gl.bindBuffer(gl.ARRAY_BUFFER, vb); gl.bufferData(gl.ARRAY_BUFFER, bin.subarray(bv.byteOffset, bv.byteOffset + bv.byteLength), gl.STATIC_DRAW);
    for (const k in LOC) { const a = js.accessors[pr.attributes[k]]; gl.enableVertexAttribArray(LOC[k]); gl.vertexAttribPointer(LOC[k], N[a.type], a.componentType, true, bv.byteStride, a.byteOffset) }
    const ia = js.accessors[pr.indices], iv = js.bufferViews[ia.bufferView], ib = gl.createBuffer(); gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, ib); gl.bufferData(gl.ELEMENT_ARRAY_BUFFER, bin.subarray(iv.byteOffset, iv.byteOffset + iv.byteLength), gl.STATIC_DRAW);
    const s = n.scale[0], o = { name: n.name, vao, count: ia.count, at: n.translation, s, kind: n.extras.kind, lo: a0.min.map((x, i) => x / 32767 * s + n.translation[i]), hi: a0.max.map((x, i) => x / 32767 * s + n.translation[i]) };
    (o.kind === 'part' ? (S.parts[o.name] = o) : S.chunks.push(o));
  }
  // sea: a fan of rings, never turning with the view
  const RA = 144, RR = 80, vs = [], is = [];
  for (let j = 0; j <= RR; j++) for (let i = 0; i <= RA; i++) vs.push((i / RA - .5) * 2 * Math.PI, j / RR);
  for (let j = 0; j < RR; j++) for (let i = 0; i < RA; i++) { const a = j * (RA + 1) + i; is.push(a, a + RA + 1, a + 1, a + 1, a + RA + 1, a + RA + 2) }
  S.sea = gl.createVertexArray(); gl.bindVertexArray(S.sea); gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer()); gl.bufferData(gl.ARRAY_BUFFER, new Float32Array(vs), gl.STATIC_DRAW); gl.enableVertexAttribArray(0); gl.vertexAttribPointer(0, 2, gl.FLOAT, false, 0, 0);
  gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, gl.createBuffer()); gl.bufferData(gl.ELEMENT_ARRAY_BUFFER, new Uint16Array(is), gl.STATIC_DRAW); S.seaN = is.length;
  S.quad = gl.createVertexArray(); gl.bindVertexArray(S.quad); gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer()); gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 1, -1, -1, 1, 1, 1]), gl.STATIC_DRAW); gl.enableVertexAttribArray(0); gl.vertexAttribPointer(0, 2, gl.FLOAT, false, 0, 0);
  { const v = []; for (const [c, w, t] of WINDOWS) { const n = 5, quad = (a, b) => { const q = [[...a, 0], [...b, 0], [...a, 1], [...b, 1]]; for (const k of [0, 1, 2, 2, 1, 3]) { const [x, y, z, ex, ey, d] = q[k]; v.push(x, y, z, d, ex, ey) } };
    for (let i = 0; i < n; i++) { const e = ((i + .5) / n * 2 - 1) * .86, x = c + e * w / 2; quad([x, .82, windowZ(x), e, 0], [x, t, windowZ(x), e, 1]) } }
    S.shafts = gl.createVertexArray(); gl.bindVertexArray(S.shafts); gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer()); gl.bufferData(gl.ARRAY_BUFFER, new Float32Array(v), gl.STATIC_DRAW); gl.enableVertexAttribArray(0); gl.vertexAttribPointer(0, 4, gl.FLOAT, false, 24, 0); gl.enableVertexAttribArray(1); gl.vertexAttribPointer(1, 2, gl.FLOAT, false, 24, 16); S.shaftN = v.length / 6 }
  let sd = 7; const rnd = () => { sd = (sd * 16807) % 2147483647; return sd / 2147483647 }; const mt = []; for (let i = 0; i < 90 * 4; i++) mt.push(rnd());
  S.motes = gl.createVertexArray(); gl.bindVertexArray(S.motes); gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer()); gl.bufferData(gl.ARRAY_BUFFER, new Float32Array(mt), gl.STATIC_DRAW); gl.enableVertexAttribArray(0); gl.vertexAttribPointer(0, 4, gl.FLOAT, false, 0, 0);
  S.none = gl.createVertexArray(); gl.bindVertexArray(null);
}
const lin = h => [0, 2, 4].map(i => { const c = parseInt(h.slice(i, i + 2), 16) / 255; return c <= .04045 ? c / 12.92 : ((c + .055) / 1.055) ** 2.4 });
const colr = v => Array.isArray(v) ? V.mul(lin(v[0]), v[1]) : lin(v);
function palette(h) {
  h = ((h % 24) + 24) % 24; const K = S.keys; let i = K.length - 1; while (i > 0 && K[i].h > h) i--;
  const a = K[i], b = K[(i + 1) % K.length], hb = b.h > a.h ? b.h : b.h + 24; let t = (h - a.h) / (hb - a.h); t = t * t * (3 - 2 * t);
  // a colour you want to see -> the light that the shaders' tone curve turns into it
  const seen = (v, e) => lin(v).map(x => { const m = 1 - .82 * x; return (Math.sqrt(m * m + 4 * x / 5.3) - m) * 5.3 / 2 / e });
  const o = {}; for (const k of ['zenith', 'mid', 'haze']) o[k] = V.lerp(seen(a[k], a.exposure), seen(b[k], b.exposure), t);
  for (const k of ['sun', 'sky', 'ground', 'lamp', 'disc', 'deep', 'shallow', 'crest', 'foam', 'cloudLit', 'cloudShade']) o[k] = V.lerp(colr(a[k]), colr(b[k]), t);
  for (const k of ['stars', 'glow', 'exposure', 'discSize', 'discAz', 'discEl', 'shade']) o[k] = a[k] + (b[k] - a[k]) * t;
  if (Math.abs(a.discAz - b.discAz) > 20 && a.disc[0] !== b.disc[0] && (a.discSize < 1.5) !== (b.discSize < 1.5)) {   // sun and moon change places unseen
    const s = t < .5 ? a : b, f = Math.abs(t - .5) * 2; o.disc = V.mul(colr(s.disc), f); o.discAz = s.discAz; o.discEl = s.discEl - (1 - f) * 6; o.discSize = s.discSize }
  return o;
}
const dirOf = (az, el) => [Math.sin(az * RAD) * Math.cos(el * RAD), Math.sin(el * RAD), -Math.cos(az * RAD) * Math.cos(el * RAD)];
// clouds and islands as directions from the ship: azimuth, height, width in degrees, picture, haze
const CLOUDS = [[-15, .5, 11, 0, .10], [15.5, .6, 12, 1, .12], [.5, .2, 7, 3, .16], [27, 1.2, 24, 2, .05], [-31, 1.2, 26, 1, .06], [47, .8, 22, 3, .10], [-50, 1.0, 26, 2, .08], [66, 2, 30, 0, .08], [-72, 2, 32, 0, .08]];
const ISLES = [[1.6, 0, 4.4, 0, .30], [-13.5, 0, 6.5, 1, .30], [21, 0, 11, 2, .16], [-24, 0, 12, 0, .20], [44, 0, 9, 1, .30]];
const SEA = -2.9, WINDOWS = [[-.86, .70, 2.32], [0, .88, 2.50], [.86, .70, 2.32]], windowZ = x => -(5.85 + .30 * (1 - (x / 1.3) ** 2));
// gulls: circle centre x z, radius, height, turning speed, phase, half span
const BIRDS = [[-6, -27, 9, 3.4, .30, 0, .72], [7, -24, 8, 4.3, -.33, 2.1, .70], [0, -52, 17, 6.4, .19, 4.0, .80], [-19, -20, 10, 5.5, -.27, 1.2, .72], [20, -17, 10, 5.0, .28, 5.1, .72], [2, -36, 13, 8.5, -.24, 3.3, .76]];
window.CAMS = { home: [[0, 1.72, .35], 0, -11, 74], desk: [[0, 1.62, -1.9], 0, -30, 52], left: [[0, 1.7, -.6], -48, -10, 70], right: [[0, 1.7, -.6], 48, -10, 70], back: [[0, 1.7, -3], 180, -8, 70], out: [[0, 1.55, 3.2], 0, -3, 62], shelf: [[-.55, 1.5, -3.6], -32, -4, 60], globe: [[.5, 1.5, -2.8], 28, -16, 56], chest: [[-.4, 1.35, -1.0], -20, -38, 50], book: [[.40, 1.62, -2.95], 0, -66, 46], drawer: [[0, 1.75, -2.1], 0, -44, 46], windows: [[0, 1.6, -3.2], 0, -3, 66] };
window.render = function (o) {
  const W = o.w || 720, H = o.h || 1600; if (cv.width !== W || cv.height !== H) { cv.width = W; cv.height = H }
  const t = o.t ?? 12.3, pal = palette(o.hour ?? 10.5);
  const [eye, yaw, pitch, fov] = typeof o.cam === 'string' ? CAMS[o.cam] : o.cam;
  const y = yaw * RAD, p = pitch * RAD, f = [Math.sin(y) * Math.cos(p), Math.sin(p), -Math.cos(y) * Math.cos(p)], r = [Math.cos(y), 0, Math.sin(y)], u = V.cross(r, f);
  const asp = W / H, vp = M.mul(M.persp(fov * RAD, asp, .12, 4200), M.look(eye, r, u, f));
  // the ship rolls; seen from on board, the world outside tips the other way
  const roll = o.still ? 0 : (1.5 * Math.sin(t * .55) + .5 * Math.sin(t * .93 + 1)) * RAD, tip = o.still ? 0 : (.9 * Math.sin(t * .43 + 2) + .3 * Math.sin(t * .81)) * RAD, heave = o.still ? 0 : .16 * Math.sin(t * .47 + .6);
  const rock = M.mul(M.trans(0, heave, 0), M.mul(M.rot([0, 0, 1], roll), M.rot([1, 0, 0], tip))), un = M.inv(rock), vpw = M.mul(vp, un);
  const W3 = a => M.apply(rock, a, 0).slice(0, 3), eyeW = M.apply(rock, eye).slice(0, 3);
  const hr = (((o.hour ?? 10.5) % 24) + 24) % 24, st = (a, b, x) => { const q = Math.min(1, Math.max(0, (x - a) / (b - a))); return q * q * (3 - 2 * q) }, low = Math.max(1 - st(6.8, 8.6, hr), st(15.8, 17.6, hr));
  const flick = .92 + .08 * Math.sin(t * 7.3) * Math.sin(t * 4.1 + 1), disc = dirOf(pal.discAz, pal.discEl);
  const base = { u_viewProj: vp, u_eye: eye, u_right: r, u_up: u, u_low: low, u_sunDir: V.norm(V.lerp(dirOf(26, 30), dirOf(8, 6.5), low)), u_sun: pal.sun, u_skyLight: pal.sky, u_ground: pal.ground, u_lamp: V.mul(pal.lamp, flick), u_haze: pal.haze, u_mid: pal.mid, u_zenith: pal.zenith, u_discDir: M.apply(un, disc, 0).slice(0, 3), u_disc: pal.disc, u_time: t, u_exposure: pal.exposure, u_screen: [1 / W, 1 / H] };
  const out = { ...base, u_viewProj: vpw, u_eye: eyeW, u_right: W3(r), u_up: W3(u), u_discDir: disc };
  gl.viewport(0, 0, W, H); gl.clearColor(0, 0, 0, 1); gl.depthMask(true); gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT); gl.enable(gl.DEPTH_TEST); gl.depthFunc(gl.LEQUAL); gl.enable(gl.CULL_FACE); gl.disable(gl.BLEND);
  const bind = (un, t, k = gl.TEXTURE_2D) => { gl.activeTexture(gl.TEXTURE0 + un); gl.bindTexture(k, t) };
  bind(0, S.tex.sheet, gl.TEXTURE_2D_ARRAY); bind(1, S.tex.light); bind(2, S.tex.matcap); bind(3, S.tex.water); bind(5, S.tex.dusk);
  const see = c => { let bad = 0; for (let k = 0; k < 8; k++) { const q = M.apply(vp, [k & 1 ? c.hi[0] : c.lo[0], k & 2 ? c.hi[1] : c.lo[1], k & 4 ? c.hi[2] : c.lo[2]]); const m = (q[0] < -q[3]) | (q[0] > q[3]) << 1 | (q[1] < -q[3]) << 2 | (q[1] > q[3]) << 3 | (q[2] < -q[3]) << 4; bad = k ? bad & m : m } return !bad };
  let tris = 0, calls = 0;
  const draw = (g, o, m, extra = {}) => { g.set({ u_model: M.mul(M.trans(...o.at), M.mul(m || M.id(), M.scale(o.s))), u_turn: M.m3(m || M.id()), ...extra }); gl.bindVertexArray(o.vao); gl.drawElements(gl.TRIANGLES, o.count, gl.UNSIGNED_SHORT, 0); tris += o.count / 3; calls++ };
  let g = S.prog.ship; gl.useProgram(g.p); g.set({ ...base, u_sheet: 0, u_lightMap: 1, u_duskMap: 5, u_curl: 0, u_matcap: 2, u_glow: pal.glow * flick, u_mark: [0, 0, 0], u_mark: o.box ? [1.5 * (o.gleam || 0), 1.05 * (o.gleam || 0), .4 * (o.gleam || 0)] : [0, 0, 0], u_markLo: o.box ? o.box.slice(0, 3) : [-1e3, -1e3, -1e3], u_markHi: o.box ? o.box.slice(3) : [1e3, 1e3, 1e3], u_flame: [1, 1, 1], u_alpha: 1, u_wind: [0, 0, -.035] });
  const sway = (k, a) => M.mul(M.rot([0, 0, 1], -roll * 1.6 + a * RAD * Math.sin(t * 1.3 + k)), M.rot([1, 0, 0], -tip * 1.6 + a * .6 * RAD * Math.sin(t * 1.1 + k * 2)));
  for (const n in S.parts) { if (n === 'curtain' || (n === 'porch' && !o.door) || (n === 'treasure' && !o.lid) || (n.startsWith('leaf') && !o.book) || n.startsWith('pane') || n === 'nilaglass') continue; const o2 = S.parts[n]; let m = null;
    if (n === 'wheel') m = M.rot([0, 0, 1], (o.wheel || 0) * RAD); if (n.startsWith('lantern')) m = sway(n.charCodeAt(7), 1.4); if (n === 'plate') m = sway(5, .5); if (n === 'bell') m = sway(3, .8);
    if (n === 'door') m = M.rot([0, 1, 0], (o.door || 0) * RAD); if (n === 'cover') m = M.rot([0, 0, 1], (o.book || 0) * 176 * RAD); if (n === 'leaf0' || n === 'leaf1') { const q = o[n] || 0; m = M.rot([0, 0, 1], q * 172 * RAD); g.set({ u_curl: .22 * Math.sin(Math.PI * q) }) } else g.set({ u_curl: 0 });
    if (n === 'drawer') m = M.trans(0, 0, (o.drawer || 0) * .34); if (n === 'tome') m = M.trans((o.tome || 0) * .09, 0, (o.tome || 0) * .12); if (n === 'globe') m = M.rot([Math.sin(23.4 * RAD), Math.cos(23.4 * RAD), 0], (o.spin ?? 40) * RAD); if (n === 'hour' || n === 'minute') m = M.rot(V.norm([-.894, 0, .447]), n === 'hour' ? hr * 30 * RAD : hr * 360 * RAD);
    if (n === 'compass') m = M.rot([0, Math.cos(24 * RAD), Math.sin(24 * RAD)], (Math.sin(t * .4) * 5 + 8) * RAD);
    if (n === 'water') { g.set({ u_glow: .9, u_model: M.mul(M.trans(...o2.at), [o2.s, 0, 0, 0, 0, o2.s * (o.water ?? .62), 0, 0, 0, 0, o2.s, 0, 0, 0, 0, 1]), u_turn: M.m3(M.id()) }); gl.bindVertexArray(o2.vao); gl.drawElements(gl.TRIANGLES, o2.count, gl.UNSIGNED_SHORT, 0); calls++; g.set({ u_glow: pal.glow * flick }); continue }
    if (n === 'door0' || n === 'door1') m = M.rot([0, 1, 0], (o[n] || 0) * RAD); if (n === 'hatch') m = M.rot([1, 0, 0], (o.hatch || 0) * RAD);
    if (n === 'lid') m = M.rot([Math.cos(22 * RAD), 0, -Math.sin(22 * RAD)], -(o.lid || 0) * RAD);
    const inside = false;
    draw(g, o2, m, { ...(o.box ? {} : { u_mark: o.mark === n ? [1.5, 1.05, .4] : [0, 0, 0] }), u_lamp: inside ? V.mul([1, .43, .107], 2.1 * flick / pal.exposure) : base.u_lamp, u_glow: inside || n === 'treasure' ? 1.7 * flick : pal.glow * flick }) }
  g.set({ ...(o.box ? {} : { u_mark: [0, 0, 0] }), u_lamp: base.u_lamp, u_glow: pal.glow * flick });
  for (const c of S.chunks) if (c.kind !== 'glass' && see(c) && !(o.low && c.kind === 'fine')) draw(g, c);
  gl.disable(gl.CULL_FACE); g = S.prog.cloth; gl.useProgram(g.p); g.set({ ...base, u_sheet: 0, u_lightMap: 1, u_duskMap: 5, u_push: [.05, 0, .50], u_ripple: [2.6, 1.1, 1.7, .10] }); draw(g, S.parts.curtain);
  if (S.parts.flags) { g.set({ u_push: [.60, 0, .80], u_ripple: [3.4, .8, 6.2, .13] }); draw(g, S.parts.flags) }
  if (S.parts.gull) {   // they fly in the outside world, which tips against the ship
    const pl = [], bt = []; for (const [cx, cz, R, y, w, ph, sz] of BIRDS) { const a = t * w + ph, flap = Math.min(1, Math.max(0, .5 + 1.1 * Math.sin(t * .37 + ph * 2.3))); pl.push(cx + Math.cos(a) * R, y + .8 * Math.sin(t * .31 + ph), cz + Math.sin(a) * R, (w > 0 ? Math.PI : 0) + a); bt.push(t * 8.2 + ph * 5, .10 + .62 * flap, w > 0 ? -.34 : .34, sz) }
    const b = S.prog.bird, gu = S.parts.gull; gl.useProgram(b.p); b.set({ ...out, u_unit: gu.s, u_place: pl, u_beat: bt }); gl.bindVertexArray(gu.vao); gl.drawElementsInstanced(gl.TRIANGLES, gu.count, gl.UNSIGNED_SHORT, 0, BIRDS.length); tris += gu.count / 3 * BIRDS.length; calls++ }
  g = S.prog.sea; gl.useProgram(g.p); g.set({ ...out, u_water: 3, u_seaY: SEA, u_run: -t * 2.6, u_shade: pal.shade, u_deep: pal.deep, u_shallow: pal.shallow, u_crest: V.mul(pal.crest, .55), u_foam: V.add(V.mul(V.mul(pal.foam, 1), .0), pal.foam.map((x, i) => x * (.35 * pal.sun[i] + .65 * pal.sky[i] + .12))) });
  gl.bindVertexArray(S.sea); gl.drawElements(gl.TRIANGLES, S.seaN, gl.UNSIGNED_SHORT, 0); tris += S.seaN / 3;
  g = S.prog.sky; gl.useProgram(g.p); g.set({ ...out, u_unproject: M.inv(vpw), u_stars: pal.stars, u_discSize: Math.cos(pal.discSize * RAD) }); gl.bindVertexArray(S.none); gl.drawArrays(gl.TRIANGLES, 0, 3);
  g = S.prog.sprite; gl.useProgram(g.p); g.set({ ...out, u_picture: 4, u_cloudLit: pal.cloudLit, u_cloudShade: pal.cloudShade }); gl.bindVertexArray(S.quad); gl.enable(gl.BLEND); gl.blendFunc(gl.SRC_ALPHA, gl.ONE_MINUS_SRC_ALPHA); gl.depthMask(false);
  const flat = (az, el, w, rect, dist, kind, color, flip) => { const d = dirOf(az, 0), side = [Math.cos(az * RAD), 0, Math.sin(az * RAD)], hw = dist * Math.tan(w * RAD / 2), hh = hw * rect[3] / rect[2] * (rect[4] || 1);
    g.set({ u_kind: kind, u_color: color, u_center: [eyeW[0] + d[0] * dist, SEA + (kind === 1 ? -dist * .0045 : dist * Math.tan(el * RAD)), eyeW[2] + d[2] * dist], u_size: [hw * (flip ? -1 : 1), hh, hh, 0], u_rect: rect.slice(0, 4), u_side: side, u_rise: [0, 1, 0] }); gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4); calls++ };
  if (S.tex.clouds) { bind(4, S.tex.clouds); const A = S.atlas.clouds.rects; CLOUDS.forEach(([az, el, w, k, hz], i) => { const a = ((az + t * .035 * (1 + (i % 3) * .3) + 90) % 180 + 180) % 180 - 90; flat(a, el, w, A[k % A.length], 2600 - i * 20, 0, [hz, 0, 0, 1], i % 2) }) }
  if (S.tex.isles) { bind(4, S.tex.isles); const A = S.atlas.isles.rects; ISLES.forEach(([az, el, w, k, hz], i) => flat(az, 0, w, A[k % A.length], 1500 - i * 10, 1, [hz, 0, 0, 1], i % 2)) }
  // glass, then glows
  g = S.prog.ship; gl.useProgram(g.p); g.set({ u_alpha: .20, u_glow: pal.glow * .22 }); for (const c of S.chunks) if (c.kind === 'glass' && see(c)) draw(g, c); for (const i of [0, 1]) draw(g, S.parts['pane' + i], sway(48 + i, 1.4)); draw(g, S.parts.nilaglass);
  g = S.prog.sprite; gl.useProgram(g.p); gl.blendFunc(gl.ONE, gl.ONE); gl.bindVertexArray(S.quad); const gk = Math.min(1, V.len(pal.lamp) * .55);
  g.set({ ...base, u_kind: 2, u_side: r, u_rise: u, u_rect: [0, 0, 1, 1] });
  S.lights.forEach((l, i) => { g.set({ u_center: l, u_size: [.52, .52, 0, 0], u_color: [1, .62, .26, .85 * gk * flick] }); gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4) });
  const dk = Math.min(1, V.len(pal.disc)); g.set({ ...out, u_kind: 2, u_side: W3(r), u_rise: W3(u), u_center: V.add(eyeW, V.mul(disc, 3000)), u_size: [900, 900, 0, 0], u_color: [...V.mul(V.norm(pal.disc), 1), .30 * dk] }); gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4);
  { const sh = S.prog.shaft, k = V.dot(pal.sun, [.3, .5, .2]); gl.useProgram(sh.p); sh.set({ ...base, u_reach: 4.6, u_color: [...V.mul(V.norm(pal.sun), 1), .17 * Math.min(1.2, k)] }); gl.disable(gl.CULL_FACE); gl.bindVertexArray(S.shafts); gl.drawArrays(gl.TRIANGLES, 0, S.shaftN); gl.enable(gl.CULL_FACE) }
  if (!o.still) { const m = S.prog.mote, box = [3.4, 2.6, 3.6], day = Math.min(1, V.len(pal.sun) / 2.2), c = V.lerp([1, .62, .28], V.norm(pal.sun).map(x => x * 1.3), day);
    gl.useProgram(m.p); m.set({ ...base, u_box: box, u_middle: V.add(eye, V.add(V.mul(f, 1.9), [0, .1, 0])), u_drift: [.05, .012, -.09], u_pixels: H / 2 / Math.tan(fov * RAD / 2), u_color: [...c, .34] }); gl.bindVertexArray(S.motes); gl.drawArrays(gl.POINTS, 0, 90); calls++ }
  gl.depthMask(true); gl.disable(gl.BLEND); gl.enable(gl.CULL_FACE); gl.bindVertexArray(null);
  const e = gl.getError(); return { tris, calls, err: e };
};
window.ready = load().then(() => 'ok', e => 'FAIL ' + e.message + '\n' + (e.stack || ''));
