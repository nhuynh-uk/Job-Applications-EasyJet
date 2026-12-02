# Use of AI

The brief encourages using AI and asks the candidate to be the human in the loop, responsible for
understanding and quality. This is how that worked in practice.

## How I worked

- **Tools:** Claude Code as a pair programmer, plus a small set of community agents and skills
  (Java/Spring, JUnit, test-first red/green/refactor, architecture and security review).
- **Flow:** I wrote the plan as small delivery stories (see
  [delivery/stories](delivery/stories/00-README-story-index.txt)) and made the policy decisions (the
  [decision records](architecture/decisions/README.md)). The AI drafted tests first, then
  implementation; I reviewed every change, ran it and challenged it.
- **Delivery:** one branch and pull request per story, behind the same CI gates as any change.

## What I verified independently rather than trusting

- **The numbers.** An independent script (`scripts/analyse_turn_data.py`) recomputes every figure
  from the raw JSON; the integration tests assert its values, not values the service produced.
- **The data.** A manual audit found the quirks the brief stopped stating, and corrected an early
  claim: one write-up said 141 turns, the data has 140.
- **The behaviour.** The dashboard was driven in a real browser against the running backend, and the
  README was followed from a fresh clone.
- **The tests themselves.** For important guards, the code was removed to confirm the test fails.

## Things AI got wrong that review caught

| Issue | How it was caught |
|---|---|
| Unparseable SLA rows were silently skipped (an airport could lose its SLA) | Data robustness audit |
| A validation branch could never run | Writing a test for it |
| Error messages exposed Java type names | Security review |
| CI ran `test` instead of `build`, so the coverage gate never ran in CI | Reading the real CI run history |
| A fix double-encoded URLs in error bodies (`%20` became `%2520`) | A new test |
| A design doc stated duplicate handling was undocumented; the original brief documents it | Re-reading the source brief |
| The architecture doc said package dependencies point downwards, but four packages (`api`, `config`, `loader`, `service`) formed a cycle | Reviewing package names; the layering is now enforced by an ArchUnit test |

## My view

AI makes drafting code, tests and documentation cheap. That moves the engineer's value to:
- deciding what must be true;
- choosing the trade-offs;
- proving the result against an independent source.

It is weakest exactly where judgement matters: noticing an unstated requirement, or a confident
number that is wrong. Used with tests-first discipline and independent checks, it let me go further
(time zones, supply-chain security, observability) without lowering the bar.
