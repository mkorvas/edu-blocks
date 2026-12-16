(ns edu-blocks.views
  (:require
   ["blockly" :as b]
   ["@blockly/block-dynamic-connection" :as b-dyna]
   [clojure.string :as str]
   [re-com.core :refer [button h-box single-dropdown]]
   [re-frame.core :as rf]
   [reagent.core :as r]

   [edu-blocks.events :as ev]
   [edu-blocks.levels :as levels]
   [edu-blocks.subs :as subs]
   ))

(def ws-config
  (clj->js
   {:toolbox  levels/toolbox
    :media    "assets/blockly/"
    :grid     {:spacing 20 :length 3 :colour "#ccc" :snap true}
    :zoom     {:controls true}
    :trashcan true
    :sounds   false
    :plugins  {:connectionPreviewer
               (b-dyna/decoratePreviewer b/InsertionMarkerPreviewer)}}))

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

(defn- on-ws-change [^js ws]
  (fn [^js e]
    (when-not (or ^boolean (.-isUiEvent e)
                  (.isDragging ws))
      (rf/dispatch [::ev/ws-modified
                    (bky-js->clj (.save b/serialization.workspaces ws))]))))

(defn- inject-blockly!
  "React 19 ref callback: injects Blockly into the container element and
   returns a cleanup fn disposing of the workspace."
  [el]
  (when el
    (let [ws (b/inject el ws-config)
          observer (js/ResizeObserver. (fn [_] (b/svgResize ws)))]
      (.observe observer el)
      ;; Defer finalization to after Blockly finishes the deletion; calling it
      ;; synchronously on BLOCK_DELETE fires before the block is unplug'd,
      ;; which causes a double removeTopBlock crash in the word-list teardown.
      (.addChangeListener ws #(when (= (.-type %) (.-BLOCK_DELETE (.-Events b)))
                                (js/setTimeout (fn [] (b-dyna/finalizeConnections %)) 0)))
      (.addChangeListener ws (on-ws-change ws))
      (let [block (.newBlock ws "bash_script")]
        (.initSvg block)
        (.render block)
        (.setDeletable block false)
        ;; The flyout reports width 0 when not expanded, so hard-code an offset
        ;; that clears it (Blockly's default flyout is ~320 px wide).
        (.moveBy block 350 20))
      (let [tbx-div (.. (.getToolbox ws) -HtmlDiv)]
        (.setProperty (.. js/document -documentElement -style)
                      "--blockly-toolbox-width"
                      (str (.-scrollWidth tbx-div) "px")))
      (rf/dispatch [::ev/ws-created ws observer])
      (fn []
        (rf/dispatch [::ev/ws-disposed])
        (.disconnect observer)
        (.dispose ws)))))


(defn- challenge-feedback [{:keys [level status max-level]}]
  (case status
    :passed         (if (< level max-level)
                      (str "Solved! Level " (inc level) " unlocked.")
                      "Solved! You have finished all the levels.")
    :wrong-output   "Not the expected output yet — check the run panel."
    :missing-blocks "Right output, but solve it with this level's new blocks."
    :no-script      "Add a script block first."))

