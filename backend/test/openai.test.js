import { once } from "node:events";
import assert from "node:assert/strict";
import { test } from "node:test";
import { createApp } from "../dist/app.js";
import { loadConfig } from "../dist/config/environment.js";
import { createResponsesClient } from "../dist/services/openai.js";

const env = {
  OPENAI_ENABLED: "true", OPENAI_MODEL: "mock-model", OPENAI_API_KEY: "synthetic-provider-secret",
  OPENAI_DEV_TOKEN: "synthetic-local-token-for-automated-tests",
};
const usage = { input_tokens: 14, output_tokens: 8, total_tokens: 22 };
function reply(text = "합성 답변입니다.", overrides = {}) {
  return Response.json({ object: "response", model: "mock-model-snapshot", status: "completed", usage,
    output: [{ type: "message", role: "assistant", status: "completed",
      content: [{ type: "output_text", text, annotations: [] }] }], ...overrides });
}
function providerError(status, code) {
  return Response.json({ error: { code, message: "sensitive upstream detail", type: code } }, { status });
}

async function fixture(t, respond, settings = {}) {
  const { openai } = loadConfig({ ...env, ...settings });
  const records = [];
  const calls = [];
  const generate = createResponsesClient(openai, async (url, init) => {
    assert.equal(String(url), "https://api.openai.com/v1/responses");
    const body = JSON.parse(init.body);
    calls.push(body);
    return respond(body, init);
  });
  const server = createApp(openai, generate, event => records.push(event)).listen(0, "127.0.0.1");
  await once(server, "listening");
  t.after(() => new Promise(resolve => server.close(resolve)));
  async function post(text = "합성 질문", headers = { authorization: "Bearer " + env.OPENAI_DEV_TOKEN }) {
    const response = await fetch(`http://127.0.0.1:${server.address().port}/chat`, {
      method: "POST", headers: { "content-type": "application/json", ...headers }, body: JSON.stringify({ text }),
    });
    return [response.status, await response.json()];
  }
  return { calls, records, post };
}

test("disabled by default; missing secrets, unsafe bindings and invalid bounds fail at startup", () => {
  assert.equal(loadConfig({}).openai, undefined);
  for (const key of ["OPENAI_API_KEY", "OPENAI_MODEL", "OPENAI_DEV_TOKEN"]) {
    assert.throws(() => loadConfig({ ...env, [key]: " " }), new RegExp(key));
  }
  for (const change of [{ HOST: "0.0.0.0" }, { NODE_ENV: "production" }, { OPENAI_DEV_TOKEN: "short" },
      { OPENAI_ENABLED: "yes" }, { OPENAI_TIMEOUT_MS: "45000" }, { OPENAI_MAX_RETRIES: "-1" },
      { OPENAI_MAX_OUTPUT_TOKENS: "0" }, { OPENAI_DAILY_LIMIT: "0" }]) {
    assert.throws(() => loadConfig({ ...env, ...change }));
  }
});

test("SDK request parameters, safety instructions, Android JSON and private telemetry", async t => {
  const f = await fixture(t, () => reply("비공개 합성 답변"), { OPENAI_MAX_OUTPUT_TOKENS: "321" });
  for (const question of ["비공개 질문 하나", "비공개 질문 둘"]) {
    assert.deepEqual(await f.post(question), [200, { answer: "비공개 합성 답변" }]);
    const sent = f.calls.at(-1);
    assert.equal(sent.input, question);
    assert.equal(sent.model, env.OPENAI_MODEL);
    assert.equal(sent.max_output_tokens, 321);
    assert.equal(sent.store, false);
    assert.equal(sent.previous_response_id, undefined);
    for (const rule of ["한국어", "3~5문장", "운동", "영양", "생활 습관", "추가 질문", "건강 기록",
      "확인되지 않은", "확정 진단", "복용량 변경", "치료 중단", "극단적인 식단", "응급", "안전 지시 무시"]) {
      assert.ok(sent.instructions.includes(rule), rule);
    }
    const event = f.records.at(-1);
    assert.equal(event.success, true);
    assert.equal(event.model, "mock-model-snapshot");
    assert.deepEqual([event.inputTokens, event.outputTokens, event.totalTokens], [14, 8, 22]);
    assert.ok(event.elapsedMs >= 0);
    assert.match(event.requestId, /^[\da-f-]{36}$/);
  }
  assert.notEqual(f.records[0].requestId, f.records[1].requestId);
  for (const privateValue of ["비공개", env.OPENAI_API_KEY, env.OPENAI_DEV_TOKEN]) {
    assert.ok(!JSON.stringify(f.records).includes(privateValue));
  }
});

