// Small A2A client: for each agent slug it reads the agent card, sends a blocking message and
// streams a message through the single Zilla endpoint.

const BASE = process.env.A2A_URL ?? "http://localhost:7118/a2a";
const SLUGS = (process.env.A2A_AGENTS ?? "weather,travel").split(",");

const message = text => ({ message: { messageId: `m-${Date.now()}`, role: "ROLE_USER", parts: [{ text }] } });

async function rpc(slug, method, params, accept = "application/json")
{
    return await fetch(`${BASE}/${slug}`, {
        method: "POST",
        headers: { "content-type": "application/json", accept, "a2a-version": "1.0" },
        body: JSON.stringify({ jsonrpc: "2.0", id: 1, method, params })
    });
}

for (const slug of SLUGS)
{
    const card = await (await fetch(`${BASE}/${slug}/.well-known/agent-card.json`)).json();
    console.log(`[${slug}] agent card: ${card.name} -> ${card.supportedInterfaces[0].url}`);

    const sent = await (await rpc(slug, "SendMessage", message("hello"))).json();
    console.log(`[${slug}] SendMessage:`, JSON.stringify(sent.result));

    const streamed = await rpc(slug, "SendStreamingMessage", message("hello"), "text/event-stream");
    console.log(`[${slug}] SendStreamingMessage:\n${await streamed.text()}`);
}
