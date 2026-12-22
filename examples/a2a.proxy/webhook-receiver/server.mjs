// Minimal webhook receiver. Records every POST to /hooks/{name} and lists them on GET /requests, so the example can
// show what a registered push notification config delivered.
//
//   POST   /hooks/{name}  records the path, the x-a2a-notification-token and authorization headers and the body
//   GET    /requests      lists the recorded deliveries, one per line
//   DELETE /requests      clears the recorded deliveries

import { createServer } from "node:http";

const PORT = Number(process.env.PORT ?? 8080);

const requests = [];

createServer((req, res) =>
{
    let body = "";
    req.on("data", chunk => body += chunk);
    req.on("end", () =>
    {
        const path = new URL(req.url, "http://receiver").pathname;

        if (req.method === "POST" && path.startsWith("/hooks/"))
        {
            const token = req.headers["x-a2a-notification-token"] ?? "-";
            const authorization = req.headers.authorization ?? "-";
            requests.push(`${path} token=${token} authorization=${authorization} ${body}`);
            res.writeHead(200);
            res.end();
        }
        else if (req.method === "GET" && path === "/requests")
        {
            res.writeHead(200, { "content-type": "text/plain" });
            res.end(requests.map(line => `${line}\n`).join(""));
        }
        else if (req.method === "DELETE" && path === "/requests")
        {
            requests.length = 0;
            res.writeHead(204);
            res.end();
        }
        else
        {
            res.writeHead(404);
            res.end();
        }
    });
}).listen(PORT, () => console.log(`webhook receiver listening on ${PORT}`));
