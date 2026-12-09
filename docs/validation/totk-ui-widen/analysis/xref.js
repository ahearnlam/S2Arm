const fs = require('fs');
const tx = fs.readFileSync('s2a-totk/text.bin');
const WORD = tx.length / 4;
function sx(v, bits) { const m = 1 << (bits - 1); return (v & (m - 1)) - (v & m); }
const targets = process.argv.slice(2).map(s => parseInt(s, 16));
const hits = [];
for (let i = 0; i + 2 <= WORD; i++) {
  const pc = i * 4;
  const w = tx.readUInt32LE(pc);
  // ADRP: x?1 10000 immlo... Rd
  if ((w & 0x9f000000) === 0x90000000) {
    const immlo = (w >>> 29) & 3, immhi = (w >>> 5) & 0x7ffff, rd = w & 31;
    const imm = (sx((immhi << 2) | immlo, 21) << 12) >>> 0;
    const page = ((pc & ~0xfff) + imm) >>> 0;
    for (const t of targets) {
      if (Math.abs(page - t) < 0x4000) hits.push([pc, page, rd]);
    }
  }
}
console.log('adrp hits near targets:', hits.length);
for (const h of hits.slice(0, 30)) console.log('text+0x' + h[0].toString(16), 'page 0x' + h[1].toString(16), 'x' + h[2]);
