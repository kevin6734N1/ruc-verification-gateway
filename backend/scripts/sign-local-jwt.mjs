#!/usr/bin/env node

import { createHmac } from "node:crypto";
import process from "node:process";
import { parseArgs } from "node:util";

const { values } = parseArgs({
  options: {
    sub: { type: "string" },
    roles: { type: "string" },
    "expires-in": { type: "string", default: "3600" }
  },
  allowPositionals: false
});

function fail(message) {
  console.error(message);
  process.exit(2);
}

const secret = process.env.JWT_LOCAL_SECRET;
if (secret === undefined || Buffer.byteLength(secret, "utf8") < 32) {
  fail("JWT_LOCAL_SECRET must contain at least 32 bytes");
}
if (typeof values.sub !== "string" || values.sub.trim().length === 0 || values.sub.length > 128) {
  fail("sub must be non-empty and contain at most 128 characters");
}
if (typeof values.roles !== "string") {
  fail("roles must be a comma-separated claim");
}

const expiresIn = Number(values["expires-in"]);
if (!Number.isInteger(expiresIn) || expiresIn <= 0) {
  fail("expires-in must be a positive integer");
}

const roles = values.roles.split(",").map((role) => role.trim()).filter(Boolean);
const encode = (value) => Buffer.from(JSON.stringify(value), "utf8").toString("base64url");
const now = Math.floor(Date.now() / 1000);
const header = encode({ alg: "HS256", typ: "JWT" });
const payload = encode({ sub: values.sub, roles, iat: now, exp: now + expiresIn });
const unsignedToken = `${header}.${payload}`;
const signature = createHmac("sha256", Buffer.from(secret, "utf8"))
  .update(unsignedToken, "utf8")
  .digest("base64url");

process.stdout.write(`${unsignedToken}.${signature}\n`);
