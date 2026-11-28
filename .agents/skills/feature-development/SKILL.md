---
name: feature-development
description: Explore and plan a new user-visible product feature before implementation. Use only when the user explicitly asks to add new product behavior or capability. Do not use for documentation maintenance, repository organization, bug fixes, refactoring, optimization, dependency or build maintenance, or changes to existing engineering workflows.
---

# Feature Development

Apply a mandatory review gate before implementing a new user-visible
product feature.

## Instruction Priority

- Read and follow every applicable `AGENTS.md`.
- Repository and user instructions take precedence over this skill.
- Scope approval does not replace repository-required per-file approval.
- Preserve unrelated changes already present in the working tree.

## 1. Explore

- Read applicable `AGENTS.md` files and the documentation they require
  before reading or editing source code.
- Inspect current behavior, relevant modules, implementation owners,
  dependencies, and existing validation coverage.
- Separate verified facts from assumptions and unresolved questions.
- Collect concrete evidence from the repository.
- Do not edit implementation files during this phase.

## 2. Design

- Design the smallest solution that satisfies the confirmed request.
- Follow the project's existing architecture, coding conventions,
  compatibility rules, validation policy, and documentation requirements.
- Reuse existing types and workflows.
- Avoid unrelated refactoring, speculative extension points, and
  unnecessary abstractions.
- Describe the proposed behavior, implementation approach, important
  tradeoffs, risks, and validation strategy.

## 3. Present the Review Scope

Provide a review-ready change list containing:

- Each affected module and why it must change.
- Each existing file expected to change and its responsibility.
- Each new file and why it is necessary.
- Expected test, verification, and documentation changes.
- Explicit assumptions, open questions, and excluded items.

Use exact repository paths whenever known. End by requesting explicit
approval of the proposed scope. Do not begin implementation in the same
turn.

## 4. Implement Only After Approval

- Treat only explicit approval of the proposed change list as scope
  approval.
- If feedback changes the scope, revise the design and change list, then
  request approval again.
- Before editing implementation files, save the approved design and
  change list under `docs/task/YYYY-MM/`, using the plan creation month.
- Treat that document as the implementation record and keep it aligned
  with later approved scope changes.
- The implementation record is also subject to repository write-approval
  rules.
- When per-file approval is required, preview the patch for one file and
  wait for explicit approval before writing that file.
- Modify only the approved scope and run risk-appropriate verification.
- If implementation reveals a material unreviewed change, stop and return
  it for review.

## 5. Delegate the Implementation Review

- After implementation and verification, delegate a read-only review to
  a subagent before reporting completion.
- Instruct the reviewer to read every applicable `AGENTS.md` and review
  the implementation diff against its coding standards.
- Limit the review to the approved implementation scope.
- Require findings to identify the affected file, location, violated
  rule, and concrete impact.
- The reviewer must not edit files.
- Evaluate every finding and follow repository approval requirements
  before applying fixes.
- Rerun affected verification after fixes.
- If fixes materially change the implementation, delegate a follow-up
  read-only review.
