(ns edu-blocks.db
  (:require [edu-blocks.levels :as levels]))

; A node of the virtual file tree is either
;   {:type :file :name "..." :content text-or-nil} or
;   {:type :dir  :name "..." :children [node ...]}.
; A nil :content means the content is not available (binary file).
(def sample-fs-tree
  {:type :dir :name "/"
   :children
   [{:type :dir :name "home"
     :children
     [{:type :dir :name "alice"
       :children
       [{:type :dir :name "photos"
         :children [{:type :file :name "cat.jpg" :content nil}
                    {:type :file :name "dog.jpg" :content nil}]}
        {:type :file :name "notes.txt"
         :content "Remember to water the plants.\nBuy milk.\nCall grandma.\n"}
        {:type :file :name "todo.md"
         :content "# TODO\n- learn bash\n- sort the photos\n"}]}
      {:type :dir :name "bob"
       :children [{:type :file :name "script.sh"
                   :content "#!/bin/bash\necho \"Hello from Bob\"\n"}]}]}
    {:type :dir :name "tmp"
     :children [{:type :file :name "scratch.txt"
                 :content "just scribbles\n"}]}]})

(def default-db
  {:lang :bash
   :level 1
   :unlocked 1
   :levels levels/levels
   :challenge-result nil
   :exec-output nil
   :fs-tree sample-fs-tree
   :files-panel-open? true
   :show-expected?    false
   :run-args ""
   :bky {}})
