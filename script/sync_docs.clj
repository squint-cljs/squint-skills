(ns sync-docs
  (:require [babashka.cli :as cli]
            [babashka.fs :as fs]
            [babashka.http-client :as http]
            [babashka.process :as p]
            [clojure.edn :as edn]
            [clojure.string :as str]))

(def root (fs/parent (fs/parent (fs/absolutize *file*))))
(def docs-file (fs/file root "docs.edn"))
(def skill-dir (fs/file root "plugins" "squint" "skills" "squint"))
(def skill-file (fs/file skill-dir "SKILL.md"))
(def references-dir (fs/file skill-dir "references"))
(def package-file (fs/file root "eval" "package.json"))

(def spec
  {:bump {:desc "Pin the latest squint release tag first" :coerce :boolean}})

(defn latest-tag
  "Returns the latest vX.Y.Z tag of repo and its commit sha."
  [repo]
  (->> (p/shell {:out :string} "git" "ls-remote" "--tags" "--refs" (str "https://github.com/" repo))
       :out
       (re-seq #"(\w+)\trefs/tags/(v(\d+)\.(\d+)\.(\d+))\n")
       (sort-by (fn [[_ _ _ & parts]] (mapv parse-long parts)))
       last
       ((fn [[_ sha tag]] {:tag tag :sha sha}))))

(defn fetch [repo sha file]
  (:body (http/get (str "https://raw.githubusercontent.com/" repo "/" sha "/" file))))

(defn absolute-links
  "Rewrites relative markdown links in text from file in repo to GitHub URLs at sha."
  [text repo sha file]
  (let [dir (or (some-> (fs/parent file) str) "")]
    (str/replace text #"\]\(([^)\s]+)\)"
                 (fn [[m target]]
                   (if (re-find #"^(https?:|mailto:|#)" target)
                     m
                     (str "](https://github.com/" repo "/blob/" sha "/"
                          (fs/normalize (fs/path dir target)) ")"))))))

(defn drop-html-comments [text]
  (str/replace text #"(?m)^<!--.*-->\n?" ""))

(defn headings
  "Returns the [line-index level title] of each markdown heading in lines, outside code fences."
  [lines]
  (loop [i 0 fence? false acc []]
    (if (= i (count lines))
      acc
      (let [line (nth lines i)]
        (cond (str/starts-with? line "```") (recur (inc i) (not fence?) acc)
              fence? (recur (inc i) fence? acc)
              :else (if-let [[_ hashes title] (re-matches #"(#+) (.*)" line)]
                      (recur (inc i) fence? (conj acc [i (count hashes) (str/trim title)]))
                      (recur (inc i) fence? acc)))))))

(defn section
  "Returns the section of text under the heading with title, up to the next heading of the same or a higher level."
  [text title]
  (let [lines (str/split-lines text)
        hs (headings lines)
        [start level] (or (some (fn [[i l t]] (when (= title t) [i l])) hs)
                          (throw (ex-info (str "Section " title " is missing") {:babashka/exit 1})))
        end (or (some (fn [[i l]] (when (and (> i start) (<= l level)) i)) hs) (count lines))]
    (str/join "\n" (subvec lines start end))))

(defn part [repo sha {:keys [file sections]}]
  (let [text (fetch repo sha file)]
    (-> (if sections
          (str/join "\n\n" (map #(str/trim (section text %)) sections))
          text)
        drop-html-comments
        (absolute-links repo sha file)
        str/trim)))

(defn reference [repo sha {:keys [parts]}]
  (str "Source: https://github.com/" repo "/tree/" sha "\n\n"
       (str/join "\n\n" (map #(part repo sha %) parts))
       "\n"))

(defn pin-version
  "Returns text with the squint version matched by re set to version."
  [text re version what]
  (when-not (re-find re text)
    (throw (ex-info (str "The squint version is missing from " what) {:babashka/exit 1})))
  (str/replace text re (str "$1" version)))

(defn -main [& args]
  (let [opts (cli/parse-opts args {:spec spec})
        docs (cond-> (edn/read-string (slurp docs-file))
               (:bump opts) (merge (latest-tag "squint-cljs/squint")))
        {:keys [repo sha tag]} docs
        version (subs tag 1)]
    (when (:bump opts)
      (spit docs-file (-> (slurp docs-file)
                          (str/replace #":tag \"[^\"]+\"" (str ":tag \"" tag "\""))
                          (str/replace #":sha \"[^\"]+\"" (str ":sha \"" sha "\"")))))
    (fs/delete-tree references-dir)
    (fs/create-dirs references-dir)
    (doseq [r (:references docs)]
      (spit (fs/file references-dir (str (:name r) ".md")) (reference repo sha r))
      (println "Wrote" (str "references/" (:name r) ".md")))
    (spit skill-file (-> (slurp skill-file)
                         (pin-version #"(based on squint )\d+(?:\.\d+)+" version "SKILL.md")
                         (pin-version #"(io\.github\.squint-cljs/squint \{:mvn/version \")\d+(?:\.\d+)+" version "SKILL.md")))
    (spit package-file (pin-version (slurp package-file) #"(\"squint-cljs\": \")\d+(?:\.\d+)+" version "eval/package.json"))))
