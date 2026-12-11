# shellcheck shell=sh
# Assertions for a2a.openapi.proxy. Sourced by test.sh, which provides ENDPOINT and the test-lib helpers
# (retry_until, fail).

check() {
  if [ "$1" -eq 0 ]
  then
    echo "✅ $2"
  else
    fail "$2"
  fi
}

call() {
  # call <text> [data]
  PARTS='{"text":"'"$1"'"}'
  [ -n "$2" ] && PARTS="$PARTS"',{"data":'"$2"'}'
  curl -sS --max-time 30 -X POST "$ENDPOINT" \
    -H 'content-type: application/json' -H 'accept: application/json' -H 'a2a-version: 1.0' \
    -d '{"jsonrpc":"2.0","id":1,"method":"SendMessage","params":{"message":{"messageId":"m-1","role":"ROLE_USER","parts":['"$PARTS"']}}}'
}

card() {
  OUTPUT=$(curl -sS --max-time 10 -f "$ENDPOINT/.well-known/agent-card.json")
}

completed() {
  # completed <text> [data]: the first call embeds the skill phrases, so allow it to be retried
  OUTPUT=$(call "$1" "$2")
  echo "$OUTPUT" | grep -q "TASK_STATE_COMPLETED"
}

retry_until 10 2 card
echo "$OUTPUT"
echo "$OUTPUT" | grep -q '"name":"Petstore Agent"'
check $? "agent card is generated from the OpenAPI info"
for SKILL in list_pets get_pet create_pet
do
  echo "$OUTPUT" | grep -q "\"id\":\"$SKILL\""
  check $? "agent card lists the $SKILL skill generated from its OpenAPI operation"
done

retry_until 10 2 completed "Which pets do you have?"
echo "$OUTPUT"
echo "$OUTPUT" | grep -q "Bramble" && echo "$OUTPUT" | grep -q "Whiskers"
check $? "list_pets is matched from the message and reaches GET /pets"

retry_until 3 2 completed "Look up pet number 1" '{"petId":1}'
echo "$OUTPUT"
echo "$OUTPUT" | grep -q "Bramble" && ! echo "$OUTPUT" | grep -q "Whiskers"
check $? "get_pet reads its petId argument from the data part and reaches GET /pets/1"

retry_until 3 2 completed "Add a new pet called Rex" '{"name":"Rex","tag":"dog"}'
echo "$OUTPUT"
echo "$OUTPUT" | grep -q "Rex"
check $? "create_pet posts its arguments to POST /pets"

OUTPUT=$(call "Look up pet number 1")
echo "$OUTPUT"
echo "$OUTPUT" | grep -q "TASK_STATE_INPUT_REQUIRED" && echo "$OUTPUT" | grep -q '"missing":\["petId"\]'
check $? "get_pet without its petId asks for the missing input"

OUTPUT=$(call "What is the weather in New York?")
echo "$OUTPUT"
echo "$OUTPUT" | grep -q "TASK_STATE_REJECTED"
check $? "a message that matches no skill is rejected"
