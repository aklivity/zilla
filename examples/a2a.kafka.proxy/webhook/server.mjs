// Minimal webhook receiver (no dependencies). Records every POST it receives, so a push
// notification delivered by Zilla can be inspected afterwards.
//
//   GET  /received   lists the recorded deliveries
//   POST any other path records the delivery and answers 200

import { createServer } from "node:http";

const PORT = Number(process.env.PORT ?? 8080);

const received = [];

createServer((req, res) =>
{
    const path = new URL(req.url, "http://webhook").pathname;

    if (path === "/received" && req.method === "GET")
    {
        res.writeHead(200, { "content-type": "application/json" });
        res.end(JSON.stringify(received));
    }
    else if (req.method === "POST")
    {
        let body = "";
        req.on("data", chunk => body += chunk);
        req.on("end", () =>
        {
            received.push({ path, token: req.headers["x-a2a-notification-token"] ?? null, body: JSON.parse(body) });
            console.log(`received ${path} ${body}`);
            res.writeHead(200);
            res.end();
        });
    }
    else
    {
        res.writeHead(404);
        res.end();
    }
}).listen(PORT, () => console.log(`webhook listening on ${PORT}`));
