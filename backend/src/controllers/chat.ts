import type { RequestHandler } from "express";
import { sendError } from "../middlewares/errors.ts";
import { ChatError, type Answer } from "../services/chat.ts";

export function chat(answer: Answer): RequestHandler {
  return async (req, res, next) => {
    if (res.headersSent || res.destroyed) return;
    const body: unknown = req.body;
    if (!body || typeof body !== "object" || !("text" in body) ||
        typeof body.text !== "string" || !body.text.trim()) {
      return sendError(res, 400, "INVALID_REQUEST");
    }
    try {
      const result = await answer(body.text.trim(), res.locals.signal ?? new AbortController().signal);
      if (!res.headersSent && !res.destroyed) res.json({ answer: result });
    } catch (error) {
      if (res.headersSent || res.destroyed) return;
      if (error instanceof ChatError) return sendError(res, error.status, error.message);
      next(error);
    }
  };
}
