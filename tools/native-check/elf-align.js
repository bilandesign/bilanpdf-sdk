#!/usr/bin/env node
// ELF PT_LOAD alignment checker for 16 KB page-size compatibility.
// Usage: node elf-align.js <file.so> [more.so ...]
//
// 16 KB alignment is required for 64-bit ELF libraries. 32-bit mismatches
// are reported as warnings only (the Android requirement targets 64-bit).

const fs = require("fs");

function check(file) {
    const buf = fs.readFileSync(file);

    if (buf.length < 52 || buf.toString("latin1", 0, 4) !== "\x7fELF") {
        console.error(`${file}: not an ELF file`);
        return false;
    }

    const is64 = buf[4] === 2;
    const le = buf[5] === 1;

    const u16 = (o) => (le ? buf.readUInt16LE(o) : buf.readUInt16BE(o));
    const u32 = (o) => (le ? buf.readUInt32LE(o) : buf.readUInt32BE(o));
    const u64 = (o) => Number(le ? buf.readBigUInt64LE(o) : buf.readBigUInt64BE(o));

    let phoff, phentsize, phnum;
    if (is64) {
        phoff = u64(32);
        phentsize = u16(54);
        phnum = u16(56);
    } else {
        phoff = u32(28);
        phentsize = u16(42);
        phnum = u16(44);
    }

    let loads = 0;
    let bad64 = 0;
    let bad32 = 0;

    console.log(`${file} (${is64 ? "ELF64" : "ELF32"})`);

    for (let i = 0; i < phnum; i++) {
        const off = phoff + i * phentsize;
        if (u32(off) !== 1) continue; // PT_LOAD

        loads++;
        const align = is64 ? u64(off + 48) : u32(off + 28);
        const ok = align === 0x4000;

        console.log(`  LOAD[${loads}] p_align=0x${align.toString(16)} ${ok ? "OK" : "EXPECTED 0x4000"}`);

        if (!ok) {
            if (is64) bad64++;
            else bad32++;
        }
    }

    if (loads === 0) {
        console.error(`${file}: no PT_LOAD segments`);
        return false;
    }

    if (bad64 > 0) {
        console.error(`${file}: FAIL (${bad64}/${loads} 64-bit LOAD segments not 16 KB aligned)`);
        return false;
    }

    if (bad32 > 0) {
        console.warn(`${file}: WARN (${bad32} 32-bit LOAD segments not 16 KB aligned; informational only)`);
    }

    console.log(`${file}: PASS (${loads} LOAD segments checked)`);
    return true;
}

const files = process.argv.slice(2);
if (files.length === 0) {
    console.error("usage: node elf-align.js <file.so> [more.so ...]");
    process.exit(2);
}

const ok = files.every((file) => check(file));
process.exit(ok ? 0 : 1);
