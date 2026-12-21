Source: https://github.com/squint-cljs/squint/tree/9438a39cd9ec84e96ce00d63bd26139223b66f43

## Quickstart

``` shell
$ mkdir squint-test && cd squint-test
$ npm init -y
$ npm install squint-cljs@latest
```

Create a `.cljs` file, e.g. `example.cljs`:

``` clojure
(ns example
  (:require ["fs" :as fs]
            ["url" :refer [fileURLToPath]]))

(println (fs/existsSync (fileURLToPath js/import.meta.url)))

(defn foo [{:keys [a b c]}]
  (+ a b c))

(println (foo {:a 1 :b 2 :c 3}))
```

Then compile and run (`run` does both):

```
$ npx squint run example.cljs
true
6
```

Run `npx squint --help` to see all command line options.

## `squint.edn`

In `squint.edn` you can describe the following options:

- `:paths`: the source paths to search for files. At the moment, only `.cljc` and `.cljs` are supported.
- `:extension`: the preferred extension to output, which defaults to `.mjs`, but can be set to `.jsx` for React(-like) projects.
- `:copy-resources`: a set of keywords that represent file extensions of files
  that should be copied over from source paths. E.g. `:css`, `:json`. Strings
  may also be used which represent regexes which are processed through
  `re-find`.
- `:output-dir`: the directory where compiled files will be created,
  which defaults to the project root directory.
- `:source-map`: write a `.map` file next to each compiled file. Defaults to
  `true` for `squint watch` and `false` for `squint compile`.
- `:deps`: a map of dependencies from the Clojure ecosystem, in the same format
  as `deps.edn`. Only `:git/url` (with `:git/sha`) and `:local/root` libraries
  are supported, no jars yet. Their source directories are resolved via the
  `clojure` CLI (`-Spath`) and added to `:paths`. Requires `clojure` on the
  `PATH`. Example:
  ```clojure
  {:paths ["src"]
   :deps {no.cjohansen/replicant {:git/url "https://codeberg.org/cjohansen/replicant"
                                  :git/sha "..."}}}
  ```

See [examples/vite-react](https://github.com/squint-cljs/squint/blob/9438a39cd9ec84e96ce00d63bd26139223b66f43/examples/vite-react) for an example project which uses a `squint.edn`.
See [examples/replicant](https://github.com/squint-cljs/squint/blob/9438a39cd9ec84e96ce00d63bd26139223b66f43/examples/replicant) for one that pulls a git dependency via `:deps`.

## Macros

To load macros, add a `squint.edn` file in the root of your project with
`{:paths ["src-squint"]}` that describes where to find your macro files.  Macros
are written in `.cljs` or `.cljc` files and are executed using
[SCI](https://github.com/babashka/sci).

The following searches for a `foo/macros.cljc` file in the `:paths` described in `squint.edn`.

``` clojure
(ns foo (:require-macros [foo.macros :refer [my-macro]]))

(my-macro 1 2 3)
```

## Tagged literals

Map a tag to a reader function in a `data_readers.cljc` file in one of the `:paths` of `squint.edn`:

```clojure
{my/point my.readers/point}
```

The reader function runs at compile time in SCI:

```clojure
(ns my.readers)

(defn point [[x y]]
  {:x x :y y})
```

```clojure
(js/console.log #my/point [1 2]) ;; prints { x: 1, y: 2 }
```

Tagged literals from `data_readers.cljc` work in `squint compile`, `squint watch` and `squint run`.

## Watch

Run `npx squint watch` to watch the source directories described in `squint.edn` and they will be (re-)compiled whenever they change.
See [examples/vite-react](https://github.com/squint-cljs/squint/blob/9438a39cd9ec84e96ce00d63bd26139223b66f43/examples/vite-react) for an example project which uses this.

## REPL

Squint has a console repl which can be started with `squint repl`.

## nREPL

A (currently immature!) nREPL implementation can be used on Node.js with:

``` clojure
squint nrepl-server :port 1888
```

Please try it out and file issues so it can be improved.

### Emacs

You can use this together with `inf-clojure` in emacs as follows:

In a `.cljs` buffer, type `M-x inf-clojure`. Then enter the startup command `npx
squint repl` (or `bunx --bun repl`) and select the `clojure` or `babashka` type
REPL. REPL away!

<img src="https://pbs.twimg.com/media/F6Pry0eWwAEwsRD?format=jpg">

## Vite

See [examples/vite-react](https://github.com/squint-cljs/squint/blob/9438a39cd9ec84e96ce00d63bd26139223b66f43/examples/vite-react).

## React Native (Expo)

See [examples/expo-react-native](https://github.com/squint-cljs/squint/blob/9438a39cd9ec84e96ce00d63bd26139223b66f43/examples/expo-react-native).

## Svelte

A svelte pre-processor for squint can be found [here](https://github.com/jruz/svelte-preprocess-cljs).

## JS API

The JavaScript API exposes the `compileString` function:

``` javascript
import { compileString } from 'squint-cljs';

const f = eval(compileString("(fn [] 1)"
                             , {"context": "expr",
                                "elide-imports": true}
                            ));

console.log(f()); // prints 1
```

## Compile on a server, use in a browser

See [examples/babashka/index.clj](https://github.com/squint-cljs/squint/blob/9438a39cd9ec84e96ce00d63bd26139223b66f43/examples/babashka/index.clj).








## Libraries supporting squint

- [@nextjournal/clojure-mode](https://github.com/nextjournal/clojure-mode)
- [replicant](https://codeberg.org/cjohansen/replicant)
- [babashka.cli](https://github.com/babashka/cli#javascript)
- [babashka.fs](https://github.com/babashka/fs#nodejs)
- [nexus](https://github.com/cjohansen/nexus)

# Compile-time namespaces

Macros run in squint's compiler (SCI on Node.js) such that the runtime (browser)
can remain minimal. Previously it was cumbersome to make an existing `.cljc`
namespace compatible with squint, if not all of the code of that namespace could
be evaluated through SCI. To solve this problem, a namespace can opt in to
loading only its squint compile-time parts using the special
`:squint/compile-time` annotation:

```clojure
(ns my.lib
  {:squint/compile-time true} ;; annotate this namespace for explicit compile time parts
  (:require [clojure.string :as str]))

;; a top-level defmacro is compile-time automatically
(defmacro shout [x]
  `(str/upper-case ~x))

;; mark any other compile-time form (an expansion helper, a defmethod)
^:squint/compile-time
(defn slugify [s]
  (str/replace (str/lower-case s) " " "-"))

(defmacro const-slug [s]
  (slugify s))

;; unmarked forms are runtime only and never evaluated in SCI
(defn runtime-thing [x]
  (inc x))
```

With the `:squint/compile-time` flag in the namespace's metadata, squint loads only the `defmacro`s and explicitly marked forms into SCI.
The rest of the file is compiled to JS as usual, with the
compile-time forms stripped.

Compile-time forms may live inside a `#?(:clj ...)` branch, the place a `.cljc`
namespace usually keeps them for JVM-hosted ClojureScript. Since the `:clj`
branch often contains JVM-only code (a macro may read JVM config at expansion
time), a form there needs the explicit marker:

```clojure
#?(:clj
   ^:squint/compile-time
   (defmacro shout [x]
     `(str/upper-case ~x)))
```

Unmarked `#?(:clj ...)` code (JVM interop, registrations, macros with JVM-only
bodies) is never evaluated by squint.
