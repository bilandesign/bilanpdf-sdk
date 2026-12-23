param(
    [switch]$SkipNode
)

# Builds the Rust text core to WebAssembly:
#   web/pkg     -> Node (CommonJS) used by the tests
#   web/pkg-web -> browser (ES module + .wasm)
#
# Requires: rustup target add wasm32-unknown-unknown
#           cargo install wasm-bindgen-cli --version 0.2.130

$ErrorActionPreference = "Stop"
$root = Resolve-Path (Join-Path $PSScriptRoot "..")
$wasmBindgen = Join-Path $env:USERPROFILE ".cargo\bin\wasm-bindgen.exe"

Push-Location $root
try {
    cargo build --manifest-path native/bilanpdf-text/Cargo.toml --target wasm32-unknown-unknown --release
    if ($LASTEXITCODE -ne 0) { throw "cargo build failed" }

    $wasm = "native/bilanpdf-text/target/wasm32-unknown-unknown/release/bilanpdf_text.wasm"
    & $wasmBindgen $wasm --target nodejs --out-dir web/pkg
    & $wasmBindgen $wasm --target web --out-dir web/pkg-web

    if (-not $SkipNode) {
        node web/test/normalize.test.mjs
    }
} finally {
    Pop-Location
}
