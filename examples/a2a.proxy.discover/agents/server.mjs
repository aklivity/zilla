// Minimal mock A2A server (JSON-RPC over HTTP, no dependencies) hosting several agents, one per slug.
// Each agent serves its own agent card at /a2a/{slug}/.well-known/agent-card.json and answers
// SendMessage with a completed task, so a discovered agent can be called through the gateway.

import { createServer } from "node:http";

const PORT = Number(process.env.PORT ?? 8080);

const agents = {
    weather: {
        name: "Weather Agent",
        description: "Answers weather questions and forecasts",
        skills: [{ id: "forecast", name: "Forecast", description: "Current conditions and five day forecast", tags: ["weather", "forecast"] }],
        reply: "Partly cloudy, 72F"
    },
    flights: {
        name: "Flight Agent",
        description: "Searches and books airline flights for travel",
        skills: [{ id: "flights", name: "Flights", description: "Flight schedules and booking", tags: ["travel", "airline"] }],
        reply: "Flight AK101 departs 09:30 from SFO"
    },
    hotels: {
        name: "Hotel Agent",
        description: "Finds and reserves hotel rooms for travel",
        skills: [{ id: "lodging", name: "Lodging", description: "Hotel availability and reservations", tags: ["travel", "accommodation"] }],
        reply: "Room 412 reserved at the Harbor Hotel"
    },
    cars: {
        name: "Car Rental Agent",
        description: "Rents cars at the destination for travel",
        skills: [{ id: "rentals", name: "Rentals", description: "Car rental quotes and pickup", tags: ["travel", "vehicle"] }],
        reply: "Compact car available at 10:00"
    },
    news: {
        name: "News Agent",
        description: "Summarizes the latest headlines",
        skills: [{ id: "headlines", name: "Headlines", description: "Top stories by topic", tags: ["news", "headlines"] }],
        reply: "Top story: markets close higher"
    }
};

const cardOf = (slug, agent) => ({
    name: agent.name,
    description: agent.description,
    supportedInterfaces: [{ url: `http://agents:${PORT}/a2a/${slug}`, protocolBinding: "JSONRPC", protocolVersion: "1.0" }],
    version: "1.0.0",
    capabilities: { streaming: false },
    defaultInputModes: ["text/plain"],
    defaultOutputModes: ["text/plain"],
    skills: agent.skills
});

const json = (res, status, body) =>
{
    res.writeHead(status, { "content-type": "application/json" });
    res.end(JSON.stringify(body));
};

let taskSeq = 0;

function route(req, res, body)
{
    const [, a2a, slug, ...rest] = new URL(req.url, "http://agents").pathname.split("/");
    const agent = a2a === "a2a" ? agents[slug] : undefined;

    if (agent && req.method === "GET" && rest.join("/") === ".well-known/agent-card.json")
    {
        json(res, 200, cardOf(slug, agent));
    }
    else if (agent && req.method === "POST" && rest.length === 0)
    {
        const { id, method, params } = JSON.parse(body);

        if (method === "SendMessage")
        {
            const taskId = `${slug}-task-${++taskSeq}`;
            const text = (params.message.parts ?? []).map(part => part.text ?? "").join(" ");
            json(res, 200, { jsonrpc: "2.0", id, result: { task: {
                id: taskId,
                contextId: `${slug}-ctx-${taskSeq}`,
                status: { state: "TASK_STATE_COMPLETED" },
                artifacts: [{ artifactId: `art-${taskId}`, parts: [{ text: `${agent.reply} (you asked: ${text})` }] }]
            } } });
        }
        else
        {
            json(res, 200, { jsonrpc: "2.0", id, error: { code: -32601, message: "Method not found" } });
        }
    }
    else
    {
        res.writeHead(404);
        res.end();
    }
}

createServer((req, res) =>
{
    let body = "";
    req.on("data", chunk => body += chunk);
    req.on("end", () => route(req, res, body));
}).listen(PORT, () => console.log(`agents ${Object.keys(agents).join(", ")} listening on ${PORT}`));
