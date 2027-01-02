# DeviceCMYK to RGB conversion corpus — 2 January 2027 (veraPDF 1.28.2)

Prepared on an x86_64 Android 36 emulator with `preparePdfA(..., claimConformance = true)` after batch 288 added DeviceCMYK-to-DeviceRGB conversion (`convertDeviceCmykToRgb`). All 15 prepared outputs **PASS** PDF/A-1B, PDF/A-2B and PDF/A-3B validation.

| Prepared file | Profile | Prepared SHA-256 | Checks | VeraPDF verdict | Failed rules |
|---|---|---|---:|---|---|
| [cmyk-operators-2b-claimed.pdf](./cmyk-operators-2b-claimed.pdf) | PDF/A-2B | `c59e5801baf9fad4…` | 164/164 | **PASS** | — |
| [cmyk-operators-3b-claimed.pdf](./cmyk-operators-3b-claimed.pdf) | PDF/A-3B | `c7dbe53eee9e12f3…` | 164/164 | **PASS** | — |
| [cmyk-operators-1b-claimed.pdf](./cmyk-operators-1b-claimed.pdf) | PDF/A-1B | `729e9f450678ef68…` | 179/179 | **PASS** | — |
| [cmyk-named-cs-2b-claimed.pdf](./cmyk-named-cs-2b-claimed.pdf) | PDF/A-2B | `864f734bc9af03c5…` | 195/195 | **PASS** | — |
| [cmyk-named-cs-1b-claimed.pdf](./cmyk-named-cs-1b-claimed.pdf) | PDF/A-1B | `6262a478a1278031…` | 205/205 | **PASS** | — |
| [cmyk-image-2b-claimed.pdf](./cmyk-image-2b-claimed.pdf) | PDF/A-2B | `99f2e2fe2e53c588…` | 172/172 | **PASS** | — |
| [cmyk-image-1b-claimed.pdf](./cmyk-image-1b-claimed.pdf) | PDF/A-1B | `bfea742ce9ecd884…` | 196/196 | **PASS** | — |
| [cmyk-inline-2b-claimed.pdf](./cmyk-inline-2b-claimed.pdf) | PDF/A-2B | `c8a0b33342104f39…` | 160/160 | **PASS** | — |
| [cmyk-inline-1b-claimed.pdf](./cmyk-inline-1b-claimed.pdf) | PDF/A-1B | `7f0bb2919575c4c1…` | 183/183 | **PASS** | — |
| [cmyk-form-2b-claimed.pdf](./cmyk-form-2b-claimed.pdf) | PDF/A-2B | `145254840cd5c942…` | 193/193 | **PASS** | — |
| [cmyk-form-1b-claimed.pdf](./cmyk-form-1b-claimed.pdf) | PDF/A-1B | `2ad4b9aa77da042c…` | 213/213 | **PASS** | — |
| [cmyk-pattern-2b-claimed.pdf](./cmyk-pattern-2b-claimed.pdf) | PDF/A-2B | `4d0df3f5068a6bce…` | 197/197 | **PASS** | — |
| [cmyk-pattern-1b-claimed.pdf](./cmyk-pattern-1b-claimed.pdf) | PDF/A-1B | `6050896f4d105aec…` | 215/215 | **PASS** | — |
| [cmyk-annots-2b-claimed.pdf](./cmyk-annots-2b-claimed.pdf) | PDF/A-2B | `f9a3bbd803936d8b…` | 216/216 | **PASS** | — |
| [cmyk-annots-1b-claimed.pdf](./cmyk-annots-1b-claimed.pdf) | PDF/A-1B | `fc7e956ad1309766…` | 239/239 | **PASS** | — |

Inputs and expectations:

