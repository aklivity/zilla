// Small A2A client: asks the gateway's discovery agent which agents match a query, then calls the
// best match through the same endpoint.
//
//   QUERY=flights LIMIT=1 docker compose run --rm client

const BASE = process.env.A2A_URL ?? "http://localhost:7118/a2a";
const QUERY = process.env.QUERY ?? "travel";
const LIMIT = Number(process.env.LIMIT ?? 0);

async function send(slug, parts)
{
    const response = await fetch(`${BASE}/${slug}`, {
        method: "POST",
        headers: { "content-type": "application/json", accept: "application/json", "a2a-version": "1.0" },
        body: JSON.stringify({ jsonrpc: "2.0", id: 1, method: "SendMessage",
            params: { message: { messageId: `m-${Date.now()}`, role: "ROLE_USER", parts } } })
    });
    return (await response.json()).result;
}

const data = LIMIT > 0 ? { query: QUERY, limit: LIMIT } : { query: QUERY };
const found = await send("discovery", [{ data }]);
const agents = found.message.parts.find(part => part.data)?.data.agents ?? [];

console.log(found.message.parts[0].text);
agents.forEach(agent => console.log(`  ${agent.agent}: ${agent.name} (score ${agent.score})`));

if (agents.length > 0)
{
    const best = agents[0].agent;
    const reply = await send(best, [{ text: `hello ${best}` }]);
    console.log(`[${best}] SendMessage:`, JSON.stringify(reply));
}
