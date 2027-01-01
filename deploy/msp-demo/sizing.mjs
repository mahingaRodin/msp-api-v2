// Run from an isolated operator machine with Docker Compose, Node and Playwright.
// No AWS calls. A new project, new volume and unique credentials on every run.
import { spawnSync } from "node:child_process";
import { randomBytes } from "node:crypto";
import { readFileSync, writeFileSync, mkdirSync, rmSync } from "node:fs";
import { tmpdir } from "node:os";
import { join, dirname } from "node:path";
import { fileURLToPath } from "node:url";
import assert from "node:assert/strict";
const src = dirname(fileURLToPath(import.meta.url));
const hex = (n) => randomBytes(n).toString("hex");
const project = "msp-sizing-" + hex(5);
const dir = join(tmpdir(), project);
const read = (file) =>
  readFileSync(join(src, file), "utf8").replaceAll("\r", "");
function run(bin, args, opts = {}) {
  const r = spawnSync(bin, args, {
    encoding: "utf8",
    windowsHide: true,
    timeout: 600000,
    ...opts,
  });
  if (r.status === 99 && args.includes("/smoke.js")) {
    console.log("k6 threshold missed");
    process.exitCode = 1;
    return r.stdout.trim();
  }
  if (r.status !== 0) {
    if (bin === process.execPath) console.log(r.stdout.trim());
    throw Error(
      bin +
        " " +
        args.at(-1) +
        " failed: " +
        (r.stderr || r.error || r.status).toString().slice(-650),
    );
  }
  return r.stdout.trim();
}
const docker = (...args) => run("docker", args);
const compose = (...args) =>
  docker(
    "compose",
    "-p",
    project,
    "--env-file",
    join(dir, ".env"),
    "-f",
    join(dir, "compose.yaml"),
    ...args,
  );
assert(!process.env.DOCKER_HOST);
assert.match(
  docker("context", "inspect", "--format", "{{.Endpoints.docker.Host}}"),
  /^(unix|npipe):/,
);
assert.equal(docker("info", "--format", "{{.CgroupVersion}}"), "2");
assert.equal(
  docker(
    "ps",
    "-aq",
    "--filter",
    "label=com.docker.compose.project=" + project,
  ),
  "",
);
const limits = {
  api: [832, 0.26],
  db: [256, 0.06],
  web: [192, 0.04],
  redis: [64, 0.02],
  frontend: [32, 0.02],
};
const names = Object.keys(limits);
const put = (file, value) =>
  writeFileSync(join(dir, file), value, { mode: 0o600, flag: "wx" });
