import express from "express";
import type { OpenAIConfig } from "./config/environment.ts";
import { handleError, sendError } from "./middlewares/errors.ts";
import { createApi } from "./routes/api.ts";
import { createAIAnswer, fixedAnswer } from "./services/chat.ts";
import type { GenerateResponse } from "./services/openai.ts";

export function createApp(config?: OpenAIConfig, generate?: GenerateResponse, log?: (event: object) => void) {
  const app = express();
  app.disable("x-powered-by");
  const answer = config ? createAIAnswer(config, generate, log) : fixedAnswer;
  app.use(createApi(answer, config));
  app.use((_req, res) => sendError(res, 404, "NOT_FOUND"));
  app.use(handleError);
  return app;
}
