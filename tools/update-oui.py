"""Rebuild the offline vendor pack from local IEEE CSVs. See docs/identity.md."""
import csv
import gzip
from pathlib import Path
import re
import sys

source = Path(sys.argv[1])
target = Path(__file__).resolve().parents[1] / 'overlay/usr/share/cortex-clientid/oui.gz'
prefixes = {6: {}, 7: {}, 9: {}}
for name, width in [('oui', 6), ('mam', 7), ('oui36', 9), ('iab', 9)]:
    with (source / (name + '.csv')).open(encoding='utf-8-sig', newline='') as f:
        rows = csv.DictReader(f)
        assignments = 0
        for row in rows:
            key = row['Assignment'].strip().upper()
            vendor = ' '.join(row['Organization Name'].split())
            if not re.fullmatch('[0-9A-F]{%d}' % width, key) or not vendor:
                raise ValueError(f'{name}.csv:{rows.line_num}: invalid assignment')
            prefixes[width].setdefault(int(key, 16), vendor)
            assignments += 1
        if not assignments:
            raise ValueError(f'{name}.csv: no assignments')

lines = []
for width, entries in prefixes.items():
    lines.append(f'#{width}\n')
    previous = 0
    for key, vendor in sorted(entries.items()):
        lines.append(f'{key - previous:X}\t{vendor}\n')
        previous = key

target.parent.mkdir(parents=True, exist_ok=True)
target.write_bytes(gzip.compress(''.join(lines).encode(), compresslevel=9, mtime=0))
