// Webpack loader for skiko.mjs: keeps every Skia wrapper's call into wasm out of tail position.
//
// Safari 27.2 (macOS and iOS) miscompiles a strict-mode JS *tail call* into a wasm export that takes
// an f32/f64: once the caller is JIT-optimised, an integer argument such as 0 or 1 arrives as NaN
// (WebKit bug 329421, Compose CMP-10986). skiko.mjs exposes each of its ~1000 exports through exactly
// that shape -
//
//     export let X = (...a) => (X = loadedWasm._["X"])(...a)
//
// - and the wasm module captured those wrappers as its imports, so every Skia call goes through one.
// Compose then measures and draws with NaN sizes: no exception, the page simply stays white. The
// server still sees the app's requests, because everything up to the first frame works.
//
// The fix landed on WebKit main on 2026-11-03 but is not in Safari 27.2.x. A `return` inside a `try`
// block is never a tail call, and Terser leaves the try alone, so the minified bundle keeps it too:
//
//     export let X = (...a) => { try { return (X = loadedWasm._["X"])(...a) } catch (e) { throw e } }
//
// Delete this loader (and webpack.config.d/skiko-no-tail-call.js) once Safari users carry the fix.

// The arrow's concise body *is* the tail call. Matches the source form above and the minified one,
// `(...e)=>(y=m._.X)(...e)`, which the build-time check in the webpack config looks for in the output.
const WRAPPER =
    /\(\s*\.\.\.([\w$]+)\s*\)\s*=>\s*\(\s*([\w$]+)\s*=\s*([\w$]+)\s*\._\s*(\.\s*[\w$]+|\[\s*"[\w$]+"\s*\])\s*\)\s*\(\s*\.\.\.\1\s*\)/g;

function rewriteTailCallWrappers(source) {
    let count = 0;
    const code = source.replace(WRAPPER, (_match, rest, binding, holder, member) => {
        count++;
        return (
            `(...${rest}) => { try { return (${binding} = ${holder}._${member})(...${rest}) } ` +
            `catch (skikoTailCallError) { throw skikoTailCallError } }`
        );
    });
    return { code, count };
}

function findTailCallWrappers(code) {
    return code.match(WRAPPER) || [];
}

module.exports = function skikoNoTailCallLoader(source) {
    const { code, count } = rewriteTailCallWrappers(source);
    // No wrapper at all means a Skiko update changed their shape: fail rather than silently ship the
    // white page again. Re-check the generated skiko.mjs and adapt WRAPPER (or drop the loader).
    if (count === 0) {
        throw new Error(
            `skiko-no-tail-call: no Skia wrapper matched in ${this.resourcePath}; ` +
                "the skiko.mjs wrapper shape changed, see app/webpack/skiko-no-tail-call.cjs",
        );
    }
    return code;
};
module.exports.rewriteTailCallWrappers = rewriteTailCallWrappers;
module.exports.findTailCallWrappers = findTailCallWrappers;
