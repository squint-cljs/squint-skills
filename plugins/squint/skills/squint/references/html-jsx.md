Source: https://github.com/squint-cljs/squint/tree/9438a39cd9ec84e96ce00d63bd26139223b66f43

## JSX

You can produce JSX syntax using the `#jsx` tag:

``` clojure
#jsx [:div "Hello"]
```

produces:

``` html
<div>Hello</div>
```

and outputs the `.jsx` extension automatically.

You can use Clojure expressions within `#jsx` expressions:

``` clojure
(let [x 1] #jsx [:div (inc x)])
```

Note that when using a Clojure expression, you escape the JSX context so when you need to return more JSX, use the `#jsx` once again:

``` clojure
(let [x 1]
  #jsx [:div
         (if (odd? x)
           #jsx [:span "Odd"]
           #jsx [:span "Even"])])
```

To pass props, you can use `:&`:

``` clojure
(let [props {:a 1}]
  #jsx [App {:& props}])
```

See an example of an application using JSX [here](https://squint-cljs.github.io/demos/squint/solidjs/) ([source](https://github.com/squint-cljs/squint/blob/main/examples/solid-js/src/App.cljs)).

[Play with JSX non the playground](https://squint-cljs.github.io/squint/?example=react)

## HTML

Similar to JSX, squint allows you to produce HTML as strings using hiccup notation:

``` clojure
(def my-html #html [:div "Hello"])
```

will set the `my-html` variable to an HTML object equal to
`<div>Hello</div>`. To produce a string from the HTML object, call `str` on it.

HTML objects can be nested:

``` clojure
(defn my-html [x] #html [:<> [:div "Hello"] x])
(my-html #html [:div "Goodbye"]) ;;=> Html {s: "<div>Hello</div><div>Goodbye</div>"}
```

HTML content is escaped by default:

``` clojure
(my-html #html [:div "<>"]) ;;=> Html {s: "<div>Hello</div><div>&lt;&gt;</div>"}
```

You can produce unsafe (unescaped) HTML with `[:$ ...]`:

``` clojure
(str #html
  [:<> [:$ "<!DOCTYPE html>"]
   [:html [:head] [:body]]])
;;=> "<!DOCTYPE html><html><head></head><body></body></html>"
```

Using metadata you can modify the tag function, e.g. to use this together with lit-html:

``` clojure
(ns my-app
  (:require ["lit" :as lit]))

#html ^lit/html [:div "Hello"]
```

This will produce:

``` clojure
lit/html`<div>Hello</div>`
```

See [this](https://squint-cljs.github.io/squint/?example=lit) playground example for a full example.
