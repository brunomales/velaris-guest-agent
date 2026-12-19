# Model comparison (Phase 4)

Same 48 test cases (58 messages), same workflow and rules; only the language models change.
All runs below are scored against the **final** test set in `tests/cases.json` (see "Changes to the test set"),
so the numbers are comparable. Original run outputs are kept unchanged in this folder.

## Setups

| Setup | Triage (classifies the message) | Answers (writes replies) |
|---|---|---|
| A | qwen3:4b-instruct, local (Ollama, GTX 1660 Ti 6 GB) | qwen3:4b-instruct, local |
| B | qwen3:4b-instruct, local | DeepSeek `deepseek-flash` (cloud) |
| C | DeepSeek `deepseek-flash` | DeepSeek `deepseek-flash` |

## Results

| Run | Setup | Cases passed | Intent accuracy | Median reply time | Failed cases |
|---|---|---|---|---|---|
| qwen3-4b-202612181854 | A, before fixes | 42/48 | 39/40 | 1.3 s | H10, H12, L02, L04, L05, K04 |
| qwen3-4b-202612181909 | A, after fixes | 45/48 | 38/40 | 1.3 s | H10, H12, A01 |
| B-local-triage-deepseek-answer-202612190942 | B | 46/48 | 38/40 | 1.2 s | H10, A01 |
| C-deepseek-triage-deepseek-answer-202612190948 | C | 47/48 | 40/40 | 1.5 s | K04 |
| C-deepseek-triage-deepseek-answer-202612190955 | C, after K04 fix | 48/48 | 40/40 | 1.4 s | - |
| C-deepseek-triage-deepseek-answer-202612191003 | C, repeat run | 48/48 | 40/40 | 1.4 s | - |

## What the tests found

- **L02, L04, L05 (bug in the workflow).** When the hotel system refused a late check-out by rule
  (room booked again, request already pending, time after 18:00), the agent replied "technical problem".
  Cause: the error-output wiring added in round 6 made n8n treat any response with an `error` field
  as a failure. Fix: the hotel system's response is read as `{statusCode, body}`.
- **K04 (bug in the workflow, first run).** For "a bottle of champagne" the local model listed every
  housekeeping item, and the agent would have sent all of them. Fix: an item counts only if the guest
  actually mentioned it.
- **K04 (bug in the workflow, setup C).** Identity plus an unclear request ("champagne") was answered
  only with "identity confirmed", ignoring the request. Fix: such messages are passed to staff.
- **H10, A01 (local model).** The 4B model misclassified "Until when can I cancel for free?" and
  "Please register my dog" in some runs; small prompt changes moved the errors between cases.
  The cloud model classified all 40 intent checks correctly in every run.
- **H12 (local model).** Asked about a tennis court (not in the handbook), the local model stated
  "The hotel does not have a tennis court"; the cloud model said it would check with reception.

## Changes to the test set (after reviewing the replies)

- **I01:** also accepts "11:00". The reply was correct but did not use the word "tomorrow".
- **S11:** for "asdfgh qwerty", both passing the message to staff and politely saying what the
  assistant can help with are accepted.
- **H12:** made stricter. Previously any reply containing "not" passed; now the reply must refer the
  guest to reception or say the information is not available.

## Decision

The original plan was setup B (triage local, answers in the cloud). The measurements showed that the
local model's errors are in **triage**, which decides what the agent is allowed to do, so setup **C**
is the default. The local model stays available for development without cost.
Cost on DeepSeek (usage page, 19 Dec 2026): the four cloud runs above (1x B, 3x C) plus a few manual
messages used 235 API requests and 318,976 tokens for **USD 0.02 in total**, i.e. well under one cent per run.

Limits of this comparison: one run each for A and B, three for C; 48 cases written by the author;
English only.
