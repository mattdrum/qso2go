#!/usr/bin/env python3
"""Generate JS8 receive tables from the checked-in, pinned GPL JS8Call source.
Pass --check to verify reproducibility without writing files.
"""
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[2]
UPSTREAM = ROOT/'third_party/js8call'
source = (UPSTREAM/'lib/ft8/bpdecode174.f90').read_text()
checks = [int(n)-1 for n in re.findall(r'\d+', re.search(r'data Nm/(.*?)/',source,re.S)[1])]
assert len(checks) == 87*7
header = '// Generated from pinned JS8Call bpdecode174.f90; GPL-3.0.\nstatic const int js8_checks[87][7] = {\n'
header += ''.join(' {'+','.join(map(str,checks[i:i+7]))+'},\n' for i in range(0,len(checks),7))+'};\n'
source = re.sub(r'/\*.*?\*/','',(UPSTREAM/'jsc_map.cpp').read_text(),flags=re.S)
entries = re.findall(r'\{("(?:\\.|[^"\\])*")\s*,\s*(\d+)\s*,\s*(\d+)\}',source)
assert len(entries) == 262144
assert [int(e[2]) for e in entries] == list(range(262144))
dictionary = '// JS8Call JSC dictionary, GPL-3.0-or-later; Latin-1 order preserved.\nstatic const char *const js8_dictionary[262144] = {\n'
dictionary += ''.join(e[0]+',\n' for e in entries)+'};\n'
for name, content in [('js8_tables.h',header),('js8_dictionary.h',dictionary)]:
    path = ROOT/'app/src/main/cpp'/name
    if '--check' in sys.argv:
        assert path.read_text() == content, f'{name} is stale'
        print(name, 'matches pinned source')
    else:
        path.write_text(content)
