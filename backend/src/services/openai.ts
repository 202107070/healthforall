import OpenAI from "openai";
import type { OpenAIConfig } from "../config/environment.ts";

export function createResponsesClient(config: OpenAIConfig, transport?: typeof fetch) {
  const client = new OpenAI({
    apiKey: config.apiKey,
    baseURL: "https://api.openai.com/v1",
    timeout: config.timeoutMs,
    maxRetries: config.maxRetries,
    logLevel: "off",
    fetch: transport,
    fetchOptions: { redirect: "error" },
  });
  return (input: OpenAI.Responses.ResponseCreateParamsNonStreaming, signal: AbortSignal) =>
    client.responses.create(input, { signal });
}

export type GenerateResponse = ReturnType<typeof createResponsesClient>;
