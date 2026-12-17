import assert from "node:assert/strict";
import { execFile } from "node:child_process";
import { createHash } from "node:crypto";
import { mkdtemp, readFile, rm, writeFile } from "node:fs/promises";
import { createServer } from "node:http";
import { tmpdir } from "node:os";
import { join } from "node:path";
import test from "node:test";
import { setTimeout as delay } from "node:timers/promises";
import { fileURLToPath } from "node:url";
import { promisify } from "node:util";

const script = fileURLToPath(new URL("./junit-canary-shadow.mjs", import.meta.url));
const match = "::notice title=JUnit canary shadow::match";
const warning = "::warning title=JUnit canary shadow::";
const unavailable = "::warning title=JUnit canary unavailable::";
const outputs = {
  files: "1", tests: "3", passed: "2", failures: "1",
  errors: "0", skipped: "0", duration: "1.25", "has-failures": "true",
};

function report(values = outputs) {
  const lines = Object.entries(values).map(([key, value]) => `${key}=${value}`).join("\n");
  return `writeFileSync(process.env.GITHUB_OUTPUT, ${JSON.stringify(lines)});`;
}

async function fixture(t, code = report(), status = 200) {
  const workspace = await mkdtemp(join(tmpdir(), "junit-shadow-test-"));
  const file = name => join(workspace, name);
  t.after(() => rm(workspace, { recursive: true, force: true }));
  const source = `import { writeFileSync } from "node:fs";\n${code}`;
  const server = createServer((req, res) => {
    res.writeHead(req.url === "/junit-canary-v0.1.0/ci-kit-junit-0.1.0.mjs" ? status : 400);
    res.end(source);
  });
  await new Promise((resolve, reject) => {
    server.once("error", reject);
    server.listen(0, "127.0.0.1", resolve);
  });
  t.after(() => server.close());
  const env = {
    PATH: process.env.PATH,
    GITHUB_WORKSPACE: workspace,
    GITHUB_OUTPUT: file("output"),
    GITHUB_STEP_SUMMARY: file("summary"),
    JUNIT_CANARY_BASE_URL: `http://127.0.0.1:${server.address().port}`,
    JUNIT_CANARY_VERSION: "0.1.0",
    JUNIT_CANARY_SHA256: createHash("sha256").update(source).digest("hex"),
    ACTION_OUTCOME: "success",
    ACTION_OUTPUTS: JSON.stringify(outputs),
  };
  async function run(overrides = {}) {
    const { stdout, stderr } = await promisify(execFile)(process.execPath, [script], {
      env: { ...env, ...overrides }, timeout: 10000,
    });
    assert.equal(stderr, "");
    return stdout.trimEnd().split("\n");
  }
  return { run, file, env };
}

test("match when outputs and success agree", async t => {
  const { run } = await fixture(t);
  assert.deepEqual(await run(), [match]);
  assert.match((await run({ ACTION_OUTPUTS: "{" }))[0], /^::warning title=JUnit canary unavailable::shadow error: /);
});

test("reports each differing field", async t => {
  const { run } = await fixture(t, report({ ...outputs, tests: "4", passed: "3" }));
  assert.deepEqual(await run(), [
    warning + "tests action=3 canary=4",
    warning + "passed action=2 canary=3",
  ]);
  const changed = { ...outputs, tests: "4", passed: "3", duration: "a%\r\nb" };
  delete changed.files;
  assert.deepEqual(await run({ ACTION_OUTPUTS: JSON.stringify(changed) }), [
    warning + "files action=<none> canary=1",
    warning + "duration action=a%25%0D%0Ab canary=1.25",
  ]);
});

test("compares outcome as success against non-success", async t => {
  const failed = await fixture(t, report() + "process.exitCode = 2;");
  const passed = await fixture(t);
  assert.deepEqual(await failed.run({ ACTION_OUTCOME: "failure" }), [match]);
  assert.deepEqual(await passed.run({ ACTION_OUTCOME: "failure" }), [
    warning + "outcome action=failure canary=success",
  ]);
});

test("a canary terminated by a signal counts as a failure", async t => {
  const { run } = await fixture(t, report() + 'process.kill(process.pid, "SIGTERM");');
  assert.deepEqual(await run(), [warning + "outcome action=success canary=failure"]);
});

test("empty composite outputs match a failed canary with no outputs", async t => {
  const { run } = await fixture(t, "process.exitCode = 2;");
  const empty = Object.fromEntries(Object.keys(outputs).map(key => [key, ""]));
  assert.deepEqual(await run({ ACTION_OUTCOME: "failure", ACTION_OUTPUTS: JSON.stringify(empty) }), [match]);
});

