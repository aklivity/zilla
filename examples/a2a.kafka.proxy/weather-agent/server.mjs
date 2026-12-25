// Minimal mock A2A agent (JSON-RPC over HTTP, no dependencies). Serves its own agent card and
// answers SendMessage, SendStreamingMessage, GetTask, CancelTask and the push notification configuration methods.
//
//   "work: ..."    SendMessage returns a task that stays working until it is cancelled
//   "notify: ..."  SendMessage returns a working task and completes it after a moment
//   anything else is answered with a completed task carrying the reply as an artifact
//
// GET /requests lists the method and Authorization header of every call received, so the example
// can show that Zilla forwards the caller's own credential to the agent.
//
// A task with a push notification configuration, sent inline with SendMessage or created with
// CreateTaskPushNotificationConfig, has every state change posted to the configuration's url.

import { createServer } from "node:http";

const PORT = Number(process.env.PORT ?? 8080);
const SLUG = "weather";
const REPLY = "Partly cloudy, 72F";

const card = {
    name: "Weather Agent",
    description: "Answers weather questions",
    supportedInterfaces: [{ url: `http://weather-agent:${PORT}/a2a/${SLUG}`, protocolBinding: "JSONRPC", protocolVersion: "1.0" }],
    version: "1.0.0",
    capabilities: { streaming: true, pushNotifications: true },
    defaultInputModes: ["text/plain"],
    defaultOutputModes: ["text/plain"],
    skills: [{ id: "weather", name: "Weather", description: "Current weather", tags: ["weather"] }]
};

const requests = [];
const tasks = new Map();
const configs = new Map();
let taskSeq = 0;

const textOf = message => (message.parts ?? []).map(part => part.text ?? "").join(" ");
const sleep = ms => new Promise(resolve => setTimeout(resolve, ms));

const view = task => ({ id: task.id, contextId: task.contextId, status: { state: task.state }, artifacts: task.artifacts });

function create(message, state)
{
    const id = `${SLUG}-task-${++taskSeq}`;
    const task = { id, contextId: message.contextId ?? `${SLUG}-ctx-${taskSeq}`, state, artifacts: [] };
    tasks.set(id, task);
    configs.set(id, new Map());
    return task;
}

function register(task, config)
{
    const id = config.id ?? `${task.id}-config-${configs.get(task.id).size + 1}`;
    const registered = { id, taskId: task.id, url: config.url, token: config.token, authentication: config.authentication };
    configs.get(task.id).set(id, registered);
    return registered;
}

async function notify(task, update)
{
    for (const config of configs.get(task.id).values())
    {
        const headers = { "content-type": "application/a2a+json", "a2a-version": "1.0" };
        if (config.token) headers["x-a2a-notification-token"] = config.token;
        if (config.authentication) headers.authorization = `${config.authentication.scheme} ${config.authentication.credentials}`;

        try
        {
            const response = await fetch(config.url, { method: "POST", headers, body: JSON.stringify(update) });
            console.log(`push ${task.id} ${response.status} ${config.url}`);
        }
        catch (error)
        {
            console.log(`push ${task.id} failed ${config.url} ${error.message}`);
        }
    }
}

function transition(task, state)
{
    task.state = state;
    const status = { state };
    const update = { statusUpdate: { taskId: task.id, contextId: task.contextId, status } };
    return notify(task, update);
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

function send(res, id, params)
{
    const message = params.message;
    const text = textOf(message);
    const working = text.startsWith("work:") || text.startsWith("notify:");
    const task = create(message, working ? "TASK_STATE_WORKING" : "TASK_STATE_COMPLETED");

    const inline = params.configuration?.taskPushNotificationConfig;
    if (inline)
    {
        register(task, inline);
    }

    if (text.startsWith("notify:"))
    {
        sleep(500).then(() => transition(task, "TASK_STATE_COMPLETED"));
    }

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
    else if (req.method === "POST" && path === `/a2a/${SLUG}`)
    {
        const { id, method, params } = JSON.parse(body);
        requests.push(`${method} ${req.headers.authorization ?? "-"}`);
        const task = tasks.get(params?.taskId ?? params?.id);
        const registered = configs.get(task?.id);

        if (method === "SendMessage")
        {
            send(res, id, params);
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
            transition(task, "TASK_STATE_CANCELED");
            json(res, id, view(task));
        }
        else if (method === "CreateTaskPushNotificationConfig" && task)
        {
            json(res, id, register(task, { id: params.configId, ...params.config }));
        }
        else if (method === "GetTaskPushNotificationConfig" && registered?.has(params.id))
        {
            json(res, id, registered.get(params.id));
        }
        else if (method === "ListTaskPushNotificationConfigs" && task)
        {
            json(res, id, { configs: [...registered.values()] });
        }
        else if (method === "DeleteTaskPushNotificationConfig" && task)
        {
            registered.delete(params.id);
            json(res, id, null);
        }
        else if (method === "GetTask" || method === "CancelTask" || method.includes("TaskPushNotificationConfig"))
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
