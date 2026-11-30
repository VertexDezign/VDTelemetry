// Safari 27.2 white page: rewrite skiko.mjs so no Skia call into wasm is a JS tail call, and fail the
// build if one survives into the emitted bundle. Why, and when to remove it: app/webpack/skiko-no-tail-call.cjs.
;(function (config) {
    const path = require("path");
    const fs = require("fs");
    const webpack = require("webpack");

    // This file is concatenated into build/wasm/packages/<package>/webpack.config.js, four levels
    // below the VDTerminal root (the same anchor Kotlin's own output.path uses).
    const loaderPath = path.resolve(__dirname, "../../../../app/webpack/skiko-no-tail-call.cjs");
    if (!fs.existsSync(loaderPath)) {
        throw new Error(`skiko-no-tail-call: loader not found at ${loaderPath}`);
    }
    const { findTailCallWrappers } = require(loaderPath);

    config.module.rules.push({ test: /[\\/]skiko\.mjs$/, loader: loaderPath });

    // After minification (ANALYSE runs after Terser's OPTIMIZE_SIZE), so this also catches an
    // optimiser folding the try back into a tail call.
    config.plugins.push({
        apply(compiler) {
            compiler.hooks.thisCompilation.tap("SkikoNoTailCall", (compilation) => {
                compilation.hooks.processAssets.tap(
                    { name: "SkikoNoTailCall", stage: webpack.Compilation.PROCESS_ASSETS_STAGE_ANALYSE },
                    (assets) => {
                        for (const name of Object.keys(assets)) {
                            if (!/\.m?js$/.test(name)) continue;
                            const hits = findTailCallWrappers(assets[name].source().toString());
                            if (hits.length > 0) {
                                compilation.errors.push(
                                    new webpack.WebpackError(
                                        `skiko-no-tail-call: ${hits.length} Skia wrapper(s) in ${name} still ` +
                                            `tail-call into wasm (Safari 27.2 white page), e.g. ${hits[0]}`,
                                    ),
                                );
                            }
                        }
                    },
                );
            });
        },
    });
})(config);
