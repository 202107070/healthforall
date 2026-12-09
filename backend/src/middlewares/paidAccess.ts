import { createHash, timingSafeEqual } from "node:crypto";
import type { RequestHandler } from "express";
import type { OpenAIConfig } from "../config/environment.ts";
import { sendError } from "./errors.ts";

const digest = (value: string) => createHash("sha256").update(value).digest();

export function paidAccess(config: OpenAIConfig): RequestHandler {
  const expected = digest(config.developmentToken);
  return (req, res, next) => {
    const peer = req.socket.remoteAddress;
    const authorization = req.get("authorization") ?? "";
    if (!["127.0.0.1", "::1", "::ffff:127.0.0.1"].includes(peer ?? "") ||
        !authorization.startsWith("Bearer ") ||
        !timingSafeEqual(expected, digest(authorization.slice(7)))) {
      return sendError(res, 403, "DEVELOPMENT_ACCESS_REQUIRED");
    }
    const abort = new AbortController();
    const timer = setTimeout(() => {
      abort.abort();
      if (!res.headersSent) sendError(res, 504, "AI_TIMEOUT");
    }, config.timeoutMs);
    res.once("close", () => {
      clearTimeout(timer);
      abort.abort();
    });
    res.locals.signal = abort.signal;
    next();
  };
}
