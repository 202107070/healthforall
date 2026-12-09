export interface OpenAIConfig {
  apiKey: string;
  model: string;
  developmentToken: string;
  timeoutMs: number;
  maxOutputTokens: number;
  maxRetries: number;
  perMinute: number;
  concurrent: number;
  daily: number;
}

function integer(env: NodeJS.ProcessEnv, name: string, fallback: number, min: number, max: number) {
  const raw = env[name] ?? String(fallback);
  const n = Number(raw);
  if (!/^\d+$/.test(raw) || !Number.isSafeInteger(n) || n < min || n > max) {
    throw new Error(`${name} must be an integer between ${min} and ${max}.`);
  }
  return n;
}

function required(env: NodeJS.ProcessEnv, name: string) {
  const value = env[name]?.trim();
  if (!value) throw new Error(`${name} is required with OPENAI_ENABLED=true.`);
  return value;
}

export function loadConfig(env: NodeJS.ProcessEnv) {
  const port = integer(env, "PORT", 3000, 1, 65535);
  const environment = env.NODE_ENV ?? "development";
  if (!["development", "test", "production"].includes(environment)) {
    throw new Error("NODE_ENV must be development, test or production.");
  }
  const host = env.HOST?.trim() ?? "127.0.0.1";
  if (!host) throw new Error("HOST must not be empty.");
  const enabled = env.OPENAI_ENABLED ?? "false";
  if (!["true", "false"].includes(enabled)) throw new Error("OPENAI_ENABLED must be true or false.");
  const server: { host: string; port: number; environment: string; openai?: OpenAIConfig } = { host, port, environment };
  if (enabled === "false") return server;
  if (environment !== "development" || !["127.0.0.1", "::1"].includes(host)) {
    throw new Error("Paid mode requires NODE_ENV=development and a loopback HOST.");
  }
  const apiKey = required(env, "OPENAI_API_KEY");
  const model = required(env, "OPENAI_MODEL");
  const developmentToken = required(env, "OPENAI_DEV_TOKEN");
  if (developmentToken.length < 32 || apiKey === developmentToken) {
    throw new Error("OPENAI_DEV_TOKEN requires a separate secret of at least 32 characters.");
  }
  server.openai = {
    apiKey, model, developmentToken,
    timeoutMs: integer(env, "OPENAI_TIMEOUT_MS", 30000, 1, 40000),
    maxOutputTokens: integer(env, "OPENAI_MAX_OUTPUT_TOKENS", 512, 16, 4096),
    maxRetries: integer(env, "OPENAI_MAX_RETRIES", 0, 0, 2),
    perMinute: integer(env, "OPENAI_REQUESTS_PER_MINUTE", 6, 1, 1000),
    concurrent: integer(env, "OPENAI_MAX_CONCURRENT", 2, 1, 32),
    daily: integer(env, "OPENAI_DAILY_LIMIT", 50, 1, 10000),
  };
  return server;
}
