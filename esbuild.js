import esbuild from "esbuild";
import fs from "node:fs/promises";
import path from "node:path";
import JSZip from "jszip";

await esbuild.build({
  entryPoints: ["src/index.ts"],
  outfile: "dist/bundle.js",
  format: "cjs",
  bundle: true,
  minify: true,
  platform: "browser",
  target: "es2021"
});
await fs.mkdir("build", { recursive: true });
const zip = new JSZip();
zip.file("plugin.json", await fs.readFile("plugin.json"));
zip.file("plugin.js", await fs.readFile("dist/bundle.js"));
try { zip.file("logo.png", await fs.readFile("assets/logo.png")); } catch {}
await fs.writeFile(path.join("build", "KHInsider.smplug"), await zip.generateAsync({ type: "nodebuffer" }));
