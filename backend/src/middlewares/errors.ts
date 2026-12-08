import type { ErrorRequestHandler, Response } from "express";

export function sendError(res: Response, status: number, code: string) {
  res.status(status).json({ error: { code } });
}

export const handleError: ErrorRequestHandler = (err, _req, res, next) => {
  if (res.headersSent) {
    next(err);
    return;
  }
  switch (err.status) {
    case 400: return sendError(res, 400, "INVALID_REQUEST");
    case 413: return sendError(res, 413, "PAYLOAD_TOO_LARGE");
    case 415: return sendError(res, 415, "UNSUPPORTED_MEDIA_TYPE");
    default: return sendError(res, 500, "INTERNAL_ERROR");
  }
};
