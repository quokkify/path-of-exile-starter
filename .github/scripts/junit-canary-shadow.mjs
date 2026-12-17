import { execFile } from "node:child_process";
import { createHash, randomUUID } from "node:crypto";
import { mkdtemp, readFile, rm, writeFile } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { promisify } from "node:util";

// quokkify/ci-kit v5.1.0, actions/junit-step-summary/action.yml
const ACTION_DEFAULTS = {
  JUNIT_PATHS: "test-results/**/*.xml",
  WORKING_DIRECTORY: ".",
  TITLE: "Test results",
  FAIL_ON_MISSING: "false",
  MAX_FILES: "200",
  MAX_FILE_BYTES: "10485760",
  MAX_TOTAL_BYTES: "52428800",
  MAX_SCAN_ENTRIES: "100000",
  MAX_DEPTH: "64",
  LEGACY_CWD: "",
  LEGACY_VARIANT: "",
};
const fields = ["files", "tests", "passed", "failures", "errors", "skipped", "duration", "has-failures", "outcome"];
const env = process.env;

function escapeMessage(message) {
  return message.replaceAll("%", "%25").replaceAll("\r", "%0D").replaceAll("\n", "%0A");
}

function unavailable(reason) {
  return [`::warning title=JUnit canary unavailable::${escapeMessage(reason)}`];
}

function compare(action, canary) {
  const differences = [];
  for (const field of fields) {
    // A composite Action can expose a missing step output as an empty string.
    const expected = action[field] || "<none>";
    const actual = canary[field] || "<none>";
    if (expected !== actual) {
      const message = `${field} action=${expected} canary=${actual}`;
      differences.push(`::warning title=JUnit canary shadow::${escapeMessage(message)}`);
    }
  }
  return differences.length ? differences : ["::notice title=JUnit canary shadow::match"];
}

async function execute(dir, bytes, timeout, action, logs) {
  const script = join(dir, "canary.mjs");
  const output = join(dir, "output");
  const summary = join(dir, "summary");
  await writeFile(script, bytes);
  await writeFile(output, "");
  await writeFile(summary, "");

  const inputs = {};
  for (const [key, fallback] of Object.entries(ACTION_DEFAULTS)) inputs[key] = env[key] ?? fallback;
  let outcome = "success";
  try {
    const result = await promisify(execFile)(process.execPath, [script, "junit", "summary", "--format", "github"], {
      cwd: env.GITHUB_WORKSPACE,
      env: {
        ...inputs,
        PATH: env.PATH,
        GITHUB_WORKSPACE: env.GITHUB_WORKSPACE,
        GITHUB_OUTPUT: output,
        GITHUB_STEP_SUMMARY: summary,
      },
      timeout,
      killSignal: "SIGKILL",
      maxBuffer: 8 * 1024 * 1024,
    });
    logs.push(result.stdout, result.stderr);
  } catch (error) {
    logs.push(error.stdout, error.stderr);
    if (error.killed && error.signal === "SIGKILL") return unavailable(`canary timed out after ${timeout} ms`);
    if (typeof error.code !== "number" && !error.signal) throw error;
    outcome = "failure";
  }

  const values = Object.create(null);
  for (const line of (await readFile(output, "utf8")).split(/\r?\n/)) {
    const separator = line.indexOf("=");
    if (separator > 0) values[line.slice(0, separator)] = line.slice(separator + 1);
  }
  values.outcome = outcome;
  return compare(action, values);
}

async function shadow(logs) {
  const outcome = env.ACTION_OUTCOME;
  if (outcome !== "success" && outcome !== "failure") return unavailable(`action step ${outcome}`);
  const action = JSON.parse(env.ACTION_OUTPUTS);
  if (!action || typeof action !== "object" || Array.isArray(action)) throw new Error("invalid ACTION_OUTPUTS");
  action.outcome = outcome;
  const version = env.JUNIT_CANARY_VERSION;
  if (!version || !env.JUNIT_CANARY_SHA256 || !env.GITHUB_WORKSPACE) {
    throw new Error("missing canary version, digest or workspace");
  }
  const base = env.JUNIT_CANARY_BASE_URL ?? "https://github.com/quokkify/ci-kit/releases/download";
  const timeout = Number(env.JUNIT_CANARY_TIMEOUT_MS ?? 45000);
  if (!Number.isSafeInteger(timeout) || timeout <= 0 || timeout > 2147483647) throw new Error("invalid timeout");

  let bytes;
  try {
    const url = `${base}/junit-canary-v${version}/ci-kit-junit-${version}.mjs`;
    const response = await fetch(url, { signal: AbortSignal.timeout(timeout) });
    if (!response.ok) {
      await response.body?.cancel();
      return unavailable(`download failed (HTTP ${response.status})`);
    }
    bytes = new Uint8Array(await response.arrayBuffer());
  } catch (error) {
    const code = error.cause?.code;
    return unavailable(`download failed (${error.message}${code ? ": " + code : ""})`);
  }
  if (createHash("sha256").update(bytes).digest("hex") !== env.JUNIT_CANARY_SHA256) {
    return unavailable("digest mismatch");
  }

  const dir = await mkdtemp(join(tmpdir(), "junit-canary-"));
  try {
    return await execute(dir, bytes, timeout, action, logs);
  } finally {
    await rm(dir, { recursive: true, force: true });
  }
}

const logs = [];
const verdict = await shadow(logs).catch(error => unavailable(`shadow error: ${error.message}`));
for (const annotation of verdict) console.log(annotation);
if (logs.some(Boolean)) {
  const token = randomUUID();
  console.log(`::stop-commands::${token}`);
  for (const text of logs) {
    if (text) process.stdout.write(text.endsWith("\n") ? text : text + "\n");
  }
  console.log(`::${token}::`);
}
