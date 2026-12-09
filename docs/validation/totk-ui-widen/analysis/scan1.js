const fs = require('fs');
const D = 's2a-totk/';
const ro = fs.readFileSync(D + 'rodata.bin'), da = fs.readFileSync(D + 'data.bin'), tx = fs.readFileSync(D + 'text.bin');
const RO_BASE = 45850624, DA_BASE = 56004608;
function scanPairs(buf, base, name) {
  const hits = [];
  for (let i = 0; i + 8 <= buf.length; i += 4) {
    const a = buf.readUInt32LE(i), b = buf.readUInt32LE(i + 4);
    if ((a === 1600 && (b === 896 || b === 900)) || ((a === 896 || a === 900) && b === 1600)) hits.push([base + i, a, b]);
    if ((a === 1920 && b === 1080) || (a === 1080 && b === 1920)) hits.push([base + i, a, b]);
  }
  console.log(name, 'int pairs', hits.length);
  for (const h of hits.slice(0, 20)) console.log('  off', '0x' + h[0].toString(16), h[1], h[2]);
}
function scanFPairs(buf, base, name) {
  const hits = [];
  for (let i = 0; i + 8 <= buf.length; i += 4) {
    const a = buf.readFloatLE(i), b = buf.readFloatLE(i + 4);
    const ok = (v, w) => Math.abs(v - w) < 0.01;
    if ((ok(a, 1600) && (ok(b, 896) || ok(b, 900))) || ((ok(a, 896) || ok(a, 900)) && ok(b, 1600))) hits.push([base + i, a, b]);
  }
  console.log(name, 'float pairs', hits.length);
  for (const h of hits.slice(0, 30)) console.log('  off', '0x' + h[0].toString(16), h[1], h[2]);
}
function scanF(buf, base, name, target, tol) {
  const hits = [];
  for (let i = 0; i + 4 <= buf.length; i += 4) {
    const a = buf.readFloatLE(i);
    if (Math.abs(a - target) < tol) hits.push(base + i);
  }
  console.log(name, 'f32', target, 'count', hits.length, hits.slice(0, 20).map(x => '0x' + x.toString(16)).join(' '));
}
scanPairs(ro, RO_BASE, 'rodata'); scanPairs(da, DA_BASE, 'data'); scanPairs(tx, 0, 'text');
scanFPairs(ro, RO_BASE, 'rodata'); scanFPairs(da, DA_BASE, 'data');
scanF(ro, RO_BASE, 'rodata', 1600, 0.01); scanF(da, DA_BASE, 'data', 1600, 0.01);
scanF(ro, RO_BASE, 'rodata', 896, 0.01); scanF(da, DA_BASE, 'data', 896, 0.01);
// movz #1600 / #896 in text
let mv = [];
for (let i = 0; i + 4 <= tx.length; i += 4) {
  const w = tx.readUInt32LE(i);
  if ((w & 0xffe0001f) === 0x52800000 || (w & 0xffe0001f) === 0xd2800000) {
    const imm = (w >> 5) & 0xffff;
    if (imm === 1600 || imm === 896 || imm === 900 || imm === 1920) mv.push([i, imm, (w >>> 31) ? 'x' : 'w', w & 31]);
  }
}
console.log('movz hits', mv.length);
for (const m of mv.slice(0, 60)) console.log('  text+0x' + m[0].toString(16), m[1], m[2] + m[3]);
