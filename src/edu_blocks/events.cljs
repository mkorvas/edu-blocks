(ns edu-blocks.events
  (:require
    [clojure.string :as str]
    [re-frame.core :as rf]

    [edu-blocks.ast :as ast]
    [edu-blocks.db :as db]
    [edu-blocks.fs :as fs]
    [edu-blocks.javascript :as javascript]
    [edu-blocks.levels :as levels]
))

(defn- json->level [m]
  (-> m
      (update :blocks set)
      (update-in [:challenge :requires] set)))

(rf/reg-event-fx
 ::initialize-db
 (fn [_ _]
   ;; ?unlock=all opens every level; ?levels=<url> loads a custom level set.
   (let [params      (js/URLSearchParams. js/window.location.search)
         unlock-all? (= "all" (.get params "unlock"))
         levels-url  (.get params "levels")]
     (cond-> {:db (cond-> db/default-db
                    unlock-all? (assoc :unlocked levels/max-level))}
       levels-url (assoc :fx [[::fetch-levels levels-url]])))))

(rf/reg-fx
 ::fetch-levels
 (fn [url]
   (-> (js/fetch url)
       (.then #(.json %))
       (.then #(rf/dispatch [::levels-loaded (js->clj % :keywordize-keys true)]))
       (.catch #(rf/dispatch [::levels-fetch-failed (str %)])))))

(rf/reg-event-fx
 ::levels-loaded
 (fn [{:keys [db]} [_ raw-levels]]
   (let [ls      (mapv json->level raw-levels)
         max-lvl (levels/max-level-of ls)
         db'     (-> db
                     (assoc :levels ls)
                     (update :level min max-lvl)
                     (update :unlocked min max-lvl))]
     {:db db'
      :fx [[::update-toolbox {:ws     (get-in db' [:bky :ws])
                              :level  (:level db')
                              :levels ls}]]})))

(rf/reg-event-db
 ::levels-fetch-failed
 (fn [db [_ err]]
   (js/console.warn "Failed to load custom levels, using built-in:" err)
   db))

(rf/reg-fx
 ::update-toolbox
 (fn [{:keys [ws level levels]}]
   (when ws
     (.updateToolbox ^js ws (clj->js (levels/toolbox-for levels level))))))

(rf/reg-event-fx
 ::ws-created
 (fn [{:keys [db]} [_ ws observer]]
   {:db (update db :bky assoc :ws ws :observer observer)
    :fx [[::update-toolbox {:ws ws :level (:level db) :levels (:levels db)}]]}))

(rf/reg-event-fx
 ::set-level
 (fn [{:keys [db]} [_ level]]
   {:db (assoc db :level level :challenge-result nil)
    :fx [[::update-toolbox {:ws     (get-in db [:bky :ws])
                            :level  level
                            :levels (:levels db)}]]}))

(rf/reg-event-db
 ::ws-modified
 (fn [db [_ json]]
   (assoc-in db [:bky :json] json)))

(rf/reg-event-db
 ::ws-disposed
 (fn [db _]
   (update db :bky dissoc :ws :observer)))

(rf/reg-event-db
 ::set-lang
 (fn [db [_ lang]]
   (assoc db :lang lang)))

(rf/reg-event-db
 ::toggle-files-panel
 (fn [db _]
   (update db :files-panel-open? not)))

(rf/reg-event-db
 ::set-show-expected
 (fn [db [_ v]]
   (assoc db :show-expected? v)))

(rf/reg-event-db
 ::fs-uploaded
 (fn [db [_ paths]]
   (assoc db :fs-tree (fs/paths->tree paths))))

(defn- file-text
  "The content of the file at path in the tree; throws a bash-styled
   error when it cannot be read."
  [tree cmd path]
  (let [node (fs/resolve-path tree path)]
    (cond
      (nil? node)
      (throw (js/Error. (str cmd ": " path ": No such file or directory")))
      (= :dir (:type node))
      (throw (js/Error. (str cmd ": " path ": Is a directory")))
      (nil? (:content node))
      (throw (js/Error. (str cmd ": " path ": cannot read a binary file")))
      :else (:content node))))

(defn- parse-args [s]
  (let [t (str/trim s)]
    (if (str/blank? t) [] (str/split t #"\s+"))))

(defn eval-js
  "Evaluates JS code with console.log and process.stdout.write redirected
   into a buffer stack (so nested captures for $(...) get their own),
   and with command helpers (cat, head, grep, seq) backed by the virtual
   file tree; returns the outer buffer once execution ends.
   args is a vector of strings bound to $1, $2, ... inside the script."
  [code fs-tree args]
  (let [bufs    (atom [""])
        append! (fn [s] (swap! bufs update (dec (count @bufs)) str s))
        console #js {:log (fn [x] (append! (str x "\n")))}
        process #js {:stdout #js {:write (fn [x] (append! x))}}
        cat     (fn [path] (file-text fs-tree "cat" path))
        head    (fn [n text] (fs/head-text n text))
        tail    (fn [n text] (fs/tail-text n text))
        grep    (fn [pattern text] (fs/grep-text pattern text))
        wcl     (fn [text] (fs/wc-l-text text))
        sort*   (fn [text] (fs/sort-text text))
        uniq    (fn [text] (fs/uniq-text text))
        seq*      (fn [from to] (fs/seq-text from to))
        cut       (fn [delim n text] (fs/cut-text delim n text))
        tail-from (fn [n text] (fs/tail-from-text n text))
        grep-v    (fn [pattern text] (fs/grep-v-text pattern text))
        sort-key  (fn [delim n numeric? reverse? text] (fs/sort-key-text delim n numeric? reverse? text))
        uniq-c    (fn [text] (fs/uniq-c-text text))
        capture   (fn [f]
                    (swap! bufs conj "")
                    (try
                      (f)
                      (peek @bufs)
                      (finally
                        (swap! bufs pop))))]
    (try
      ((js/Function. "console" "process" "cat" "head" "tail" "grep"
                     "wcl" "sort" "uniq" "seq" "capture" "__args"
                     "cut" "tailFrom" "grepV" "sortKey" "uniqC" code)
       console process cat head tail grep wcl sort* uniq seq* capture (into-array args)
       cut tail-from grep-v sort-key uniq-c)
      (catch :default e
        (append! (str "Error: " (ex-message e)))))
    (first @bufs)))

(rf/reg-fx
 ::eval-js
 (fn [{:keys [code fs-tree args]}]
   (rf/dispatch [::script-ran (eval-js code fs-tree args)])))

(rf/reg-event-db
 ::set-run-args
 (fn [db [_ s]]
   (assoc db :run-args s)))

(rf/reg-event-fx
 ::run-script
 (fn [{:keys [db]} _]
   (when-let [code (some-> (get-in db [:bky :json])
                           ast/bky-ws->ast
                           javascript/emit)]
     {:fx [[::eval-js {:code    code
                       :fs-tree (:fs-tree db)
                       :args    (parse-args (:run-args db))}]]})))

(rf/reg-event-db
 ::script-ran
 (fn [db [_ output]]
   (assoc db :exec-output output)))

(defn- format-case-output [{:keys [args]} output]
  (if (seq args)
    (str "$ script.sh " (str/join " " args) "\n" output)
    output))

(rf/reg-event-db
 ::check-challenge
 (fn [db _]
   ;; Runs against the built-in sample tree (not an uploaded one), so
   ;; file-based challenges stay deterministic.
   (let [level     (:level db)
         ls        (:levels db)
         challenge (:challenge (levels/level ls level))
         ast       (some-> (get-in db [:bky :json]) ast/bky-ws->ast)
         cases     (levels/challenge-cases challenge)
         code      (when ast (javascript/emit ast))
         outputs   (when code
                     (mapv #(eval-js code db/sample-fs-tree (vec (:args %))) cases))
         status    (if (nil? ast)
                     :no-script
                     (levels/check-challenge challenge ast outputs))
         exec-out  (when outputs
                     (str/join "\n" (map format-case-output cases outputs)))]
     (cond-> (assoc db
                    :challenge-result {:level level :status status}
                    :exec-output exec-out)
       (= :passed status)
       (update :unlocked max (min (levels/max-level-of ls) (inc level)))))))

(defn bky-js->clj [bky]
  (cond
    (array? bky)
    (mapv bky-js->clj bky)
    (string? bky)
    bky
    (nil? bky)
    bky
    (seq (js/Object.keys bky))
    (into {} (map (fn [[k v]] [(keyword k) (bky-js->clj v)])
                  (js/Object.entries bky)))
    :else bky))
