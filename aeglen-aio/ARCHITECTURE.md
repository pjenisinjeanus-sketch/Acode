# Aeglen AIO — Stage 1 Architecture Review

Stage 1 delivers the contracts: `data/`, `core/`, `ai/`, `config/` with `profiles/`, and
`adapter/SimulatedServerBotAPI`. The main loop, scheduler, advisor implementations, break
handler and Gaussian delay utility are Stage 2.

```
mvn test                                   # 33 tests: parity, simulator, advisor contracts
java -cp ... com.aeglen.aio.config.ProfileSchemaGenerator profiles/profile.schema.json
```

## 1. Multi-agent design

### Build-time specialist perspectives (how Stage 1 was reviewed)

| Perspective | Owned question | What it changed in Stage 1 |
|---|---|---|
| State-Machine Architect | Can tasks thrash, race or deadlock? | Sealed `TaskResult` (exhaustive switch). `Task.interruptible()` marks transaction boundaries. `checkPreconditions` runs before entry. `BotAPI.stateVersion()`. |
| Economy / Ironman Auditor | Can an ironman ever reach the GE? Can a missing item cause an infinite loop? | `AccountConfig` rejects ironman + GE. `GoapArgs.forAccount` strips GE actions. The simulator returns `ACCOUNT_RESTRICTED`. `FailureLedger` + `BlockReason.UNOBTAINABLE`. |
| Lightweight Game-AI Designer | Which technique decides what, and within which budget? | `DecisionTier` doctrine. Typed `ToolArguments` → `Recommendation`. `AdvisorRegistry` enforces deadlines and staleness. |
| Simulation Test Engineer | Is every mechanic deterministic and checkable? | One seeded RNG under one lock. Ticks advance only via `tick()`. Tests cover determinism, concurrency, and every failure code path used. |

### Runtime advisors (non-LLM first)

```
            Observation (flat, stamped, serialisable)  +  typed ToolArguments
                                   │
   Task / rule ──ToolCall──▶ AdvisorRegistry ──▶ DecisionAgent / AsyncAdvisor
        ▲                     │ stale? deadline? exception? rate limit?
        └──── ToolCallResult ◀┘ Answered | Declined | TimedOut | Stale | Errored | Unavailable
```

| Advisor (kind) | Technique | Invoked | Budget | Output |
|---|---|---|---|---|
| `UTILITY` | Weighted considerations + hysteresis | On task end or every N ticks | ~250 µs | `GoalRanking` |
| `GOAP` | Bounded A* over integer facts | Only on `Blocked` results | ~2 ms | `ActionPlan` |
| `BEHAVIOR_TREE` | Pure-function BT over the observation | Every combat tick | ~100 µs | `ActionRecommendation` |
| `RISK` | Heuristic / small statistical scorer | Every combat tick | ~100 µs | `RiskAssessment` |
| `CHAT_RESPONSE`, `STUCK_RECOVERY` | Optional LLM, async | Rare, rate-limited | seconds, off-tick | `ChatReply`, whitelisted `ActionRecommendation` |

Why this beats one big LLM: each advisor answers one narrow question within a
microsecond budget, is deterministic, and can be unit-tested and swapped on its own. A late,
crashing or stale advisor produces a typed non-answer, and the caller falls back to
deterministic rules. An LLM in the 600 ms loop would add latency jitter larger than a tick,
non-determinism, and a single point of failure.

**Decision doctrine** (`ai/DecisionTier`):
- **Deterministic rules:** safety invariants such as eat thresholds, strict level stops, the
  ironman GE ban, stop conditions, and stale-decision aborts. These are never delegated.
- **Lightweight AI:** choosing between valid options (which goal, how to get a prerequisite,
  which combat action, how risky this is).
- **Async LLM:** only open-ended input (player chat, recovery after deterministic recovery
  has run out). It never blocks a tick, is validated against a whitelist, is discarded if
  stale, and the bot must work with it turned off.

## 2. Failure-mode analysis

1. **Banking/task-transition races.** A naive scheduler swaps tasks while the bank is open
   with a half-withdrawn loadout, or acts on an inventory snapshot taken before a deposit.
   - *Contracts:* `Task.interruptible(ctx)` lets a task hold the scheduler until it reaches a
     consistent state, and `BreakConfig.breakOnlyAtSafePoints` tells the Stage 2 break handler to wait for it.
   - Every inventory, bank and equipment change increments `BotAPI.stateVersion()`, so a
     decision can compare versions before acting.
   - Bank operations are all-or-nothing (`INSUFFICIENT_QUANTITY` / `INVENTORY_FULL` leave
     state untouched; tested), so a task never inherits a half-applied withdrawal.
2. **Infinite retry on unobtainable items (Ironman).** "Need axe → can't buy → retry"
   loops forever.
   - *Contracts:* `TaskResult.Retry` must carry a `ledgerKey`. `FailureLedger` counts
     consecutive failures per intent and survives breaks and epochs on purpose.
   - Once a key reaches `ironman.maxObtainAttempts`, the scheduler emits
     `Blocked(UNOBTAINABLE)` and `skipUnobtainableTasks` drops the dependent task.
   - GOAP is bounded by `maxPlanDepth` and `maxNodesExpanded`, and rejects zero-cost
     actions, so it declines rather than spins.
   - GE actions are filtered out before planning for ironmen, so a plan that needs trading
     cannot be produced. The profile loader also rejects ironman + GE.
3. **Stale decisions after logout or break.** A target, path or advisor answer computed before
   a break is executed after it.
   - *Contracts:* the adapter `epoch()` changes on every login and logout.
     `ScriptContext.stamp()` detects that, advances the decision epoch and clears EPOCH-scoped
     blackboard entries atomically. `invalidateDecisions()` does the same for breaks and task
     switches.
   - `TickStamp.staleRelativeTo` rejects any other-epoch or too-old stamp.
   - `AdvisorRegistry` checks freshness before running an advisor and again when the answer
     arrives (async answers that outlive a logout come back as `Stale`; tested). Late
     answers are `TimedOut` and never read.
   - `AttentionLevel` and `TickGuardConfig` set per-activity budgets (HIGH: 15 ms, 1 tick).

## 3. Schema parity check

Parity is enforced mechanically rather than by inspection:

- `ProfileLoader` binds strictly. Unknown keys, missing keys, explicit nulls, duplicate keys,
  trailing tokens, enum-by-number and string↔number/boolean coercions are all errors. A key
  with no matching record field, or a field with no key, therefore cannot load.
- `ProfileParityTest.roundTripIsLossless`: JSON → records → JSON produces an equal document.
- `ProfileSchemaGenerator` derives `profiles/profile.schema.json` from the records by
  reflection (all properties required, `additionalProperties: false`).
  `checkedInSchemaMatchesRecords` fails if the checked-in schema drifts from the records.
- `sampleKeysMatchSchemaExactly` walks the sample against the schema. At every object, the
  set of JSON keys must equal the set of record components.

The one JSON key without a record component is the `"type"` discriminator on task entries.
It is mapped by `@JsonSubTypes` (`SKILLING`, `COMBAT`, `QUEST`) to the record class, and
appears in the schema as a `const`.

## Notes for Stage 2+

- The simulator's documented simplifications: all-or-nothing withdrawals, instant-fill GE
  into the bank, a single player, and greedy pathing.
- `humanization.seed: 0` means "derive a seed at start and log it". Any other value makes
  the simulated session fully reproducible.
