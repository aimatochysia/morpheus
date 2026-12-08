#!/usr/bin/env python3
"""Small changes to termux-packages recipes so the userland builds on GitHub runners.

ncurses downloads foot's source from codeberg.org only to install foot's terminfo; codeberg
does not answer GitHub runners reliably, and Morpheus has no terminal, so foot is dropped.
"""
import re, sys

root = sys.argv[1]
p = f"{root}/packages/ncurses/build.sh"
s = open(p).read()
# Array entries: the foot entry is the last one in each array and carries the closing paren.
s, n = re.subn(r'\n\s*"\$\(\. "\$TERMUX_SCRIPTDIR/x11-packages/foot/build\.sh"; echo "\$TERMUX_PKG_[A-Z0-9]+"\)"\)', ')', s)
assert n == 3, f"expected 3 foot array entries, found {n}"
s, n = re.subn(r'\n\s*cp "\$TERMUX_PKG_TMPDIR"/full-terminfo/f/foot\{,\+base,-direct\} "\$TI/f/"', '', s)
assert n == 1, n
s, n = re.subn(r'\n\s*# Upstream instructions for building foot.s terminfo\n.*\n\s*sed .*foot\.info" \| \\\n\s*tic -x -e foot,foot-direct -o "\$TI" -', '', s)
assert n == 1, n
open(p, "w").write(s)
print("ncurses: foot terminfo dropped")
