// Minimal mock A2A agent (JSON-RPC over HTTP, no dependencies). Serves its own agent card and
// answers SendMessage, SendStreamingMessage, GetTask, CancelTask and SubscribeToTask.
//
//   "work: ..."  SendMessage returns a task that stays working until it is cancelled
//   SubscribeToTask streams the task and its later updates until it ends; a task that has ended is refused
//   anything else is answered with a completed task carrying the reply as an artifact

import { createServer } from "node:http";

const PORT = Number(process.env.PORT ?? 8080);
const SLUG = "weather";
const REPLY = "Partly cloudy, 72F";

const card = {
    name: "Weather Agent",
    description: "Answers weather questions",
    supportedInterfaces: [{ url: `http://weather-agent:${PORT}/a2a/${SLUG}`, protocolBinding: "JSONRPC", protocolVersion: "1.0" }],
    version: "1.0.0",
    capabilities: { streaming: true },
    defaultInputModes: ["text/plain"],
    defaultOutputModes: ["text/plain"],
    skills: [{ id: "weather", name: "Weather", description: "Current weather", tags: ["weather"] }]
};

const tasks = new Map();
const subscribers = new Map();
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

async function stream(res, id, message)
{
    const task = create(message, "TASK_STATE_WORKING");
    const { id: taskId, contextId } = task;
    const reply = `${REPLY} (you asked: ${textOf(message)})`;
    const chunks = [reply.slice(0, 12), reply.slice(12)];

    res.writeHead(200, { "content-type": "text/event-stream", "cache-control": "no-cache" });
    emit(res, id, { task: { id: taskId, contextId, status: { state: "TASK_STATE_SUBMITTED" } } });
    emit(res, id, { statusUpdate: { taskId, contextId, status: { state: "TASK_STATE_WORKING" } } });

    for (let i = 0; i < chunks.length; i++)
    {
        await sleep(100);
        emit(res, id, { artifactUpdate: { taskId, contextId, append: i > 0, lastChunk: i === chunks.length - 1,
            artifact: { artifactId: `art-${taskId}`, parts: [{ text: chunks[i] }] } } });
    }

    task.state = "TASK_STATE_COMPLETED";
    emit(res, id, { statusUpdate: { taskId, contextId, status: { state: task.state } } });
    res.end();
}

function subscribe(res, id, task)
{
    res.writeHead(200, { "content-type": "text/event-stream", "cache-control": "no-cache" });
    emit(res, id, { task: view(task) });

    const listeners = subscribers.get(task.id) ?? new Set();
    const subscriber = { res, id };
    listeners.add(subscriber);
    subscribers.set(task.id, listeners);
    res.on("close", () => listeners.delete(subscriber));
}

function cancel(task)
{
    task.state = "TASK_STATE_CANCELED";

    for (const { res, id } of subscribers.get(task.id) ?? [])
    {
        emit(res, id, { statusUpdate: { taskId: task.id, contextId: task.contextId, status: { state: task.state } } });
        res.end();
    }
    subscribers.delete(task.id);
}

const terminal = task => ["TASK_STATE_COMPLETED", "TASK_STATE_CANCELED", "TASK_STATE_FAILED"].includes(task.state);

function route(req, res, body)
{
    const path = new URL(req.url, "http://agent").pathname;

    if (req.method === "GET" && path.endsWith("/.well-known/agent-card.json"))
    {
        res.writeHead(200, { "content-type": "application/json" });
        res.end(JSON.stringify(card));
    }
    else if (req.method === "POST" && path === `/a2a/${SLUG}`)
    {
        const { id, method, params } = JSON.parse(body);
        const task = tasks.get(params?.id);

        if (method === "SendMessage")
        {
            send(res, id, params.message);
        }
        else if (method === "SendStreamingMessage")
        {
            stream(res, id, params.message);
        }
        else if (method === "GetTask" && task)
        {
            json(res, id, view(task));
        }
        else if (method === "CancelTask" && task)
        {
            cancel(task);
            json(res, id, view(task));
        }
        else if (method === "SubscribeToTask" && task && terminal(task))
        {
            json(res, id, undefined, { code: -32004, message: "Task is in a terminal state" });
        }
        else if (method === "SubscribeToTask" && task)
        {
            subscribe(res, id, task);
        }
        else if (method === "GetTask" || method === "CancelTask" || method === "SubscribeToTask")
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