const clock = () => Date.now();
const elapsed = (t) => ((clock() - t) / 1000).toFixed(1);
function metrics(phase) {
  for (const name of names) {
    const id = compose("ps", "-q", name);
    const status = docker(
      "inspect",
      "--format",
      "{{.State.Health.Status}} {{.RestartCount}} {{.State.OOMKilled}} {{.HostConfig.Memory}} {{.HostConfig.MemorySwap}} {{.HostConfig.NanoCpus}} {{.HostConfig.CpusetCpus}}",
      id,
    );
    const [mem, cpu] = limits[name];
    const cap = mem * 1048576;
    const stats = docker(
      "exec",
      id,
      "sh",
      "-c",
      "cd /sys/fs/cgroup && cat memory.current memory.peak memory.swap.current && grep -E '^(oom_kill|oom|max) ' memory.events && grep -E '^(usage_usec|nr_periods|nr_throttled) ' cpu.stat",
    ).replaceAll("\n", " ");
    console.log(phase, name, status, stats);
    assert.match(stats, /^\d+ \d+ 0 max \d+ oom 0 oom_kill 0 /);
    const [health, restarts, oom, memory, swap, nano, cpus] = status.split(" ");
    assert.deepEqual(
      [health, restarts, oom, memory, swap, cpus],
      ["healthy", "0", "false", String(cap), String(cap), "0-1"],
    );
    // Compose rounds fractional CPU quotas when converting to nanocpus.
    assert(Math.abs(Number(nano) - cpu * 1e9) < 1000);
  }
}
function nodeTest(file, flag) {
  const t = clock();
  let out;
  try {
    out = run(process.execPath, [join(dir, file), flag]);
  } catch (e) {
    console.log(file, flag, e.message);
    process.exitCode = 1;
    return;
  }
  console.log(
    file,
    flag,
    elapsed(t) + "s",
    out
      .split("\n")
      .filter((l) => /assertions|serialized|Gross|Browser|refresh OK/.test(l))
      .join(" | "),
  );
}
function smoke(label) {
  const out = docker(
    "run",
    "--pull=never",
    "--rm",
    "--network",
    project + "_private",
    "-v",
    join(dir, "smoke.js") + ":/smoke.js:ro",
    "-v",
    join(dir, "manager") + ":/config:ro",
    "grafana/k6:1.2.3",
    "run",
    "-q",
    "/smoke.js",
  );
  console.log(
    label,
    out
      .split("\n")
      .filter((l) =>
        /http_req_duration\.|http_req_failed\.|checks_succeeded|http_reqs\./.test(
          l,
        ),
      )
      .join("\n"),
  );
}
mkdirSync(dir, { mode: 0o700 });
console.log("Project", project);
let started = false;
try {
  const secrets = {
    MSP_DEMO_DB_PASSWORD: hex(24),
    MSP_DEMO_JWT_SECRET: hex(48),
    DEMO_ID: hex(6),
    LOGIN_1: hex(20),
    LOGIN_2: hex(20),
    LOGIN_3: hex(20),
    LOGIN_4: hex(20),
  };
  for (const key of [...Object.keys(secrets), "RELEASE"])
    delete process.env[key];
  put(
    ".env",
    Object.entries(secrets)
      .map(([k, v]) => k + "=" + v)
      .join("\n") + "\n",
  );
  put(
    "manager",
    "DEMO_ID=" + secrets.DEMO_ID + "\nLOGIN_3=" + secrets.LOGIN_3 + "\n",
  );
  put("smoke.js", read("register-smoke.js"));
  for (const f of ["acceptance.mjs", "browser.cjs"])
    put(f, read(f).replaceAll("127.0.0.1:8080", "127.0.0.1:18080"));
  const base = read("compose.yaml")
    .replace(
      "      SPRING_PROFILES_ACTIVE:",
      "      JAVA_TOOL_OPTIONS: -XX:TieredStopAtLevel=1 -XX:+UseSerialGC -XX:ActiveProcessorCount=2\n      SPRING_PROFILES_ACTIVE:",
    )
    .replace("127.0.0.1:8080:80", "127.0.0.1:18080:80")
    .replace("retries: 30", "retries: 100");
  assert(
    base.includes("127.0.0.1:18080:80") && !base.includes("127.0.0.1:8080:80"),
  );
  let service;
  const yaml = base
    .split("\n")
    .map((line) => {
      if (/^  \w+:$/.test(line)) service = line.trim().slice(0, -1);
      if (!line.startsWith("    mem_limit:")) return line;
      const [mem, cpu] = limits[service];
      return (
        "    mem_limit: " +
        mem +
        "m\n    memswap_limit: " +
        mem +
        "m\n    cpuset: '0-1'\n    cpus: " +
        cpu
      );
    })
    .join("\n");
  put("compose.yaml", yaml);
  compose("config", "-q");
  const t = clock();
  started = true;
  compose("up", "-d", "--pull", "never", "--wait", "--wait-timeout", "540");
  console.log("Baseline cold ready", elapsed(t) + "s");
  metrics("cold");
  nodeTest("acceptance.mjs", "--race");
  nodeTest("browser.cjs", "--story");
  nodeTest("browser.cjs", "--return");
  nodeTest("browser.cjs", "--mobile");
  smoke("baseline");
  metrics("baseline");
  for (const name of names) {
    docker("update", "--cpus", "2", compose("ps", "-q", name));
    limits[name][1] = 2;
  }
  smoke("burst");
  metrics("burst");
  const restart = clock();
  compose("restart");
  compose(
    "up",
    "--no-recreate",
    "-d",
    "--pull",
    "never",
    "--wait",
    "--wait-timeout",
    "540",
  );
  console.log("Restart ready", elapsed(restart) + "s");
  nodeTest("acceptance.mjs", "--restart");
  console.log(process.exitCode ? "One or more checks failed" : "PASS");
} finally {
  try {
    if (started) {
      compose("down", "--volumes", "--timeout", "15");
      assert.equal(
        docker(
          "volume",
          "ls",
          "-q",
          "--filter",
          "label=com.docker.compose.project=" + project,
        ),
        "",
      );
      console.log("Removed", project);
    }
  } finally {
    rmSync(dir, { recursive: true, force: true });
  }
}
