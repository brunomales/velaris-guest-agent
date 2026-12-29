# Hotel Velaris – AI Guest Agent

An AI concierge for a **fictional** hotel that answers guests on Telegram and handles their requests.
The language model understands what the guest wants; **hotel rules are enforced in code**, and
anything that needs a decision is **approved by a person** on the staff dashboard.

> All hotel data, guests and bookings in this project are fictional.

**Demo video (3.5 min):** [youtu.be/O8JGBF8V_ZE](https://youtu.be/O8JGBF8V_ZE)

![Architecture](docs/architecture.svg)

## What the agent does

| Guest asks for | What happens |
|---|---|
| Information (breakfast time, parking, Wi-Fi…) | Answered from the hotel handbook (`knowledge-base/`) |
| Their own booking | Answered after identity check (last name + room or reservation number) |
| Housekeeping (towels, pillow, cleaning) | Request created immediately, only the items the guest actually mentioned |
| Late check-out | Hotel rules checked in code, then sent to staff for approval |
| Other services (pet, early check-in, airport transfer, table or spa booking) | On Telegram: passed to staff for confirmation. Through MCP: rules checked in code, then an approval request is created for staff |
| Something the hotel doesn't know | The agent says so and passes the question to reception instead of guessing |
| Card details, other guests' data, medical advice | Fixed, safe reply written in code; emergencies alert staff as urgent |

The guest gets the decision on Telegram whether staff decide in the Telegram staff group or on the dashboard.

## Design principles

- **Rules live in code, not in the prompt.** The model only classifies the message (intent, room, name, time).
  Deterministic code decides what is allowed, so the same input always gets the same decision.
- **Human in the loop.** Requests that need judgement wait for staff approval.
- **Honest handover.** When the answer isn't in the handbook, the model marks it and the workflow hands the
  question to reception, so the agent never promises a follow-up that doesn't happen.
- **Idempotency.** Every request carries a key, so a repeated message never creates a second request.
- **Audit log.** Every agent decision is recorded in a separate transaction, so it is kept even if the rest fails.
- **Privacy.** Guest message text is never stored in the audit log. Messages passed to staff are stored
  separately, with card and IBAN numbers masked, and deleted automatically after 30 days.

## Components

| Component | Role |
|---|---|
| Telegram bot | Guest channel; a Telegram group for staff alerts and approve/reject buttons |
| n8n | Workflow: triage → identity → policy → decision → action → reply (`n8n/workflows/`) |
| LLM | DeepSeek `deepseek-flash` for triage (temperature 0) and replies (temperature 0.2); a local Ollama model for development |
| hotel-pms | Java 21 / Spring Boot: bookings, rules, requests, audit log, REST API, MCP server, dashboard |
| Staff dashboard | Sign-in, approvals, housekeeping list, questions passed to staff with reply, agent log, test results |
| Tests | 48 end-to-end cases for the agent (`tests/`) and 53 JUnit tests for the rules |

## MCP server

The same hotel system is also exposed as an **MCP server**, so any MCP-capable agent can use it
without a custom integration. It uses the same rules, dashboard and audit log as the Telegram channel.

| Tool | Type |
|---|---|
| `get_hotel_handbook`, `check_availability`, `get_my_booking`, `get_request_status` | read-only |
| `request_housekeeping`, `request_late_checkout`, `request_service` | write (idempotent, approval where needed) |

- Identity is checked on every call; refusals (identity, hotel rules, bad input) are returned as MCP tool
  errors whose text starts with a code, e.g. `ROOM_BOOKED_ON_DEPARTURE_DAY`.
- Access requires `Authorization: Bearer <MCP_KEY>`; only localhost origins are accepted.
- Requests made through MCP are shown on the dashboard as **via MCP**.

Endpoint: `http://localhost:8080/mcp` (Streamable HTTP). Tested with MCP Inspector.

## Evaluation

48 test cases (58 messages) run against the real workflow through a protected test webhook.
Each case checks the intent, the decision, words in the reply and whether staff were alerted.

| Setup | Triage | Replies | Cases passed |
|---|---|---|---|
| A | qwen3:4b-instruct, local | qwen3:4b-instruct, local | 42/48, 45/48 after fixes |
| B | qwen3:4b-instruct, local | DeepSeek | 46/48 |
| C (default) | DeepSeek | DeepSeek | 47/48, 48/48, 48/48 |

The local model's errors were in **triage**, which decides what the agent may do, so setup C is the default.
All cloud runs together cost **USD 0.02** (235 API requests). Details, failures found and fixes:
[`tests/results/COMPARISON.md`](tests/results/COMPARISON.md).

Limits: one run each for A and B, three for C; cases written by the author; English only.

## Running it locally

Requirements: Docker Desktop, a Telegram bot (from BotFather) and a staff group with the bot in it,
an ngrok account, and a DeepSeek API key (or Ollama for a local model).

1. Copy `.env.example` to `.env` and fill in the values. `.env` is ignored by Git.
2. Start everything: `docker compose up -d`
3. Open n8n at `http://localhost:5678`, import the three workflows from `n8n/workflows/`,
   add the Telegram and DeepSeek credentials, set the staff group chat ID, publish the workflows,
   and set `90 Error alert` as the error workflow.
4. Staff dashboard: `http://localhost:8080/dashboard` (user and password from `.env`).
5. Run the agent tests: `docker compose run --rm -e LABEL=<name> tests`
   Results are written to `tests/results/` and shown on the dashboard.

The hotel database is in memory and resets to the demo data on every restart.

## Not production-ready (yet)

This is a portfolio project. For a real hotel it would need:

- a connection to the hotel's existing PMS instead of the demo database,
- per-agent or per-guest authorization (OAuth) for MCP instead of one shared key,
- personal staff accounts and roles,
- hosting, monitoring and rate limiting on all entry points,
- an MCP tool for handing a conversation to reception.

## About

Built by Bruno Maleš with the help of an AI coding assistant. Architecture, design decisions,
testing and evaluation are my own.
