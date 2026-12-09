import { createApp } from "./app.ts";
import { loadConfig } from "./config/environment.ts";

const { host, port, environment, openai } = loadConfig(process.env);
createApp(openai).listen(port, host, (error?: Error) => {
  if (error) {
    console.error("Server could not start:", error.message);
    process.exitCode = 1;
    return;
  }
  console.info(`Health assistant listening on ${host}:${port} (${environment})`);
});