- `cmyk-operators-2b-claimed.pdf`: DeviceCMYK fill (`k`) and stroke (`K`) operators in page content.
- `cmyk-operators-3b-claimed.pdf`: same operators sample prepared as PDF/A-3B.
- `cmyk-operators-1b-claimed.pdf`: same operators sample prepared as PDF/A-1B.
- `cmyk-named-cs-2b-claimed.pdf`: `/DeviceCMYK cs/sc`, `/DeviceCMYK CS/SC`, `scn` and a named `/CS0` colour-space resource resolving to DeviceCMYK.
- `cmyk-named-cs-1b-claimed.pdf`: same named colour-space sample prepared as PDF/A-1B.
- `cmyk-image-2b-claimed.pdf`: Flate-compressed 2x2 DeviceCMYK image XObject.
- `cmyk-image-1b-claimed.pdf`: same image sample prepared as PDF/A-1B (no /SMask added).
- `cmyk-inline-2b-claimed.pdf`: inline image `BI ... /CS /DeviceCMYK ... ID ... EI`.
- `cmyk-inline-1b-claimed.pdf`: same inline-image sample prepared as PDF/A-1B.
- `cmyk-form-2b-claimed.pdf`: Form XObject whose content stream paints DeviceCMYK (`k`/`K`).
- `cmyk-form-1b-claimed.pdf`: same Form XObject sample prepared as PDF/A-1B.
- `cmyk-pattern-2b-claimed.pdf`: tiling pattern whose content stream paints DeviceCMYK (`k`/`K`).
- `cmyk-pattern-1b-claimed.pdf`: same tiling-pattern sample prepared as PDF/A-1B.
- `cmyk-annots-2b-claimed.pdf`: Square annotation with an existing `/AP /N` appearance stream painting DeviceCMYK.
- `cmyk-annots-1b-claimed.pdf`: same annotation-appearance sample prepared as PDF/A-1B.

Full SHA-256 of the prepared files:

```
c59e5801baf9fad44897482ee9e57c65d340c1f68a87e75a89b7a206b5e9521e  cmyk-operators-2b-claimed.pdf
c7dbe53eee9e12f368e6b795a339f69c6910f7fa3dbfe6a1afff74d20fcd8bd3  cmyk-operators-3b-claimed.pdf
729e9f450678ef68921b097cc53567359fc41c3335c4cbe2c2bee798f6c50077  cmyk-operators-1b-claimed.pdf
864f734bc9af03c55de9da979c86f3cf414c27281521163dd8f3bbb3c2f820d0  cmyk-named-cs-2b-claimed.pdf
6262a478a1278031814f58cd917cea419e46b21493b2c62364b50508f68b986d  cmyk-named-cs-1b-claimed.pdf
99f2e2fe2e53c58895ab27125948fc323dd9ffd4dfb1c6b5c4e02a6b65afe290  cmyk-image-2b-claimed.pdf
bfea742ce9ecd8846ca66905b37ba113d2ec654177b32d0297c26a8c33cce79d  cmyk-image-1b-claimed.pdf
c8a0b33342104f390370d1f8445425945d3b7dbf956d8db2e9f8c3d656553bed  cmyk-inline-2b-claimed.pdf
7f0bb2919575c4c1497585d366b50a6ca79979cf0f92f6bdc01b88dfb16ee925  cmyk-inline-1b-claimed.pdf
145254840cd5c94215d073209e440c4aa77439ef9015df19a6716a74a7927510  cmyk-form-2b-claimed.pdf
2ad4b9aa77da042ca6c36c41e48a216d56c06b3d42e62c06febfc8537d5b5b07  cmyk-form-1b-claimed.pdf
4d0df3f5068a6bcebc3e7a5e373ae0b66300dee1a38528cc277ddb48e5486dfb  cmyk-pattern-2b-claimed.pdf
6050896f4d105aec46f5306299db9645d82cc5b9a6f69a7198dda2c9013e9081  cmyk-pattern-1b-claimed.pdf
f9a3bbd803936d8b29e3b3b313129caf072d5db55552f2db9ff0fdae667dea8c  cmyk-annots-2b-claimed.pdf
fc7e956ad13097660ac8811798c3940a776fbff005cb079873e9ea2d47d61447  cmyk-annots-1b-claimed.pdf
```

Before `preparePdfA`, every source sample failed veraPDF PDF/A-2B rule `6.2.4.3-3` (DeviceCMYK without a CMYK OutputIntent or DefaultCMYK): `cmyk-operators-source` 4 checks, `cmyk-named-cs-source` 9, `cmyk-image-source` 1, `cmyk-inline-source` 1, `cmyk-form-source` 4, `cmyk-pattern-source` 4, `cmyk-annots-source` 4 (plus the source-level metadata failures). After preparation there is no `6.2.4.3-3` failure in any profile. The conversion uses the simple subtractive formula `rgb = (1 - cmyk) * (1 - k)` and preserves any source that already declares a CMYK OutputIntent. Shadings and images whose filter/bit depth cannot be converted are left untouched (documented limitation). Prepared files and sanitized veraPDF JSON/text reports are committed next to this file.