(defn- expected-output-modal [challenge on-close]
  (r/with-let [handle-key (fn [e] (when (= "Escape" (.-key e)) (on-close)))
               _          (.addEventListener js/document "keydown" handle-key)]
    [:div {:style    {:position        "fixed"
                      :inset           "0"
                      :background      "rgba(0,0,0,0.45)"
                      :z-index         1000
                      :display         "flex"
                      :align-items     "center"
                      :justify-content "center"}
           :on-click on-close}
     [:div {:style    {:background    "#fff"
                       :border-radius "6px"
                       :padding       "20px 24px"
                       :min-width     "280px"
                       :max-width     "480px"
                       :box-shadow    "0 8px 32px rgba(0,0,0,0.25)"}
            :on-click #(.stopPropagation %)}
      [:div {:style {:display         "flex"
                     :justify-content "space-between"
                     :align-items     "center"
                     :margin-bottom   "12px"}}
       [:strong "Expected output"]
       [:button {:style    {:background  "none"
                            :border      "none"
                            :cursor      "pointer"
                            :font-size   "20px"
                            :color       "#888"
                            :padding     "0"
                            :line-height "1"}
                 :on-click on-close}
        "×"]]
      (for [[i {:keys [args expected]}] (map-indexed vector (levels/challenge-cases challenge))]
        [:div {:key   i
               :style {:margin-bottom "12px"}}
         (when (seq args)
           [:div {:style {:margin-bottom "6px"
                          :font-family   "monospace"
                          :font-size     "13px"
                          :color         "#555"}}
            "$ script.sh " (str/join " " args)])
         [:pre {:style {:margin        0
                        :padding       "10px 14px"
                        :background    "#1e1e1e"
                        :color         "#d4d4d4"
                        :border-radius "4px"
                        :font-family   "monospace"
                        :font-size     "13px"
                        :white-space   "pre"
                        :overflow-x    "auto"
                        :max-height    "40vh"
                        :overflow-y    "auto"}}
          expected]])]]
    (finally (.removeEventListener js/document "keydown" handle-key))))

(defn level-bar []
  (let [level    @(rf/subscribe [::subs/level])
        unlocked @(rf/subscribe [::subs/unlocked])
        result   @(rf/subscribe [::subs/challenge-result])
        ls       @(rf/subscribe [::subs/levels])
        show?    @(rf/subscribe [::subs/show-expected?])
        max-lvl  (levels/max-level-of ls)
        choices  (into [] (comp (filter #(<= (:id %) unlocked))
                                (map #(hash-map :id (:id %)
                                                :label (str "Level " (:id %) " — " (:label %)))))
                       ls)
        {:keys [description challenge]} (levels/level ls level)
        close    #(rf/dispatch [::ev/set-show-expected false])]
    [:div {:style {:padding       "6px 8px"
                   :background    "#f7f7f7"
                   :border-bottom "1px solid #ddd"}}
     [h-box
      :align :center
      :gap "12px"
      :children
      [[single-dropdown
        :choices   choices
        :model     level
        :width     "240px"
        :on-change #(rf/dispatch [::ev/set-level %])]
       [:span {:style {:color "#666"}} description]]]
     [h-box
      :align :center
      :gap "12px"
      :style {:margin-top "6px"}
      :children
      [[:span [:b "Challenge: "] (:task challenge)]
       [button
        :label    "Expected"
        :class    "btn-secondary"
        :style    {:padding "2px 10px"}
        :on-click #(rf/dispatch [::ev/set-show-expected true])]
       [button
        :label    "Check"
        :class    "btn-primary"
        :style    {:padding "2px 10px"}
        :on-click #(rf/dispatch [::ev/check-challenge])]
       (when (= level (:level result))
         [:span {:style {:color (if (= :passed (:status result))
                                  "#2a7d2a"
                                  "#b03030")}}
          (challenge-feedback (assoc result :max-level max-lvl))])]]
     (when show?
       [expected-output-modal challenge close])]))

(defn blockly-pane []
  [:div {:class "blockly-pane"
         :style {:flex           "1 1 auto"
                 :height         "100%"
                 :min-width      0
                 :display        "flex"
                 :flex-direction "column"}}
   [level-bar]
   [:div {:style {:flex "1 1 auto" :min-height 0}
          :ref inject-blockly!}]])

(def langs
  [{:id :bash :label "Bash"}
   {:id :js   :label "JavaScript"}])

(defn- lang-switch [lang]
  [:div {:class "btn-group btn-group-sm" :role "group"}
   (for [{:keys [id label]} langs]
     [:button {:key      (name id)
               :type     "button"
               :class    (str "btn btn-outline-light"
                              (when (= id lang) " active"))
               :on-click #(rf/dispatch [::ev/set-lang id])}
      label])])

(defn right-panel []
  (let [lang   @(rf/subscribe [::subs/lang])
        code   @(rf/subscribe [::subs/code-output])
        output @(rf/subscribe [::subs/exec-output])]
    [:div {:class "right-panel"
           :style {:flex           "0 0 400px"
                   :height         "100%"
                   :display        "flex"
                   :flex-direction "column"}}
     [:div {:class "code-pane"
            :style {:flex           "3 1 0"
                    :min-height     0
                    :display        "flex"
                    :flex-direction "column"
                    :background     "#1e1e1e"}}
      [:div {:style {:padding    "8px 12px"
                     :flex-shrink 0}}
       [lang-switch lang]]
      [:pre {:style {:margin      0
                     :padding     "0 12px 12px"
                     :flex        "1 1 auto"
                     :overflow-y  "auto"
                     :color       "#d4d4d4"
                     :font-family "monospace"
                     :white-space "pre"}}
       (or code (case lang
                  :js "// Drop a script block\n// to get started"
                  "# Drop a script block\n# to get started"))]]
     [:div {:class "run-pane"
            :style {:flex           "2 1 0"
                    :min-height     0
                    :display        "flex"
                    :flex-direction "column"
                    :background     "#0a0a0a"
                    :border-top     "2px solid #333"}}
      [:div {:style {:padding     "8px 12px"
                     :flex-shrink 0
                     :display     "flex"
                     :align-items "center"
                     :gap         "8px"}}
       [:button {:class    "btn btn-sm btn-success"
                 :style    {:border-radius "20px"
                            :padding-left  "14px"
                            :padding-right "14px"
                            :flex-shrink   0}
                 :on-click #(rf/dispatch [::ev/run-script])}
        [:i {:class "zmdi zmdi-play" :style {:margin-right "5px"}}]
        "Run"]
       [:input {:type        "text"
                :placeholder "$1 $2 …"
                :value       @(rf/subscribe [::subs/run-args])
                :style       {:flex          "1 1 auto"
                              :min-width     0
                              :background    "#1a1a1a"
                              :color         "#ccc"
                              :border        "1px solid #444"
                              :border-radius "4px"
                              :padding       "2px 8px"
                              :font-family   "monospace"
                              :font-size     "12px"}
                :on-change   #(rf/dispatch [::ev/set-run-args (.. % -target -value)])}]]
      [:pre {:style {:margin      0
                     :padding     "0 12px 12px"
                     :flex        "1 1 auto"
                     :overflow-y  "auto"
                     :color       "#9f9"
                     :font-family "monospace"
                     :white-space "pre-wrap"}}
       (or output "")]]]))

(defn- tree-node [node]
  (if (= :dir (:type node))
    (r/with-let [open? (r/atom true)]
      [:div
       [:div {:style    {:cursor "pointer" :white-space "nowrap"}
              :on-click #(swap! open? not)}
        [:i {:class (str "zmdi " (if @open? "zmdi-chevron-down" "zmdi-chevron-right"))
             :style {:display "inline-block" :width "14px"}}]
        [:i {:class "zmdi zmdi-folder" :style {:color "#e8b339"}}]
        " " (:name node)]
       (when @open?
         [:div {:style {:margin-left "18px"}}
          (for [child (:children node)]
            ^{:key (:name child)} [tree-node child])])])
    [:div {:style {:white-space "nowrap" :margin-left "14px"}}
     [:i {:class "zmdi zmdi-file" :style {:color "#999"}}]
     " " (:name node)]))

(def ^:private max-content-bytes (* 100 1024))

(defn- read-file-entry
  "Returns a Promise of {:path ... :content ...} for a File object.
   Content is capped at max-content-bytes; a file whose text does not
   decode cleanly (binary) gets a nil content."
  [^js file]
  (-> (.text (.slice file 0 max-content-bytes))
      (.then (fn [text]
               {:path    (.-webkitRelativePath file)
                :content (when-not (str/includes? text "�") text)}))))

(defn- on-dir-upload [^js e]
  (let [files (array-seq (.. e -target -files))]
    (when (seq files)
      (-> (js/Promise.all (into-array (map read-file-entry files)))
          (.then #(rf/dispatch [::ev/fs-uploaded (vec (array-seq %))]))))))

(defn files-panel []
  (let [open? @(rf/subscribe [::subs/files-panel-open?])
        tree  @(rf/subscribe [::subs/fs-tree])]
    [:div {:class (str "files-panel " (if open? "files-panel--open" "files-panel--closed"))
           :style {:flex           "0 0 auto"
                   :width          (if open? "250px" "29px")
                   :height         "100%"
                   :display        "flex"
                   :flex-direction "column"
                   :background     "#f7f7f7"
                   :border-left    "1px solid #ddd"
                   :overflow       "hidden"
                   :transition     "width 0.2s ease"}}
     [:div {:style {:padding       "6px"
                    :border-bottom "1px solid #ddd"
                    :flex-shrink   0
                    :display       "flex"
                    :align-items   "center"
                    :gap           "6px"}}
      [:button {:style    {:background  "none"
                           :border      "none"
                           :cursor      "pointer"
                           :padding     "2px 4px"
                           :color       "#666"
                           :font-size   "14px"
                           :flex-shrink 0}
                :title    (if open? "Hide file tree" "Show file tree")
                :on-click #(rf/dispatch [::ev/toggle-files-panel])}
       [:i {:class (str "files-toggle-icon " (if open? "zmdi zmdi-chevron-right" "zmdi zmdi-chevron-left"))}]]
      [:input {:type            "file"
               :webkitdirectory ""
               :title           "Load a folder as the file tree"
               :style           {:min-width 0
                                 :font-size "12px"}
               :on-change       on-dir-upload}]]
     [:div {:style {:flex        "1 1 auto"
                    :overflow    "auto"
                    :padding     "12px"
                    :font-family "monospace"
                    :font-size   "14px"
                    :line-height "1.6"}}
      [tree-node tree]]]))

(defn main-panel []
  [h-box
   :class "app-layout"
   :style {:height "100vh" :width "100%"}
   :children [[blockly-pane]
              [right-panel]
              [files-panel]]])
