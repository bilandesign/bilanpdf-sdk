#!/usr/bin/env node
// Minimal dependency-free PDF generator for validation.
// Usage:
//   node simple-pdf.js <output.pdf> [pageCount] [mixed|a4] [paddingMb]
//
// "mixed" makes pages with different dimensions (A4, Letter, tall page).
// paddingMb adds a large PDF comment before the xref table (file-size stress test).

const fs = require("fs");

function escapeText(value) {
    return value.replace(/\\/g, "\\\\").replace(/\(/g, "\\(").replace(/\)/g, "\\)");
}

function buildPdf(pageSpecs, paddingMb) {
    const objects = [];
    objects[1] = "<< /Type /Catalog /Pages 2 0 R >>";
    objects[2] = ""; // filled after pages are built
    objects[3] = "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>";

    let nextId = 4;
    const kids = [];

    for (const spec of pageSpecs) {
        const pageId = nextId++;
        const contentId = nextId++;

        const fontSize = 24;
        let stream = `BT /F1 ${fontSize} Tf 40 ${spec.height - 70} Td `;
        spec.lines.forEach((line, index) => {
            if (index > 0) stream += `0 -${fontSize + 12} Td `;
            stream += `(${escapeText(line)}) Tj `;
        });
        stream += "ET";

        objects[contentId] = `<< /Length ${stream.length} >>\nstream\n${stream}\nendstream`;
        objects[pageId] = `<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${spec.width} ${spec.height}] `
            + `/Resources << /Font << /F1 3 0 R >> >> /Contents ${contentId} 0 R >>`;
        kids.push(`${pageId} 0 R`);
    }

    objects[2] = `<< /Type /Pages /Kids [${kids.join(" ")}] /Count ${kids.length} >>`;

    let output = "%PDF-1.4\n";
    const offsets = [];

    for (let id = 1; id < objects.length; id++) {
        offsets[id] = output.length;
        output += `${id} 0 obj\n${objects[id]}\nendobj\n`;
    }

    if (paddingMb > 0) {
        // A legal PDF comment line, ignored by readers, repeated to grow the file.
        const line = "%" + "A".repeat(1022) + "\n";
        const lines = Math.ceil((paddingMb * 1024 * 1024) / line.length);
        output += line.repeat(lines);
    }

    const xrefOffset = output.length;
    output += `xref\n0 ${objects.length}\n0000000000 65535 f \n`;
    for (let id = 1; id < objects.length; id++) {
        output += `${String(offsets[id]).padStart(10, "0")} 00000 n \n`;
    }
    output += `trailer\n<< /Size ${objects.length} /Root 1 0 R >>\nstartxref\n${xrefOffset}\n%%EOF\n`;

    return output;
}

const outputPath = process.argv[2];
const pageCount = Number(process.argv[3] || 3);
const mode = process.argv[4] || "mixed";
const paddingMb = Number(process.argv[5] || 0);

if (!outputPath) {
    console.error("usage: node simple-pdf.js <output.pdf> [pageCount] [mixed|a4]");
    process.exit(2);
}

const sizes = [
    { width: 595, height: 842, label: "A4" },
    { width: 612, height: 792, label: "Letter" },
    { width: 400, height: 1200, label: "Tall" }
];

const specs = [];
for (let i = 0; i < pageCount; i++) {
    const size = mode === "a4" ? sizes[0] : sizes[i % sizes.length];
    specs.push({
        width: size.width,
        height: size.height,
        lines: [
            `Page ${i + 1} of ${pageCount}`,
            `Size ${size.width} x ${size.height} (${size.label})`,
            "BilanPDF validation"
        ]
    });
}

fs.writeFileSync(outputPath, Buffer.from(buildPdf(specs, paddingMb), "latin1"));
console.log(`wrote ${outputPath} (${pageCount} pages, ${mode}, padding ${paddingMb} MB)`);
