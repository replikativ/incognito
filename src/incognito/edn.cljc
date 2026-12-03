(ns incognito.edn
  (:require #?(:clj [clojure.edn :as edn]
               :cljs [cljs.tools.reader.edn :as edn])
            #?(:cljs [cljs.reader :as reader])
            [incognito.base :refer [incognito-reader map->IncognitoTaggedLiteral]]))

(defn read-string-safe
  "Reads one edn value from the string s. Read-handlers is a map (not an atom)
  from tag symbols to functions of the tagged value; a tag without a handler
  reads as an IncognitoTaggedLiteral."
  [read-handlers s]
  (when s
    (edn/read-string {:readers #?(:clj (assoc read-handlers
                                             'incognito.base.IncognitoTaggedLiteral
                                             (partial incognito-reader read-handlers))
                                  ;; cljs.tools.reader.edn has no default data
                                  ;; readers of its own (#inst, #uuid, #queue,
                                  ;; #js live in cljs.reader's tag table), so
                                  ;; they are merged in here. The table is
                                  ;; keyed by symbols, like read-handlers.
                                  :cljs (merge @reader/*tag-table*
                                               read-handlers
                                               {'incognito.base.IncognitoTaggedLiteral
                                                (partial incognito-reader read-handlers)}))
                      :default (fn [tag value]
                                 (map->IncognitoTaggedLiteral {:tag tag
                                                               :value value}))}
                     s)))

(comment
  (defrecord Foo [a b])

  (let [foo (map->Foo {:a [1 2 3] :b {:c "Fooos"}})]
    (->> foo
         pr-str
         (read-string-safe {})
         pr-str
         (read-string-safe #_{} {'incognito.edn.Foo map->Foo})
         #_(= foo))))
