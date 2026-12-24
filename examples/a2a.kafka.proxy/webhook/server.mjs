// Minimal webhook receiver (no dependencies). Records every push notification POSTed to /hook.
//
// GET /received lists one line per notification: the notification token header, the authorization
// header and the body, so the example can show what Zilla delivers.

import { createServer } from "node:http";

const PORT = Number(process.env.PORT ?? 8080);

const received = [];

createServer((req, res) =>
{
    let body = "";
    req.on("data", chunk => body += chunk);
    req.on("end", () =>
    {
        const path = new URL(req.url, "http://webhook").pathname;

        if (req.method === "POST" && path === "/hook")
        {
            const token = req.headers["x-a2a-notification-token"] ?? "-";
            const authorization = req.headers.authorization ?? "-";
            received.push(`${token} ${authorization} ${body}`);
            res.writeHead(200);
            res.end();
        }
        else if (req.method === "GET" && path === "/received")
        {
            res.writeHead(200, { "content-type": "text/plain" });
            res.end(received.map(line => `${line}\n`).join(""));
        }
        else
        {
            res.writeHead(404);
            res.end();
        }
    });
}).listen(PORT, () => console.log(`webhook listening on ${PORT}`));
