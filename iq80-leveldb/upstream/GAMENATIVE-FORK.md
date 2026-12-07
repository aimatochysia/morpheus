# GameNative fork of iq80 leveldb

Branch `gamenative`, based on upstream tag **0.12** (Jun 2019, the final release).
Upstream: https://github.com/dain/leveldb · License: Apache 2.0, unchanged.

Consumed by [GameNative](https://github.com/utkarshdalal/GameNative) as a git submodule. A
pure-Java port is required there because the app needs a custom Java comparator (`idb_cmp1`, for
Chromium IndexedDB), which rules out the native JNI bindings.

## Changes vs 0.12

One commit each.

| Commit | Change |
|---|---|
| 1 | Replace Guava `Throwables.propagate` with `RuntimeException` (removed in Guava 33) |
| 2 | Per-thread snappy scratch buffer — concurrent decompression corrupted blocks |
| 3 | `Options.compactionEnabled` (default `true`) for read-only/transient opens |
| 4 | Synchronous memtable flush when compaction is disabled |

3 and 4 are a pair: 3 without 4 freezes memtables that are never flushed.

Only 1 is cosmetic. 2, 3 and 4 are concurrency fixes and all present the same way — a key that was
written is missing after reopen.

## Upstreaming

Not offered upstream. 0.12 is the last release, the project is unmaintained, and the one
concurrency PR was closed unmerged.
