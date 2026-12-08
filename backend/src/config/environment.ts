export function loadConfig(env: NodeJS.ProcessEnv) {
  const port = env.PORT ?? "3000";
  if (!/^\d+$/.test(port) || Number(port) < 1 || Number(port) > 65535) {
    throw new Error("PORT must be an integer between 1 and 65535.");
  }
  const environment = env.NODE_ENV ?? "development";
  if (!["development", "test", "production"].includes(environment)) {
    throw new Error("NODE_ENV must be development, test or production.");
  }
  const host = env.HOST?.trim() ?? "127.0.0.1";
  if (!host) throw new Error("HOST must not be empty.");
  return { host, port: Number(port), environment };
}
