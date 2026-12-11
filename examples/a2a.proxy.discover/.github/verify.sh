# shellcheck shell=sh
# Assertions for a2a.proxy.discover. Sourced by test.sh, which provides ENDPOINT and the test-lib helpers
# (retry_until, fail).

check() {
  if [ "$1" -eq 0 ]
  then
    echo "✅ $2"
  else
    fail "$2"
  fi
}

send() {
  # send <slug> <parts>
  curl -sS --max-time 20 -X POST "$ENDPOINT/$1" \
    -H 'content-type: application/json' -H 'accept: application/json' -H 'a2a-version: 1.0' \
    -d '{"jsonrpc":"2.0","id":1,"method":"SendMessage","params":{"message":{"messageId":"m-1","role":"ROLE_USER","parts":'"$2"'}}}'
}

discover() {
  # discover <query-part-data>
  send discovery '[{"data":'"$1"'}]'
}

matches() {
  echo "$OUTPUT" | grep -o '"agent":"[a-z]*"' | sed -E 's/"agent":"([a-z]*)"/\1/' | sort | tr '\n' ' '
}

card() {
  OUTPUT=$(curl -sS --max-time 10 -f "$ENDPOINT/$1/.well-known/agent-card.json")
}

retry_until 10 2 card flights
echo "$OUTPUT"
echo "$OUTPUT" | grep -q '"name":"Flight Agent"'
check $? "agent card for flights is served from the backend"

OUTPUT=$(discover '{"query":"headlines"}')
echo "$OUTPUT"
[ "$(matches)" = "news " ]
check $? "a keyword query returns the matching agent"

OUTPUT=$(discover '{"query":"headlines"}')
echo "$OUTPUT" | grep -q '"name":"News Agent"' && echo "$OUTPUT" | grep -q '"description":"Summarizes the latest headlines"'
check $? "a match carries the cached agent card name and description"

OUTPUT=$(send discovery '[{"text":"forecast"}]')
echo "$OUTPUT"
[ "$(matches)" = "weather " ]
check $? "a plain text query is matched by keyword"

OUTPUT=$(discover '{"query":"travel","limit":1}')
echo "$OUTPUT"
[ "$(matches | wc -w)" -eq 1 ]
check $? "a requested limit below the configured limit is honored"

OUTPUT=$(discover '{"query":"travel"}')
echo "$OUTPUT"
[ "$(matches | wc -w)" -eq 2 ]
check $? "the configured limit caps a query that matches three agents"

OUTPUT=$(discover '{"query":"travel","limit":10}')
echo "$OUTPUT"
[ "$(matches | wc -w)" -eq 2 ]
check $? "a requested limit above the configured limit is capped"

OUTPUT=$(discover '{"query":"astronomy"}')
echo "$OUTPUT"
[ -z "$(matches)" ] && echo "$OUTPUT" | grep -q '"agents":\[\]'
check $? "an unmatched query returns no agents"

OUTPUT=$(send flights '[{"text":"hello"}]')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q "TASK_STATE_COMPLETED" && echo "$OUTPUT" | grep -q "Flight AK101"
check $? "a discovered agent is called through the same endpoint"
