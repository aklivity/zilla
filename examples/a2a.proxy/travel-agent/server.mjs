// Minimal mock A2A agent (JSON-RPC over HTTP, no dependencies). Serves its own agent card and
// answers SendMessage, GetTask and CancelTask. It does not stream, so it reports task changes by calling the push
// notification configs registered with it.
//
//   "work: ..."  SendMessage returns a task that stays working until it is cancelled
//   anything else is answered with a completed task carrying the reply as an artifact
//
// CreateTaskPushNotificationConfig registers a webhook for a task that has not ended; CancelTask calls it with the
// state change, adding the x-a2a-notification-token the config carries. GET /configs lists the registered configs and
// GET /deliveries lists the calls made to them.

import { createServer } from "node:http";

const PORT = Number(process.env.PORT ?? 8080);
const SLUG = "travel";
const REPLY = "Flight AK101 departs 09:30 from SFO";

const card = {
    name: "Travel Agent",
    description: "Answers travel questions",
    supportedInterfaces: [{ url: `http://travel-agent:${PORT}/a2a/${SLUG}`, protocolBinding: "JSONRPC", protocolVersion: "1.0" }],
    version: "1.0.0",
    capabilities: { streaming: false, pushNotifications: true },
    defaultInputModes: ["text/plain"],
    defaultOutputModes: ["text/plain"],
    skills: [{ id: "flights", name: "Flights", description: "Flight schedules", tags: ["travel"] }]
};

const tasks = new Map();
const configs = new Map();
const deliveries = [];
let taskSeq = 0;

const textOf = message => (message.parts ?? []).map(part => part.text ?? "").join(" ");
const sleep = ms => new Promise(resolve => setTimeout(resolve, ms));

const view = task => ({ id: task.id, contextId: task.contextId, status: { state: task.state }, artifacts: task.artifacts });

function create(message, state)
{
    const id = `${SLUG}-task-${++taskSeq}`;
    const task = { id, contextId: message.contextId ?? `${SLUG}-ctx-${taskSeq}`, state, artifacts: [] };
    tasks.set(id, task);
    return task;
}

function json(res, id, result, error)
{
    res.writeHead(200, { "content-type": "application/json" });
    res.end(JSON.stringify(error ? { jsonrpc: "2.0", id, error } : { jsonrpc: "2.0", id, result }));
}

function emit(res, id, result)
{
    res.write(`data: ${JSON.stringify({ jsonrpc: "2.0", id, result })}\n\n`);
}

function send(res, id, message)
{
    const text = textOf(message);
    const task = create(message, text.startsWith("work:") ? "TASK_STATE_WORKING" : "TASK_STATE_COMPLETED");

    if (task.state === "TASK_STATE_COMPLETED")
    {
        task.artifacts = [{ artifactId: `art-${task.id}`, parts: [{ text: `${REPLY} (you asked: ${text})` }] }];
    }
    json(res, id, { task: view(task) });
}

async function notify(task)
{
    const body = JSON.stringify({ statusUpdate: { taskId: task.id, contextId: task.contextId, status: { state: task.state } } });

    for (const [id, config] of configs.get(task.id) ?? new Map())
    {
        const headers = { "content-type": "application/a2a+json", "a2a-version": "1.0" };
        if (config.token)
        {
            headers["x-a2a-notification-token"] = config.token;
        }

        const status = await fetch(config.url, { method: "POST", headers, body }).then(response => response.status, () => 0);
        deliveries.push(`${config.url} ${status}`);
    }
}

const terminal = task => ["TASK_STATE_COMPLETED", "TASK_STATE_CANCELED", "TASK_STATE_FAILED"].includes(task.state);

function register(res, id, task, params)
{
    if (terminal(task))
    {
        json(res, id, undefined, { code: -32004, message: "Task is in a terminal state" });
    }
    else
    {
        const registered = configs.get(task.id) ?? new Map();
        const config = { id: params.configId, taskId: task.id, url: params.config.url, token: params.config.token };
        registered.set(config.id, config);
        configs.set(task.id, registered);
        json(res, id, config);
    }
}

function route(req, res, body)
{
    const path = new URL(req.url, "http://agent").pathname;

    if (req.method === "GET" && path.endsWith("/.well-known/agent-card.json"))
    {
        res.writeHead(200, { "content-type": "application/json" });
        res.end(JSON.stringify(card));
    }
    else if (req.method === "GET" && path === "/configs")
    {
        res.writeHead(200, { "content-type": "text/plain" });
        res.end([...configs.values()].flatMap(registered => [...registered.values()])
            .map(config => `${config.taskId} ${config.id} ${config.url} ${config.token ?? "-"}\n`).join(""));
    }
    else if (req.method === "GET" && path === "/deliveries")
    {
        res.writeHead(200, { "content-type": "text/plain" });
        res.end(deliveries.map(line => `${line}\n`).join(""));
    }
    else if (req.method === "POST" && path === `/a2a/${SLUG}`)
    {
        const { id, method, params } = JSON.parse(body);
        const task = tasks.get(method.endsWith("TaskPushNotificationConfig") ? params?.taskId : params?.id);

        if (method === "SendMessage")
        {
            send(res, id, params.message);
        }
        else if (method === "GetTask" && task)
        {
            json(res, id, view(task));
        }
        else if (method === "CancelTask" && task)
        {
            task.state = "TASK_STATE_CANCELED";
            json(res, id, view(task));
            notify(task);
        }
        else if (method === "CreateTaskPushNotificationConfig" && task)
        {
            register(res, id, task, params);
        }
        else if (method === "DeleteTaskPushNotificationConfig" && task)
        {
            configs.get(task.id)?.delete(params.id);
            json(res, id, null);
        }
        else if (method === "GetTask" || method === "CancelTask" || method.endsWith("TaskPushNotificationConfig"))
        {
            json(res, id, undefined, { code: -32001, message: "Task not found" });
        }
        else
        {
            json(res, id, undefined, { code: -32601, message: "Method not found" });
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
}).listen(PORT, () => console.log(`${SLUG} agent listening on ${PORT}`));
