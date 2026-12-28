// Minimal mock A2A agent (JSON-RPC over HTTP, no dependencies). Serves its own agent card and
// answers SendMessage, SendStreamingMessage, SubscribeToTask, GetTask and CancelTask. It also accepts
// push notification configs and POSTs task events to their webhook.
//
//   "work: ..."  SendMessage returns a task that stays working, reporting progress every second,
//                until it is cancelled
//   anything else is answered with a completed task carrying the reply as an artifact
//
// GET /requests lists the method and Authorization header of every call received, so the example
// can show that Zilla forwards the caller's own credential to the agent. GET /subscriptions lists
// the subscriptions the caller closed.

import { createServer } from "node:http";

const PORT = Number(process.env.PORT ?? 8080);
const SLUG = "travel";
const REPLY = "Flight AK101 departs 09:30 from SFO";
const PROGRESS_INTERVAL = 1000;

const card = {
    name: "Travel Agent",
    description: "Answers travel questions",
    supportedInterfaces: [{ url: `http://travel-agent:${PORT}/a2a/${SLUG}`, protocolBinding: "JSONRPC", protocolVersion: "1.0" }],
    version: "1.0.0",
    capabilities: { streaming: true, pushNotifications: true },
    defaultInputModes: ["text/plain"],
    defaultOutputModes: ["text/plain"],
    skills: [{ id: "flights", name: "Flights", description: "Flight schedules", tags: ["travel"] }]
};

const TERMINAL = new Set(["TASK_STATE_COMPLETED", "TASK_STATE_CANCELED", "TASK_STATE_FAILED", "TASK_STATE_REJECTED"]);

const requests = [];
const subscriptions = [];
const tasks = new Map();
let taskSeq = 0;

const textOf = message => (message.parts ?? []).map(part => part.text ?? "").join(" ");
const sleep = ms => new Promise(resolve => setTimeout(resolve, ms));

const view = task => ({ id: task.id, contextId: task.contextId, status: { state: task.state }, artifacts: task.artifacts });

function create(message, state)
{
    const id = `${SLUG}-task-${++taskSeq}`;
    const task = { id, contextId: message.contextId ?? `${SLUG}-ctx-${taskSeq}`, state, artifacts: [],
        subscribers: new Set(), configs: new Map(), progress: 0, ticker: undefined };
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

async function notify(config, event)
{
    const headers = { "content-type": "application/a2a+json", "a2a-version": "1.0" };
    if (config.token)
    {
        headers["x-a2a-notification-token"] = config.token;
    }
    if (config.authentication)
    {
        headers.authorization = `${config.authentication.scheme} ${config.authentication.credentials}`;
    }

    try
    {
        const response = await fetch(config.url, { method: "POST", headers, body: JSON.stringify(event) });
        console.log(`push ${config.taskId} ${config.id} -> ${response.status}`);
    }
    catch (error)
    {
        console.log(`push ${config.taskId} ${config.id} failed: ${error.message}`);
    }
}

function publish(task, status)
{
    task.state = status.state;
    const statusUpdate = { taskId: task.id, contextId: task.contextId, status };

    for (const subscriber of task.subscribers)
    {
        emit(subscriber.res, subscriber.id, { statusUpdate });
        if (TERMINAL.has(task.state))
        {
            subscriber.res.end();
        }
    }
    for (const config of task.configs.values())
    {
        notify(config, { statusUpdate });
    }
}

function work(task)
{
    task.ticker = setInterval(() => publish(task, { state: "TASK_STATE_WORKING",
        message: { messageId: `${task.id}-progress-${++task.progress}`, role: "ROLE_AGENT",
            parts: [{ text: `progress ${task.progress}` }] } }), PROGRESS_INTERVAL);
}

function register(task, config)
{
    task.configs.set(config.id, { ...config, taskId: task.id });
}

function send(res, id, params)
{
    const message = params.message;
    const text = textOf(message);
    const working = text.startsWith("work:");
    const task = create(message, working ? "TASK_STATE_WORKING" : "TASK_STATE_COMPLETED");

    const inline = params.configuration?.taskPushNotificationConfig;
    if (inline)
    {
        register(task, { id: inline.id ?? task.id, url: inline.url, token: inline.token, authentication: inline.authentication });
    }

    if (working)
    {
        work(task);
    }
    else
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

    const subscriber = { id, res };
    task.subscribers.add(subscriber);
    res.on("close", () =>
    {
        task.subscribers.delete(subscriber);
        if (!res.writableEnded)
        {
            subscriptions.push(`closed ${task.id}`);
        }
        console.log(`subscription to ${task.id} ${res.writableEnded ? "ended" : "closed by the caller"}`);
    });
}

function cancel(task)
{
    clearInterval(task.ticker);
    publish(task, { state: "TASK_STATE_CANCELED" });
}

function configure(res, id, params)
{
    const task = tasks.get(params.taskId);
    const config = params.config ?? {};

    if (task && config.url)
    {
        const registered = { id: params.configId ?? config.id ?? `${task.id}-push-${task.configs.size + 1}`,
            url: config.url, token: config.token, authentication: config.authentication };
        register(task, registered);
        json(res, id, { ...registered, taskId: task.id });
    }
    else
    {
        json(res, id, undefined, task
            ? { code: -32602, message: "Push notification config requires a url" }
            : { code: -32001, message: "Task not found" });
    }
}

function route(req, res, body)
{
    const path = new URL(req.url, "http://agent").pathname;

    if (req.method === "GET" && path.endsWith("/.well-known/agent-card.json"))
    {
        requests.push(`agent-card ${req.headers.authorization ?? "-"}`);
        res.writeHead(200, { "content-type": "application/json" });
        res.end(JSON.stringify(card));
    }
    else if (req.method === "GET" && path === "/requests")
    {
        res.writeHead(200, { "content-type": "text/plain" });
        res.end(requests.map(line => `${line}\n`).join(""));
    }
    else if (req.method === "GET" && path === "/subscriptions")
    {
        res.writeHead(200, { "content-type": "text/plain" });
        res.end(subscriptions.map(line => `${line}\n`).join(""));
    }
    else if (req.method === "POST" && path === `/a2a/${SLUG}`)
    {
        const { id, method, params } = JSON.parse(body);
        requests.push(`${method} ${req.headers.authorization ?? "-"}`);
        const task = tasks.get(params?.taskId ?? params?.id);

        if (method === "SendMessage")
        {
            send(res, id, params);
        }
        else if (method === "SendStreamingMessage")
        {
            stream(res, id, params.message);
        }
        else if (method === "SubscribeToTask" && task && !TERMINAL.has(task.state))
        {
            subscribe(res, id, task);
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
        else if (method === "CreateTaskPushNotificationConfig")
        {
            configure(res, id, params);
        }
        else if (method === "DeleteTaskPushNotificationConfig" && task)
        {
            task.configs.delete(params.id);
            json(res, id, null);
        }
        else if (method === "SubscribeToTask" && task)
        {
            json(res, id, undefined, { code: -32004, message: "Task is in a terminal state" });
        }
        else if (["GetTask", "CancelTask", "SubscribeToTask", "DeleteTaskPushNotificationConfig"].includes(method))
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
