import express from "express";
import { chat } from "../controllers/chat.ts";
import { sendError } from "../middlewares/errors.ts";

export const api = express.Router();

api.get("/health", (_req, res) => { res.json({ status: "ok" }); });

api.post("/chat", (req, res, next) => {
  if (!req.is("application/json")) return sendError(res, 415, "UNSUPPORTED_MEDIA_TYPE");
  next();
}, express.json({ limit: "16kb", inflate: false }), chat);