test("empty outputs on both sides match", async t => {
  const { run } = await fixture(t, "process.exitCode = 2;");
  assert.deepEqual(await run({ ACTION_OUTCOME: "failure", ACTION_OUTPUTS: "{}" }), [match]);
});

test("cancelled action step is unavailable", async t => {
  const { run } = await fixture(t);
  assert.deepEqual(await run({ ACTION_OUTCOME: "cancelled" }), [unavailable + "action step cancelled"]);
});

test("download failure is unavailable", async t => {
  const { run } = await fixture(t, report(), 404);
  assert.deepEqual(await run(), [unavailable + "download failed (HTTP 404)"]);
});

test("digest mismatch is unavailable and never runs the file", async t => {
  const { run, file } = await fixture(t, 'writeFileSync(process.env.GITHUB_WORKSPACE + "/marker", "ran");');
  assert.deepEqual(await run({ JUNIT_CANARY_SHA256: "0".repeat(64) }), [unavailable + "digest mismatch"]);
  await assert.rejects(readFile(file("marker")), { code: "ENOENT" });
});

test("canary timeout is unavailable", async t => {
  const { run, file } = await fixture(t, 'setTimeout(() => writeFileSync("marker", "ran"), 2000);');
  assert.deepEqual(await run({ JUNIT_CANARY_TIMEOUT_MS: "300" }), [unavailable + "canary timed out after 300 ms"]);
  await delay(2100);
  await assert.rejects(readFile(file("marker")), { code: "ENOENT" });
});

test("job outputs and summary stay untouched", async t => {
  const { run, env } = await fixture(t, report() + 'writeFileSync(process.env.GITHUB_STEP_SUMMARY, "new");');
  const files = [env.GITHUB_OUTPUT, env.GITHUB_STEP_SUMMARY];
  for (const file of files) await writeFile(file, "previous");
  assert.deepEqual(await run(), [match]);
  for (const file of files) assert.equal(await readFile(file, "utf8"), "previous");
});

test("canary output cannot issue workflow commands", async t => {
  const { run } = await fixture(t, report() + 'console.log("::error::boom"); console.error("::warning::oops");');
  const lines = await run();
  assert.equal(lines[0], match);
  const token = /^::stop-commands::([a-f0-9-]+)$/.exec(lines[1])?.[1];
  assert.ok(token);
  assert.deepEqual(lines.slice(2), ["::error::boom", "::warning::oops", `::${token}::`]);
  assert.notEqual((await run())[1], lines[1]);
});

test("passes Action inputs and defaults to the canary", async t => {
  const { run, env, file } = await fixture(t, report() + `
    writeFileSync("invocation.json", JSON.stringify({ args: process.argv.slice(2), env: process.env }));
  `);
  const inputs = { JUNIT_PATHS: "results/*.xml", TITLE: "Unit tests" };
  const privateEnv = { GITHUB_TOKEN: "test-only", GITHUB_ENV: file("env"), NODE_OPTIONS: "--no-warnings" };
  assert.deepEqual(await run({ ...inputs, ...privateEnv }), [match]);
  const invocation = JSON.parse(await readFile(file("invocation.json"), "utf8"));
  assert.deepEqual(invocation.args, ["junit", "summary", "--format", "github"]);
  for (const key of Object.keys(privateEnv)) assert.equal(Object.hasOwn(invocation.env, key), false, key);
  const { GITHUB_OUTPUT, GITHUB_STEP_SUMMARY, ...rest } = invocation.env;
  assert.ok(GITHUB_OUTPUT && GITHUB_STEP_SUMMARY);
  assert.notEqual(GITHUB_OUTPUT, env.GITHUB_OUTPUT);
  assert.notEqual(GITHUB_STEP_SUMMARY, env.GITHUB_STEP_SUMMARY);
  // On macOS even a Node process started with env: {} has this CoreFoundation key.
  if (process.platform === "darwin") delete rest.__CF_USER_TEXT_ENCODING;
  assert.deepEqual(rest, {
    PATH: env.PATH, GITHUB_WORKSPACE: env.GITHUB_WORKSPACE, ...inputs,
    WORKING_DIRECTORY: ".", FAIL_ON_MISSING: "false", MAX_FILES: "200",
    MAX_FILE_BYTES: "10485760", MAX_TOTAL_BYTES: "52428800", MAX_SCAN_ENTRIES: "100000",
    MAX_DEPTH: "64", LEGACY_CWD: "", LEGACY_VARIANT: "",
  });
});
