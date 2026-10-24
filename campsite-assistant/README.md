# campsite-assistant: Asystent migracji

A conversation with a model that moves legacy group data into the Party model, case by case. The model reads
the legacy tables (read-only SQL), the Party model and the migration folder (`migracje/akceptacja-kart/`, packaged
as `migracja/`). It then proposes world commands with the answers of M1–M4 before and after. A person applies
the proposal with "Wgraj". Console: Administration → "Asystent migracji" (link `?zespol=<code>`).
API: `/api/console/migrationAssistant/*`.

## Engines

The engine is chosen with one environment variable. Everything else (loop, team limiter, proposals, preview) is
the same for both engines.

| | OpenRouter (default) | Claude Code (local tests only) |
|---|---|---|
| switch | `ASSISTANT_ENGINE` unset or `openrouter` | `ASSISTANT_ENGINE=claude-code` |
| key | `OPENROUTER_API_KEY` (required) | none: runs `claude -p` on the trainer's subscription login; `ANTHROPIC_API_KEY` / `ANTHROPIC_AUTH_TOKEN` are removed from its environment |
| tools | native tool calling | protocol in the prompt: one line `NARZĘDZIE {"nazwa": …, "argumenty": …}` |
| cost | `usage.cost` from OpenRouter, counted per team and day | 0 (test only: `ASSISTANT_ENGINE_FAKE_COST_USD` records a fake cost per call to exercise the budget) |
| who | participants at the training | only the trainer's own tests on localhost |

Config (`getConfig`) shows which engine runs (`engine`).

```bash
# training (participants)
OPENROUTER_API_KEY=… ASSISTANT_TEAMS="abc123:Zespół 1,def456:Zespół 2" ASSISTANT_DAILY_BUDGET_USD=3 \
  java -jar campsite-server/target/campsite-server-1.0.0-SNAPSHOT.jar --spring.profiles.active=demo,acceptance-seed

# trainer's local tests (no API key spent)
ASSISTANT_ENGINE=claude-code \
  java -jar campsite-server/target/campsite-server-1.0.0-SNAPSHOT.jar --spring.profiles.active=demo,acceptance-seed
```

Other settings:
- `APP_ASSISTANT_MODEL`: the model. The default is the newest Claude Opus with tools on OpenRouter; the local
  engine maps `anthropic/claude-opus-5.5` to `claude-opus-5-5`.
- `ASSISTANT_TEAMS`: team codes. When empty, the assistant runs in local mode and needs no code.
- `ASSISTANT_DAILY_BUDGET_USD`: budget per team and day, default 3.
- `ASSISTANT_TURN_BUDGET_USD`: one answer stops at this cost, default 0.75.

## Render (`render.yaml`, branch `asystent-migracji`)

The blueprint creates the web service `campsite-power-migracja` (Docker, Frankfurt, Starter 0.5 CPU / 512 MB) and the
database `campsite-power-migracja-db` (Postgres 16, basic-256mb).
- Profiles: `demo,acceptance-seed,duza-baza`. The big dataset (`campsite-server/src/main/resources/db/duza-baza/`) is
  loaded once, on the first start.
- `ASSISTANT_TEAMS` and `OPENROUTER_API_KEY` are pasted in the dashboard.
- The JVM settings of the `Dockerfile` (`-Xmx240m`) fit 512 MB. Measured in a container limited to 512 MB and
  0.5 CPU: start 27 s with the dataset load, about 420–450 MiB.
