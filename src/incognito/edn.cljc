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
    (let [incognito {'incognito.base.IncognitoTaggedLiteral
                     (partial incognito-reader read-handlers)}
          readers   #?(:clj (merge read-handlers incognito)
                       ;; cljs.tools.reader.edn has no default data readers of
                       ;; its own: #inst, #uuid, #queue and #js live in
                       ;; cljs.reader's tag table, which is keyed by symbols
                       ;; like read-handlers. On the JVM clojure.edn applies
                       ;; #inst and #uuid itself, after :readers.
                       :cljs (merge @reader/*tag-table* read-handlers incognito))]
      (edn/read-string {:readers readers
                        :default (fn [tag value]
                                   (map->IncognitoTaggedLiteral {:tag   tag
                                                                 :value value}))}
                       s))))

(comment
  (defrecord Foo [a b])

  (let [foo (map->Foo {:a [1 2 3] :b {:c "Fooos"}})]
    (->> foo
         pr-str
         (read-string-safe {})
         pr-str
         (read-string-safe #_{} {'incognito.edn.Foo map->Foo})
         #_(= foo))))
