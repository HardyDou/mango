---
name: mango-wrap-up
description: Close out the current Mango task workspace when the user says 收尾. Use it to stop the current workspace services, release and remove the current task worktree, delete the merged current task branch, close the Issue the task resolved, clean task temporary artifacts, and report the final state. Other worktrees, processes, workspace registrations, branches, databases and Issues require separate authorization.
---

# Mango Task Wrap-Up

## Resolve And Load

Set `PMO_ROOT` to the first existing directory: `<repo>/business-pmo/mango-baseline`, `<repo>/mango-pmo`, or `<plugin-root>/dist/baseline`. If none exists, `STOP`.

Read `$PMO_ROOT/rules/00-dev-flow.md`, `$PMO_ROOT/rules/02-dev-environment.md`, `$PMO_ROOT/rules/07-mango-issue-runbook.md`, `$PMO_ROOT/rules/10-release-artifacts.md`, and `$PMO_ROOT/rules/12-pr-submission.md`.

## Trigger And Authorization

1. `收尾` is an explicit instruction word. Execute this file's action list immediately; do not ask for per-action confirmation and do not present a plan for approval first.
2. Authorized scope is the current workspace only: read `root`, `workspaceId`, `slot`, `backendPort`, `frontendPort`, `frontendApps` and `dbName` from the current `.mango/workspace.json`, and use `git worktree list` plus the current branch to confirm the task worktree.
3. Acting on any other worktree needs separate authorization: its processes, ports, workspace registration, branches, database and Issues are out of scope by default.
4. `收尾` never authorizes merge, review, release, publish, deploy, tag, rollback or force push. Those keep their own authorization.

## Execute In Order

1. **Resolve facts.** Record the current workspace root, workspace id, ports, database name, task worktree path, current branch, the task PR number and state, and the Issue the task resolved. Never guess them.
2. **Stop current workspace services.** Use the project CLI entry (`pnpm exec mango dev stop` inside a business `frontend`, or the Mango CLI source entry in the Mango repository). Never `kill` by port or process name, and never stop a process whose workspace root is not the current one.
3. **Release and remove the current task worktree.** Keep the local database by default:
   `mango workspace release --workspace <current-worktree> --keep-db`, then `git worktree remove <current-worktree>`.
   When the user asks to drop local data, run the release without `--keep-db`. When the worktree is dirty and belongs to this task, resolve or commit its tracked changes first, or use `--force` only after reporting exactly which files will be discarded.
   Never release or remove the primary worktree, a release worktree, or a worktree owned by another task.
4. **Delete the merged current task branch.** Only when the task PR is merged, or the branch is already contained in `origin/main` (`git rev-list --count origin/main..<branch>` is `0`). Delete the local branch with `git branch -D <branch>` and remove the stale remote tracking ref with `git fetch --prune origin`. Never delete a branch that still has unmerged commits, and never delete another task's branch.
5. **Close the Issue this task resolved.** Use `gh issue close <number> --comment "<what merged, commit, verification, required consumer action and remaining work>"` with the real PR, merge commit and validation facts. Skip and report when the Issue also tracks unfinished work, or when the task did not resolve it.
6. **Clean temporary artifacts of this task.** Remove `.pr-body*`, `.runtime/` subtrees, one-off reproduction projects and downloaded artifacts created by this task, and this workspace's qualified local build output. Never delete another worktree's registration or database, shared third-party caches, or another task's files.
7. **Report final state.** Bring the primary worktree up to date (`git fetch origin main`, then `git pull --ff-only`), and prove `HEAD == origin/main` with a clean `git status`.

## Other Worktree Inventory Mode

When another worktree looks abandoned or must be cleaned, output a read-only inventory and wait for confirmation. For each worktree list: path, branch, dirty or clean, merged or unmerged, workspace id and ports from its own `.mango/workspace.json`, listening process evidence, and last activity. Do not stop, release, delete or rewrite anything from that inventory without explicit authorization.

## Exceptions

- Task PR is unmerged, or has open required-check failures, review blockers or unfixed follow-ups: stop the current workspace services only, then report the blocker, the PR state and the pending actions. Do not remove the worktree and do not close the Issue.
- No current task worktree exists (the command arrives in the primary worktree after an earlier wrap-up): perform the remaining report and cleanup items that belong to this task, and state that no worktree removal applies.

## Stop Conditions

`STOP` when the current workspace facts are missing or inconsistent, when the worktree or branch belongs to another task, when the branch has unmerged commits, when the Issue still tracks unfinished work, when a command would touch another workspace's process, registration, database, branch or Issue, or when the only way forward needs an authorization this Skill does not have. Report `SUBMITTED` facts are not wrap-up facts: only confirm what the commands returned.
