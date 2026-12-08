import { before, after, test } from "node:test";
import assert from "node:assert/strict";
import { once } from "node:events";
import { createApp } from "../dist/app.js";
import { loadConfig } from "../dist/config/environment.js";

let server;
let url;
before(async () => {
  server = createApp().listen(0, "127.0.0.1");
  await once(server, "listening");
  url = `http://127.0.0.1:${server.address().port}`;
});

after(async () => {
  if (server?.listening) {
    await new Promise((resolve, reject) => server.close(err => err ? reject(err) : resolve()));
  }
});

function post(body, type = "application/json; charset=utf-8") {
  return fetch(url + "/chat", { method: "POST", headers: { "Content-Type": type }, body });
}

test("health reports liveness", async () => {
  const res = await fetch(url + "/health");
  assert.equal(res.status, 200);
  assert.deepEqual(await res.json(), { status: "ok" });
});

test("Android UTF-8 request receives a Korean answer within the Android byte limit", async () => {
  const res = await post(JSON.stringify({ text: "  연결 확인  " }));
  assert.equal(res.status, 200);
  assert.match(res.headers.get("content-type"), /application\/json/);
  const raw = await res.text();
  assert.ok(Buffer.byteLength(raw) <= 65536);
  assert.deepEqual(JSON.parse(raw), { answer: "안녕하세요. 건강 비서 서버에 연결되었습니다." });
});

for (const [label, body] of [
  ["missing text", "{}"], ["number", '{"text":1}'], ["null", "null"],
  ["array", "[]"], ["whitespace", '{"text":"   "}'], ["empty body", ""],
  ["malformed JSON", '{"text":"synthetic-private-marker"']
]) {
  test(label + " returns a generic 400", async () => {
    const res = await post(body);
    assert.equal(res.status, 400);
    assert.deepEqual(await res.json(), { error: { code: "INVALID_REQUEST" } });
  });
}

test("rejects non-JSON media", async () => {
  const res = await post('{"text":"test"}', "text/plain");
  assert.equal(res.status, 415);
  assert.deepEqual(await res.json(), { error: { code: "UNSUPPORTED_MEDIA_TYPE" } });
});

function requestOfSize(bytes) {
  const json = JSON.stringify({ text: "가" });
  return json.padEnd(json.length + bytes - Buffer.byteLength(json));
}

test("accepts exactly 16 KiB of UTF-8 JSON", async () => {
  const res = await post(requestOfSize(16384));
  assert.equal(res.status, 200);
  assert.ok((await res.json()).answer);
});

test("rejects the first byte over 16 KiB", async () => {
  const res = await post(requestOfSize(16385));
  assert.equal(res.status, 413);
  assert.deepEqual(await res.json(), { error: { code: "PAYLOAD_TOO_LARGE" } });
});

test("unknown path uses JSON errors", async () => {
  const res = await fetch(url + "/missing");
  assert.equal(res.status, 404);
  assert.deepEqual(await res.json(), { error: { code: "NOT_FOUND" } });
});

test("configuration defaults and deployment overrides", () => {
  assert.deepEqual(loadConfig({}), { host: "127.0.0.1", port: 3000, environment: "development" });
  assert.deepEqual(loadConfig({ HOST: "localhost", PORT: "8080", NODE_ENV: "production" }),
    { host: "localhost", port: 8080, environment: "production" });
});

test("invalid environment settings fail at startup", () => {
  for (const port of ["", "0", "1.5", "65536"]) assert.throws(() => loadConfig({ PORT: port }));
  assert.throws(() => loadConfig({ NODE_ENV: "typo" }));
  assert.throws(() => loadConfig({ HOST: " " }));
});
