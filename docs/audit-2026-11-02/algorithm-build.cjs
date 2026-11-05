'use strict';

// Read-only adapter: transpile the original pure ETS modules for Node execution.
// This does not run the HarmonyOS compiler, Hypium, ArkUI, or the worker runtime.
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const repoRoot = path.resolve(__dirname, '../..');
const sourceRoot = path.join(repoRoot, 'entry/src/main/ets');
const outputDir = path.join(os.tmpdir(), 'sudoku-audit-2026-11-02');
let esbuildPath;

function getEsbuild() {
  if (esbuildPath) return require(esbuildPath);
  const candidates = [
    process.env.SUDOKU_AUDIT_ESBUILD,
    'esbuild',
    '/Applications/DevEco-Studio.app/Contents/tools/hvigor/hvigor/node_modules/esbuild',
    '/Applications/DevEco-Studio.app/Contents/tools/hvigor/node_modules/esbuild',
    '/opt/homebrew/lib/node_modules/wrangler/node_modules/esbuild',
    '/usr/local/lib/node_modules/wrangler/node_modules/esbuild',
  ].filter(Boolean);
  for (const candidate of candidates) {
    try {
      esbuildPath = require.resolve(candidate);
      return require(esbuildPath);
    } catch (error) {
      esbuildPath = undefined;
    }
  }
  throw new Error('No existing esbuild found. Set SUDOKU_AUDIT_ESBUILD to an installed esbuild package or lib/main.js path. No dependency is installed automatically.');
}

function build() {
  const esbuild = getEsbuild();
  fs.mkdirSync(outputDir, { recursive: true });
  const outfile = path.join(outputDir, 'algorithm-bundle.cjs');
  const entry = ['utils', 'models', 'constants'].flatMap(dir =>
    fs.readdirSync(path.join(sourceRoot, dir))
      .filter(name => name.endsWith('.ets') && !/Storage|HandDetector|BuiltinPuzzleLibrary|LanguagePreferences/.test(name))
      .map(name => `export * as ${name.slice(0, -4)} from ${JSON.stringify(path.join(sourceRoot, dir, name))};`)
  ).join('\n');
  esbuild.buildSync({
    stdin: { contents: entry, loader: 'ts', resolveDir: sourceRoot },
    outfile,
    bundle: true,
    platform: 'node',
    target: 'node20',
    format: 'cjs',
    resolveExtensions: ['.ets', '.ts', '.js'],
    loader: { '.ets': 'ts' },
    tsconfigRaw: { compilerOptions: { experimentalDecorators: true } },
    banner: { js: 'const Observed = (value) => value;' },
    logLevel: 'error',
  });
  return outfile;
}

module.exports = { build, getEsbuild, repoRoot, sourceRoot, outputDir, getEsbuildPath: () => { getEsbuild(); return esbuildPath; } };
if (require.main === module) console.log(build());
