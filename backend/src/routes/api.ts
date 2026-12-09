import express from "express";
import type { OpenAIConfig } from "../config/environment.ts";
import { chat } from "../controllers/chat.ts";
import { sendError } from "../middlewares/errors.ts";
import { paidAccess } from "../middlewares/paidAccess.ts";
import type { Answer } from "../services/chat.ts";

export function createApi(answer: Answer, config?: OpenAIConfig) {
  const api = express.Router();
  api.get("/health", (_req, res) => { res.json({ status: "ok" }); });
  if (config) api.post("/chat", paidAccess(config));
  api.post("/chat", (req, res, next) => {
    if (!req.is("application/json")) return sendError(res, 415, "UNSUPPORTED_MEDIA_TYPE");
    next();
  }, express.json({ limit: "16kb", inflate: false }), chat(answer));
  return api;
}
