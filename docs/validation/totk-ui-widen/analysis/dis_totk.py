import sys
from capstone import Cs, CS_ARCH_ARM64, CS_MODE_LITTLE_ENDIAN

path = r'C:\Users\ahearnlam\AppData\Local\Temp\s2a-totk\text.bin'
base_addr = int(sys.argv[1], 16) if len(sys.argv) > 1 else 0
before = int(sys.argv[2]) if len(sys.argv) > 2 else 120
after = int(sys.argv[3]) if len(sys.argv) > 3 else 200

with open(path, 'rb') as f:
    data = f.read()

start = max(0, base_addr - before * 4)
end = min(len(data), base_addr + after * 4)
chunk = data[start:end]

md = Cs(CS_ARCH_ARM64, CS_MODE_LITTLE_ENDIAN)
md.detail = False
for insn in md.disasm(chunk, start):
    mark = '>>' if insn.address == base_addr else '  '
    print('%s 0x%08x: %-8s %s' % (mark, insn.address, insn.mnemonic, insn.op_str))