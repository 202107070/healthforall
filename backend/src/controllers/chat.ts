import type { Request, Response } from "express";
import { sendError } from "../middlewares/errors.ts";
import { getTestAnswer } from "../services/chat.ts";

export function chat(req: Request, res: Response) {
  const body: unknown = req.body;
  if (!body || typeof body !== "object" || !("text" in body) ||
      typeof body.text !== "string" || !body.text.trim()) {
    return sendError(res, 400, "INVALID_REQUEST");
  }
  res.json({ answer: getTestAnswer() });
}