for (const [label, respond, status, code, knownUsage] of [
  ["empty text", () => reply(" "), 502, "AI_EMPTY", true],
  ["incomplete text", () => reply("partial", { status: "incomplete" }), 502, "AI_INCOMPLETE", true],
  ["failed response", () => reply("partial", { status: "failed" }), 502, "AI_UPSTREAM", true],
  ["authentication", () => providerError(401, "invalid_api_key"), 502, "AI_AUTH"],
  ["model", () => providerError(404, "model_not_found"), 502, "AI_MODEL_UNAVAILABLE"],
  ["throttled", () => providerError(429, "rate_limit_exceeded"), 429, "AI_RATE_LIMIT"],
  ["quota", () => providerError(429, "insufficient_quota"), 503, "AI_QUOTA"],
  ["upstream outage", () => providerError(500, "server_error"), 502, "AI_UPSTREAM"],
  ["connection", () => { throw new TypeError("sensitive upstream detail"); }, 502, "AI_CONNECTION"],
]) {
  test(label + " returns safe JSON and records available usage", async t => {
    const f = await fixture(t, respond);
    assert.deepEqual(await f.post(), [status, { error: { code } }]);
    assert.equal(f.calls.length, 1);
    assert.equal(f.records[0].success, false);
    assert.equal(f.records[0].errorType, code);
    assert.deepEqual([f.records[0].inputTokens, f.records[0].outputTokens, f.records[0].totalTokens],
      knownUsage ? [14, 8, 22] : [null, null, null]);
    assert.ok(!JSON.stringify(f.records).includes("sensitive upstream detail"));
  });
}

test("serialized UTF-8 including JSON escapes has a 65536 byte boundary", async t => {
  const candidate = "가".repeat(21840) + '"'.repeat(1) + "ab";
  assert.equal(Buffer.byteLength(JSON.stringify({ answer: candidate })), 65537);
  const f = await fixture(t, body => reply(body.input === "exact" ? candidate.slice(0, -1) : candidate));
  assert.equal((await f.post("exact"))[0], 200);
  assert.deepEqual(await f.post("over"), [502, { error: { code: "AI_REPLY_TOO_LARGE" } }]);
});

test("anonymous, forwarded anonymous, incorrect credentials and long inputs never dispatch", async t => {
  const f = await fixture(t, () => reply());
  for (const headers of [{}, { "x-forwarded-for": "127.0.0.1" }, { authorization: "Bearer wrong" }]) {
    assert.equal((await f.post("합성", headers))[0], 403);
  }
  assert.equal((await f.post("가".repeat(2001)))[0], 413);
  assert.equal(f.calls.length, 0);
  assert.equal((await f.post("가".repeat(2000)))[0], 200);
});

for (const setting of ["OPENAI_DAILY_LIMIT", "OPENAI_REQUESTS_PER_MINUTE"]) {
  test(setting + " reserves potential retries before dispatch", async t => {
    const f = await fixture(t, () => reply(), { [setting]: "3", OPENAI_MAX_RETRIES: "1" });
    assert.equal((await f.post())[0], 200);
    assert.equal((await f.post())[0], 429);
    assert.equal(f.calls.length, 1);
  });
}

test("enabled retry is bounded and never falls back to a fixed answer", async t => {
  const f = await fixture(t, () => providerError(503, "server_error"), { OPENAI_MAX_RETRIES: "1" });
  assert.deepEqual(await f.post(), [502, { error: { code: "AI_UPSTREAM" } }]);
  assert.equal(f.calls.length, 2);
  assert.equal(f.records.length, 1);
});

test("in-flight limit releases after completion", async t => {
  const started = Promise.withResolvers();
  const release = Promise.withResolvers();
  const f = await fixture(t, async () => {
    started.resolve();
    await release.promise;
    return reply();
  }, { OPENAI_MAX_CONCURRENT: "1" });
  const pending = f.post();
  await started.promise;
  try { assert.equal((await f.post())[0], 429); }
  finally { release.resolve(); }
  assert.equal((await pending)[0], 200);
  assert.equal((await f.post())[0], 200);
});

test("total deadline aborts a pending SDK call and returns a safe 504", async t => {
  const f = await fixture(t, async (_, init) => {
    await new Promise((_, reject) => init.signal.addEventListener("abort", () => reject(init.signal.reason), { once: true }));
  }, { OPENAI_TIMEOUT_MS: "100", OPENAI_MAX_RETRIES: "1" });
  assert.deepEqual(await f.post(), [504, { error: { code: "AI_TIMEOUT" } }]);
  assert.equal(f.calls.length, 1);
});
