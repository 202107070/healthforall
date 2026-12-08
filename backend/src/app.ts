import express from "express";
import { handleError, sendError } from "./middlewares/errors.ts";
import { api } from "./routes/api.ts";

export function createApp() {
  const app = express();
  app.disable("x-powered-by");
  app.use(api);
  app.use((_req, res) => sendError(res, 404, "NOT_FOUND"));
  app.use(handleError);
  return app;
}
