// Minimal mock Petstore REST API, dependency free. The OpenAPI 3.1 description that
// describes it is inlined in etc/zilla.yaml, where a2a-openapi derives the agent from it.

import { createServer } from "node:http";

const PORT = Number(process.env.PORT ?? 4002);

const pets = [
    { id: 1, name: "Bramble", tag: "dog" },
    { id: 2, name: "Whiskers", tag: "cat" }
];
let nextId = 3;

const json = (res, status, body) =>
{
    res.writeHead(status, { "content-type": "application/json" });
    res.end(JSON.stringify(body));
};

createServer((req, res) =>
{
    const { pathname } = new URL(req.url, "http://petstore");
    const chunks = [];

    req.on("data", chunk => chunks.push(chunk));
    req.on("end", () =>
    {
        console.log(`${req.method} ${req.url}`);

        const pet = pathname.match(/^\/pets\/([^/]+)$/);

        if (req.method === "GET" && pathname === "/pets")
        {
            json(res, 200, pets);
        }
        else if (req.method === "POST" && pathname === "/pets")
        {
            const { name, tag } = JSON.parse(Buffer.concat(chunks).toString() || "{}");

            if (name)
            {
                const created = { id: nextId++, name, tag };
                pets.push(created);
                json(res, 201, created);
            }
            else
            {
                json(res, 400, { message: "name is required" });
            }
        }
        else if (req.method === "GET" && pet)
        {
            const found = pets.find(candidate => String(candidate.id) === pet[1]);
            json(res, found ? 200 : 404, found ?? { message: "pet not found" });
        }
        else
        {
            json(res, 404, { message: "not found" });
        }
    });
}).listen(PORT, () => console.log(`petstore mock listening on ${PORT}`));
