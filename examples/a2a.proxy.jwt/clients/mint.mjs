import { readFileSync } from "node:fs";

import { SignJWT, importPKCS8 } from "jose";

const scope = process.argv[2] ?? "";
const subject = process.argv[3];
const key = await importPKCS8(readFileSync(process.env.PRIVATE_KEY ?? "/private.pem", "utf8"), "RS256");

const claims = { ...(scope && { scope }), ...(subject && { sub: subject }) };

const token = await new SignJWT(claims)
    .setProtectedHeader({ alg: "RS256", kid: "example" })
    .setIssuer("https://auth.example.com")
    .setAudience("https://api.example.com")
    .setExpirationTime(process.env.EXPIRATION ?? "1d")
    .sign(key);

console.log(token);
