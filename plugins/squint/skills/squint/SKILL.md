---
name: squint
description: Read before writing, porting, refactoring or debugging squint code (ClojureScript compiled with squint-cljs). squint uses plain JS objects, arrays and Sets, so some ClojureScript idioms compile but fail at runtime. Lists those idioms and what to write instead.
---

# Squint

This document is based on squint 0.16.220. Compare it with the `squint-cljs` version in package.json.

squint compiles ClojureScript syntax to JS with plain JS data: maps are objects, vectors are arrays, sets are `Set`s and keywords are strings. Trust these facts over what you know of ClojureScript.

Before you use a squint feature you do not know well, read its docs:

- Async functions, generators, dynamic vars, seqs and other differences with ClojureScript: [references/language.md](references/language.md)
- JS classes with `defclass`: [references/defclass.md](references/defclass.md)
- HTML strings with `#html` and JSX with `#jsx`: [references/html-jsx.md](references/html-jsx.md)
- Projects, `squint.edn`, macros, tagged literals, watch, REPL, Vite and the JS API: [references/project.md](references/project.md)
- Source maps: [references/source-maps.md](references/source-maps.md)
- Browser REPL with the Vite plugin: [references/browser-repl.md](references/browser-repl.md)

## Collections are not functions

To look up a value in a collection, call `get`, `contains?` or `nth`. Do not call the collection or a keyword held in a local:

```clojure
(defn price [prices item] (get prices item))      ;; not (prices item)
(defn allowed? [roles role] (contains? roles role)) ;; not (roles role)
(defn second-name [names] (nth names 1))          ;; not (names 1)
(defn by [k] (fn [a b] (compare (get a k) (get b k)))) ;; not (k a)
```

A call such as `(prices item)` throws `TypeError: prices is not a function` when `prices` is a function argument. It works only when the compiler sees the literal, as in `(def prices {...})` or `(let [m {...}] ...)`, so a refactor that turns the global into an argument breaks it. When you port ClojureScript, rewrite every such call.

A keyword in call position with a literal keyword works: `(:name user)`.

Core functions accept keywords, maps and sets as function arguments: `(map :name users)`, `(filter #{:a} xs)`, `(mapv catalog ids)`, `(sort-by :age users)` and `(comp roles :role)` work.

## Map keys are strings

JS object keys are strings. The functions `frequencies`, `group-by` and `zipmap` and map literals turn number keys into strings: `(keys (frequencies [3 1 3]))` is `["1" "3"]`. Looking up a number with `get` still works, `(get (frequencies [3 1 3]) 3)` is 2.

Convert a key with `parse-long` before you compute or sort with it:

```clojure
(let [[n _] (apply max-key val (frequencies nums))]
  (+ (parse-long n) 10)) ;; (+ n 10) gives "310"

(doseq [len (sort (map parse-long (keys groups)))] ;; else "10" sorts before "2"
  (println len (count (get groups len))))
```

## Lazy seqs are not arrays

The functions `map`, `filter`, `remove`, `concat` and `for` return lazy iterables, not arrays. JS array methods on them throw `TypeError: ... .join is not a function`. Use `clojure.string/join`, or call `vec` or `mapv` first:

```clojure
(str/join "," (map :name users)) ;; not (.join (map :name users) ",")
```

## Reading EDN

To parse EDN, require `[clojure.edn :as edn]` and call `edn/read-string`. Calling `read-string` throws `ReferenceError`.

## HTML

Inside `#html`, a Clojure expression leaves the HTML context. Mark hiccup returned from it with `#html` again:

```clojure
#html [:ul (for [x items] #html [:li x])] ;; not (for [x items] [:li x])
```

## Classes

A `defclass` field named `-x` is the JS property `_x`, so `(.-x obj)` returns nil. To read a field from outside the class, name it without `-`: `(field field-name)`, then `(.-field-name obj)`.

## JVM

To compile squint from Clojure on the JVM, add `io.github.squint-cljs/squint {:mvn/version "0.16.220"}` to deps.edn. It is on Clojars.

To run compiled squint in a server-rendered page, load the core library once per page and expose it as a global. Serve the core library from the classpath, `(slurp (io/resource "squint/core.js"))`. Compile each snippet with `squint.compiler/compile*`, `:elide-imports true` and a `:core-alias` that names the global, and put its `:body` in a script tag:

```clojure
(defn ->js [form]
  (:body (squint/compile* (pr-str form) {:elide-imports true :core-alias "squint_core"})))

(str "<script type=\"module\">import * as squint_core from '/squint-core.js'; window.squint_core = squint_core;</script>"
     "<script type=\"module\">" (->js '(prn (map inc [1 2 3]))) "</script>")
```

For a web framework that compiles squint on the JVM into its pages, see [hyper](https://github.com/dynamic-alpha/hyper).

## Checking

Run a file with `npx squint run file.cljs`. Compile it with `npx squint compile file.cljs` and read the `.mjs` file to see what a form compiles to.
