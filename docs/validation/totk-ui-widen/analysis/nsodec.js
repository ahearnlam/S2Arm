const fs = require('fs');
const path = process.argv[2];
const out = process.argv[3] || 's2a-totk';
const b = fs.readFileSync(path);
const rd = (o) => b.readUInt32LE(o);
function lz4(block, outLen) {
  const dst = Buffer.alloc(outLen);
  let ip = 0, op = 0;
  while (ip < block.length) {
    const tok = block[ip++];
    let lit = tok >> 4;
    if (lit === 15) { let s; do { s = block[ip++]; lit += s; } while (s === 255); }
    block.copy(dst, op, ip, ip + lit); ip += lit; op += lit;
    if (ip >= block.length) break;
    const off = block[ip] | (block[ip + 1] << 8); ip += 2;
    let ml = tok & 15;
    if (ml === 15) { let s; do { s = block[ip++]; ml += s; } while (s === 255); }
    ml += 4;
    for (let i = 0; i < ml; i++) dst[op++] = dst[op - off];
  }
  return dst.subarray(0, op);
}
const flags = rd(0xc);
function seg(i) {
  const fileOff = rd(0x10 + i * 16), decSize = rd(0x18 + i * 16), compSize = rd(0x60 + i * 4);
  const comp = b.subarray(fileOff, fileOff + compSize);
  if (!((flags >> i) & 1)) return Buffer.from(comp.subarray(0, decSize));
  const r = lz4(comp, decSize);
  if (r.length !== decSize) throw new Error('size mismatch ' + r.length + ' vs ' + decSize);
  return Buffer.from(r);
}
fs.mkdirSync(out, { recursive: true });
const t = seg(0); fs.writeFileSync(out + '/text.bin', t);
const ro = seg(1); fs.writeFileSync(out + '/rodata.bin', ro);
const d = seg(2); fs.writeFileSync(out + '/data.bin', d);
console.log('flags', flags.toString(16), 'text', t.length, 'rodata', ro.length, 'data', d.length);
