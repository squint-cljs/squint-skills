(ns run
  (:require [babashka.cli :as cli]
            [babashka.fs :as fs]
            [babashka.process :as p]
            [cheshire.core :as json]
            [clojure.string :as str]))

(def here (fs/parent (fs/absolutize *file*)))
(def plugin-dir (str (fs/normalize (fs/path here ".." "plugins" "squint"))))
(def node-modules (fs/path here "node_modules"))

(def spec
  {:label {:desc "Name of the run, used as directory under eval/runs" :default "run"}
   :n {:desc "Runs per case" :coerce :long :default 3}
   :model {:desc "Model alias, e.g. sonnet or haiku. Defaults to the CLI default."}
   :skill {:desc "Install the squint plugin for the runs" :coerce :boolean}
   :exec {:desc "Let the agent run npx squint" :coerce :boolean}
   :web {:desc "Let the agent use WebFetch and WebSearch" :coerce :boolean}
   :cases {:desc "Cases file in eval/" :default "cases.edn"}
   :only {:desc "Run only the case with this id"}
   :regrade {:desc "Grade saved runs again without running Claude" :coerce :boolean}})

(defn tool-uses [events]
  (for [e events
        :when (= "assistant" (:type e))
        c (get-in e [:message :content])
        :when (= "tool_use" (:type c))]
    c))

(defn claude! [opts {:keys [prompt]} dir]
  (let [tools (cond-> ["Write" "Edit" "Read"]
                (:skill opts) (conj "Skill")
                (:exec opts) (conj "Bash(npx squint *)")
                (:web opts) (into ["WebFetch" "WebSearch"]))
        cmd (cond-> ["claude" "-p" prompt "--output-format" "stream-json" "--verbose"
                     "--no-session-persistence" "--setting-sources" "project"
                     "--permission-mode" "acceptEdits"
                     "--tools" (str/join "," (map #(str/replace % #"\(.*" "") tools))
                     "--allowedTools"]
              true (into tools)
              (:model opts) (into ["--model" (:model opts)])
              (:skill opts) (into ["--plugin-dir" plugin-dir]))
        res (apply p/shell {:dir (str dir) :out :string :err :string :continue true :in ""} cmd)
        events (keep #(try (json/parse-string % true) (catch Exception _ nil))
                     (str/split-lines (:out res)))
        result (or (some #(when (= "result" (:type %)) (:result %)) events) (:out res))
        uses (tool-uses events)]
    (spit (str (fs/file dir "bash.txt"))
          (str/join "\n---\n" (for [c uses :when (= "Bash" (:name c))] (get-in c [:input :command]))))
    (spit (str (fs/file dir "skills.txt"))
          (str/join "\n" (for [c uses :when (= "Skill" (:name c))] (pr-str (:input c)))))
    (spit (str (fs/file dir "web.txt"))
          (str/join "\n" (for [c uses :when (#{"WebFetch" "WebSearch"} (:name c))] (pr-str (:input c)))))
    (spit (str (fs/file dir "reads.txt"))
          (str/join "\n" (for [c uses :when (= "Read" (:name c))] (get-in c [:input :file_path]))))
    (spit (str (fs/file dir "result.txt")) result)))

(defn read-file [dir f]
  (let [f (fs/file dir f)]
    (if (fs/exists? f) (slurp (str f)) "")))

(defn run-steps!
  "Runs the commands of steps in dir, with {eval} replaced by the eval directory and eval/node_modules linked into dir unless node-modules? is false. Stops at the first command that fails. Returns the result of the last command run."
  [dir steps node-modules?]
  (let [link (fs/path dir "node_modules")]
    (when (and node-modules? (not (fs/exists? link))) (fs/create-sym-link link node-modules))
    (try
      (reduce (fn [_ cmd]
                (let [cmd (map #(str/replace % "{eval}" (str here)) cmd)
                      res (apply p/shell {:dir (str dir) :out :string :err :string :continue true :in "" :timeout 300000} cmd)]
                  (if (zero? (:exit res)) res (reduced res))))
              nil steps)
      (finally (fs/delete-if-exists link)))))

(defn grade
  "Grades the code of a case by its output, then by the :fail regexes. The output is that of the last of :steps, or of squint run on :file."
  [{:keys [file expect fail steps node-modules]} dir]
  (let [code (read-file dir file)]
    (if (str/blank? code)
      {:grade :missing}
      (let [res (run-steps! dir (or steps [["node_modules/.bin/squint" "run" file]]) (not (false? node-modules)))
            out (str/trim (:out res))]
        (spit (str (fs/file dir "run.txt"))
              (str "exit " (:exit res) "\n--- out\n" (:out res) "\n--- err\n" (:err res)))
        {:grade (cond (some #(re-find % code) fail) :fail
                      (not (zero? (:exit res))) :error
                      (= expect out) :pass
                      :else :wrong)}))))

(defn run-one [opts {:keys [id] :as c} i]
  (let [dir (fs/file here "runs" (:label opts) (str (name id) "-" i))]
    (when-not (:regrade opts)
      (fs/delete-tree dir)
      (let [work (fs/create-temp-dir {:prefix "squint-eval-"})]
        (doseq [[path content] (:files c)
                :let [f (fs/file work path)]]
          (fs/create-dirs (fs/parent f))
          (spit f content))
        (claude! opts c work)
        (fs/delete-if-exists (fs/path work "node_modules"))
        (fs/copy-tree work dir)
        (fs/delete-tree work)))
    (merge {:id id :i i
            :skill (not (str/blank? (read-file dir "skills.txt")))
            :web (not (str/blank? (read-file dir "web.txt")))
            :refs (boolean (re-find #"references/" (read-file dir "reads.txt")))}
           (grade c dir))))

(defn summary [results]
  (doseq [[id rs] (group-by :id results)]
    (println (format "%-16s %-26s skill %d/%d  refs %d/%d  web %d/%d"
                     (name id) (str/join " " (map (comp name :grade) rs))
                     (count (filter :skill rs)) (count rs)
                     (count (filter :refs rs)) (count rs)
                     (count (filter :web rs)) (count rs))))
  (let [freqs (frequencies (map :grade results))]
    (println (format "pass %d/%d" (get freqs :pass 0) (count results)))))

(defn -main [& args]
  (let [opts (cli/parse-opts args {:spec spec})]
    (if (:help opts)
      (println (cli/format-opts {:spec spec}))
      (let [cases (cond->> (read-string (slurp (str (fs/file here (:cases opts)))))
                    (:only opts) (filter #(= (:only opts) (name (:id %)))))
            jobs (for [c cases i (range (:n opts))] [c i])
            results (->> jobs
                         (partition-all 5)
                         (mapcat (fn [batch]
                                   (mapv deref (mapv (fn [[c i]] (future (run-one opts c i))) batch))))
                         vec)]
        (fs/create-dirs (fs/file here "runs" (:label opts)))
        (spit (str (fs/file here "runs" (:label opts) "results.edn")) (pr-str results))
        (summary results)))))
