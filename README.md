# squint skills

Agent skills for [squint](https://github.com/squint-cljs/squint). The `squint` skill lists where squint differs from ClojureScript, such as calling a map as a function.

## Install

In Claude Code:

```text
/plugin marketplace add squint-cljs/squint-skills
/plugin install squint@squint
```

From a shell:

```shell
claude plugin install squint --marketplace squint-cljs/squint-skills
```

Updates do not install on their own. To get the latest skill, run `/plugin marketplace update squint` in Claude Code, or from a shell:

```shell
claude plugin update squint@squint
```

## Testing the skill

Use `bb eval` to test a change to the skill before you publish it. It runs each case in `eval/cases.edn` through `claude -p` in an empty directory, then compiles and runs the file the agent wrote with squint and compares its output to the expected output. It needs a `claude` CLI that is logged in, the Clojure CLI for the JVM cases and the squint version pinned in `eval/package.json`:

```shell
cd eval && npm install
```

Compare a run without the skill to one with it:

```shell
bb eval --label control --model haiku
bb eval --label skill --model haiku --skill
```

Run the cases in `eval/heldout.edn` to check tasks the skill does not test directly:

```shell
bb eval --label heldout --cases heldout.edn --skill
```

By default the agent cannot run code, so a run measures what it knows. Pass `--exec` to let it run `npx squint`. Pass `--web` to let it use WebFetch and WebSearch.

Each run writes the code, the answer and the squint output to `eval/runs/<label>`. A run is graded `pass`, `wrong` for other output, `error` for a compile or runtime error, `fail` for code that matches a `:fail` regex of the case, or `missing`. The summary also counts the runs that loaded the skill, read a file in `references/` and used the web.

Set `:files` on a case, a map from path to content, to write files to the directory before the run.

Set `:steps` on a case, a vector of commands, to run them instead of `squint run`. The output of the last command is graded. In a command, `{eval}` is the `eval` directory. Run `node {eval}/page.mjs www/index.html` to run the scripts of a page in document order.

Set `:node-modules false` on a case to run its commands without the squint npm package.

## Syncing squint docs

The `references/` directory of the skill holds sections of the squint README and docs at the commit pinned in `docs.edn`. Run `bb sync-docs` to write them again. It also writes the squint version into `SKILL.md` and `eval/package.json`.

Pin the latest squint release first:

```shell
bb sync-docs --bump
```

## License

MIT
