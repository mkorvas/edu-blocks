(ns edu-blocks.fs
  (:require [clojure.string :as str]))

;; In the intermediate nested representation a directory is a map of
;; name -> child and a file is its content wrapped in a vector (so
;; that a nil content still looks different from a directory).
(defn- entries->nested [entries]
  (reduce (fn [m {:keys [path content]}]
            (assoc-in m (str/split path #"/") [content]))
          {}
          entries))

(defn- nested->node [name v]
  (if (map? v)
    {:type :dir
     :name name
     :children (->> (sort-by (fn [[child-name child]]
                               [(if (map? child) 0 1) child-name])
                             v)
                    (mapv (fn [[child-name child]]
                            (nested->node child-name child))))}
    {:type :file :name name :content (first v)}))

(defn resolve-path
  "Returns the node at path in the tree, or nil. Tolerates a leading
   slash and the root directory's name as the first path segment."
  [tree path]
  (let [segs (remove str/blank? (str/split path #"/"))
        segs (if (= (first segs) (:name tree)) (rest segs) segs)]
    (reduce (fn [node seg]
              (some #(when (= seg (:name %)) %) (:children node)))
            tree
            segs)))

(defn- lines->text [lines]
  (if (seq lines)
    (str (str/join "\n" lines) "\n")
    ""))

(defn head-text
  "The first n lines of text, as text."
  [n text]
  (if (= text "")
    ""
    (lines->text (take n (str/split-lines text)))))

(defn grep-text
  "The lines of text matching the regex pattern, as text."
  [pattern text]
  (lines->text (filter #(re-find (re-pattern pattern) %)
                       (str/split-lines text))))

(defn tail-text
  "The last n lines of text, as text."
  [n text]
  (if (= text "")
    ""
    (lines->text (take-last n (str/split-lines text)))))

(defn wc-l-text
  "What wc -l prints for text: the number of newline characters."
  [text]
  (str (count (re-seq #"\n" text)) "\n"))

(defn sort-text
  "The lines of text sorted (byte order, like LC_ALL=C sort), as text."
  [text]
  (if (= text "")
    ""
    (lines->text (sort (str/split-lines text)))))

(defn uniq-text
  "Text with repeated adjacent lines collapsed, like uniq."
  [text]
  (if (= text "")
    ""
    (lines->text (dedupe (str/split-lines text)))))

(defn seq-text
  "What seq(1) prints for the inclusive range from..to."
  [from to]
  (lines->text (range from (inc to))))

(defn- split-delimited [line delim]
  #?(:clj  (str/split line
                       (re-pattern (java.util.regex.Pattern/quote delim))
                       -1)
     :cljs (vec (.split line delim))))

(defn cut-text [delim n text]
  (if (= text "") ""
    (lines->text (map #(nth (split-delimited % delim) (dec n) "")
                      (str/split-lines text)))))

(defn tail-from-text [n text]
  (if (= text "") ""
    (lines->text (drop (dec n) (str/split-lines text)))))

(defn grep-v-text [pattern text]
  (lines->text (remove #(re-find (re-pattern pattern) %)
                       (str/split-lines text))))

(defn sort-key-text [delim n numeric? reverse? text]
  (if (= text "") ""
    (let [parse-num #?(:clj  #(try (Double/parseDouble %)
                                   (catch Exception _ 0.0))
                       :cljs #(let [v (js/parseFloat %)]
                                (if (js/isNaN v) 0 v)))
          key-fn    (if numeric?
                      #(-> (split-delimited % delim) (nth (dec n) "") parse-num)
                      #(-> (split-delimited % delim) (nth (dec n) "")))
          sorted    (sort-by key-fn (str/split-lines text))]
      (lines->text (if reverse? (reverse sorted) sorted)))))

(defn- pad-left [n width]
  (let [s (str n)]
    (str (apply str (repeat (max 0 (- width (count s))) " ")) s)))

(defn uniq-c-text [text]
  (if (= text "") ""
    (let [runs (reduce (fn [runs line]
                         (if (= line (first (peek runs)))
                           (update-in runs [(dec (count runs)) 1] inc)
                           (conj runs [line 1])))
                       [] (str/split-lines text))]
      (lines->text (map (fn [[line cnt]] (str (pad-left cnt 7) " " line)) runs)))))

(defn paths->tree
  "Builds a file-tree node from entries {:path relative-path-string
   :content text-or-nil}, the paths as given by the File API's
   webkitRelativePath. Directories sort before files."
  [entries]
  (let [nested (entries->nested entries)]
    ;; webkitRelativePath prefixes every path with the picked directory,
    ;; which thus becomes the root node.
    (if (= 1 (count nested))
      (let [[name v] (first nested)]
        (nested->node name v))
      (nested->node "/" nested))))
