Source: https://github.com/squint-cljs/squint/tree/9438a39cd9ec84e96ce00d63bd26139223b66f43

## Differences with ClojureScript

- The CLJS standard library is replaced with `"squint-cljs/core.js"`, a smaller re-implemented subset
- Keywords are translated into strings
- Maps, sequences and vectors are represented as mutable objects and arrays
- Standard library functions never mutate arguments if the CLJS counterpart do
  not do so. Instead, shallow cloning is used to produce new values, a pattern that JS developers
  nowadays use all the time: `const x = [...y];`
- Most functions return arrays, objects or `Symbol.iterator`, not custom data structures
- Supports async/await: `(def x (await y))`. Async functions must be marked
  with `^:async`: `(defn ^:async foo [])`. The legacy spellings `js-await`
  and `js/await` are still accepted.
- `assoc!`, `dissoc!`, `conj!`, etc. perform in place mutation on objects
- `assoc`, `dissoc`, `conj`, etc. return a new shallow copy of objects
- `equiv` compares by identity or `-equiv`, unlike `=`, which deep-compares
  plain data. `hash` follows `equiv`: plain mutable objects and arrays hash
  by reference
- `pr-str` and `prn` print EDN with the idea that you can paste the output back into your programs
  - JavaScript `Map`s are printed like maps with a `#js/Map` prefix
- Since JavaScript only supports strings for keys in maps, any data structures used as keys will be stringified

If you are looking for closer ClojureScript semantics, take a look at [Cherry 🍒](https://github.com/squint-cljs/cherry).

### Seqs

The seq concept in Squint builds on
[iteration
protocols](https://developer.mozilla.org/en-US/docs/Web/JavaScript/Reference/Iteration_protocols).

Squint has lazy seqs, but a seq is not a distinct type. Next to `seq`, squint
has `iterable`, which returns an iterable collection even when it's empty.
Unlike in CLJS, `seq?` returns true for anything that is JS iterable, so also
for vectors, strings and sets. To get the CLJS behavior, use
`(and (sequential? x) (not (vector? x)))`.

Most collections are iterable already, so `seq` and `iterable` will simply
return them.

`first`, `rest`, `map`, `reduce` et al. call `iterable` on the collection before
processing. Functions that are lazy in Clojure, like `map`, `filter`, `range`
and `concat`, return a lazy seq. Eager ones, like `keys`, `vals`, `sort` and
`reverse`, return an array.

## Truthiness

Squint respect CLJS truth semantics: only `null`, `undefined` and `false` are non-truthy, `0` and `""` are truthy.

## Dynamic vars

A `def` with an earmuffed name (`*foo*`) is always a dynamic var in squint. It compiles to a
mutable box `{val: ...}`. References read `.val`, `set!` assigns it, and
`binding` saves, sets and restores it in a `finally`.

``` clojure
(def ^:dynamic *x* 1)

(defn f [] *x*)

(f)                  ;; => 1
(binding [*x* 2]
  (f))               ;; => 2
(set! *x* 3)
(f)                  ;; => 3
```

The box object is shared by reference, so a `binding` is visible across
separately-compiled ESM modules: a module that reads `*x*` sees a value bound by
another module. Only the box's property is mutated, never the import binding.

## Async/await

Squint supports `async/await`:

``` clojure
(defn ^:async foo [] (js/Promise.resolve 10))

(def x (await (foo)))

(println x) ;;=> 10
```

Anonymous functions must have `^:async` on the `fn` symbol or the function's name:

``` clojure
(^:async fn [] (await {}) 3)
```

## Generator functions

Generator functions must be marked with `^:gen`:

``` clojure
(defn ^:gen foo []
  (js-yield 1)
  (js-yield* [2 3])
  (let [x (inc 3)]
    (js-yield x)))

(vec (foo)) ;;=> [1 2 3 4]
```

Anonymous functions must have `^:gen` on the `fn` symbol:

``` clojure
(^:gen fn [] (js-yield 1) (js-yield 2))
```

See the [playground](https://squint-cljs.github.io/squint/?example=generators) for an example.

## Async generator functions

Async generator functions must be marked with both `^:async` and `^:gen`:

``` clojure
(defn ^:async ^:gen nums []
  (js-yield (await (js/Promise.resolve 1)))
  (js-yield 2))
```

Mark any `doseq` binding with `^:await` to iterate async iterables:

``` clojure
(doseq [^:await x (nums)] ;; emits `for await`
  (println x))

;; prints 1, 2
```

Tag the binding vector to apply to all bindings:

``` clojure
(doseq ^:await [x (nums)  ;; outer `for await`
                y (nums)] ;; inner `for await`
  (println [x y]))

;; prints [1 1], [1 2], [2 1], [2 2]
```

## Arrow functions

If for some reason you need to emit arrow functions `() => ...` rather than
`function`, you can use `:=>` metadata on the function expression, `fn` symbol
or argument vector:

``` clojure
(fn ^:=> [] 1)
```

## Asset imports

You can do static asset imports like this:

```
["./test.json$default" :as json :with {:type :json}]
```

This will produce the following code, which tools like vite can inline at compile time:

```
import data from "../test.json$default" with { type: "json" };
```

You can also import other types of assets if using vite with `?raw`:

```
["logo.svg?raw" :as logo]
```
