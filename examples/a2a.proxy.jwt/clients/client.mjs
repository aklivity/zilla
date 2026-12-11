// Small A2A client: for each agent slug it reads the agent card, sends a blocking message and
// streams a message through the single Zilla endpoint. JWT_TOKEN, when set, is sent as the bearer token.

const BASE = process.env.A2A_URL ?? "http://localhost:7119/a2a";
const SLUGS = (process.env.A2A_AGENTS ?? "weather,travel").split(",");

const TOKEN = process.env.JWT_TOKEN;
const authorization = TOKEN ? { authorization: `Bearer ${TOKEN}` } : {};

const message = text => ({ message: { messageId: `m-${Date.now()}`, role: "ROLE_USER", parts: [{ text }] } });

async function rpc(slug, method, params, accept = "application/json")
{
    return await fetch(`${BASE}/${slug}`, {
        method: "POST",
        headers: { "content-type": "application/json", accept, "a2a-version": "1.0", ...authorization },
        body: JSON.stringify({ jsonrpc: "2.0", id: 1, method, params })
    });
}

for (const slug of SLUGS)
{
    const card = await fetch(`${BASE}/${slug}/.well-known/agent-card.json`, { headers: authorization });
    console.log(`[${slug}] agent card: ${card.status}`);

    const sent = await rpc(slug, "SendMessage", message("hello"));
    console.log(`[${slug}] SendMessage: ${sent.status} ${await sent.text()}`);

    const streamed = await rpc(slug, "SendStreamingMessage", message("hello"), "text/event-stream");
    console.log(`[${slug}] SendStreamingMessage: ${streamed.status}\n${await streamed.text()}`);
}
