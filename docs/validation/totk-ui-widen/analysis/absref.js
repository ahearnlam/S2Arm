const fs = require('fs');
const tx = fs.readFileSync('s2a-totk/text.bin');
const n = tx.length / 4;
const targets = process.argv.slice(2).map(s => parseInt(s, 16));
function patternsFor(t) {
  const seg = [t & 0xffff, (t >>> 16) & 0xffff, (t >>> 32) & 0xffff];
  const out = [];
  // MOVZ/MOVK Xd: MOVZ 0xD2800000|hw<<21|imm<<5|rd ; MOVK 0xF2800000|hw<<21|imm<<5|rd
  for (let sh = 0; sh < 3; sh++) {
    if (!seg[sh]) continue;
    const hw = sh & 3;
    out.push({ kind: sh === 0 ? 'movz' : 'movk', pat: (sh === 0 ? 0xD2800000 : 0xF2800000) | (hw << 21) | (seg[sh] << 5), mask: 0xFFE0001F, shift: sh * 16, seg: seg[sh] });
  }
  return out;
}
const all = [];
for (const t of targets) for (const p of patternsFor(t)) all.push({ t, ...p });
const hits = [];
for (let i = 0; i < n; i++) {
  const w = tx.readUInt32LE(i * 4);
  for (const p of all) if ((w & p.mask) === p.pat) hits.push([i * 4, p.t, p.kind, p.shift, w & 31]);
}
console.log('abs pattern hits', hits.length);
for (const h of hits.slice(0, 120)) console.log('text+0x' + h[0].toString(16), 'target', h[1].toString(16), h[2], 'shift', h[3], 'x' + h[4]);
