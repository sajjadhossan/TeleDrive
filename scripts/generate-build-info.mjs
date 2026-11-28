import { mkdir, writeFile } from "node:fs/promises";

const phase = process.env.BUILD_PHASE ?? "P0";
const commit = process.env.GITHUB_SHA ?? "local";
const generatedAt = new Date().toISOString();

await mkdir(new URL("../public/", import.meta.url), { recursive: true });
await writeFile(
  new URL("../public/build-info.json", import.meta.url),
  JSON.stringify({ commit, phase, generatedAt }, null, 2) + "\n",
);

console.log(`build-info: ${phase} @ ${commit.slice(0, 7)}`);
