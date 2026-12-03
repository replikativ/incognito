(ns incognito.edn-test
  (:require [clojure.test :refer [deftest is testing]]
            [incognito.base :refer [map->IncognitoTaggedLiteral]]
            [incognito.edn :refer [read-string-safe]]))

(defrecord Bar [a b])

;; The JVM prints a record's class name, which carries the munged namespace
;; (incognito.edn_test.Bar); ClojureScript prints the namespace as written.
;; Print the same tag on both so the tests read identical strings.
#?(:clj
   (defmethod print-method Bar [v ^java.io.Writer w]
     (.write w (str "#incognito.edn-test.Bar" (into {} v)))))

(def bar (map->Bar {:a [1 2 3] :b {:c "Fooos"}}))

(deftest incognito-roundtrip-test
  (testing "Test incognito transport."
    (is (= (map->IncognitoTaggedLiteral {:tag   'incognito.edn-test.Bar
                                         :value {:a [1 2 3], :b {:c "Fooos"}}})
           (->> bar
                pr-str
                (read-string-safe {}))))))

(deftest double-roundtrip-test
  (testing "Test two roundtrips, one incognito and deserialize at end."
    (is (= bar (->> bar
                    pr-str
                    (read-string-safe {})
                    pr-str
                    (read-string-safe {'incognito.edn-test.Bar map->Bar}))))))

(deftest record-with-read-handler-test
  (testing "A record whose tag has a read handler reads as the record."
    (let [v (read-string-safe {'incognito.edn-test.Bar map->Bar} (pr-str bar))]
      (is (instance? Bar v))
      (is (= bar v)))))

(deftest record-without-read-handler-test
  (testing "A record whose tag has no read handler reads as a tagged literal."
    (let [v (read-string-safe {} (pr-str bar))]
      (is (instance? incognito.base.IncognitoTaggedLiteral v))
      (is (= 'incognito.edn-test.Bar (:tag v)))
      (is (= {:a [1 2 3] :b {:c "Fooos"}} (:value v))))))

(deftest unknown-tag-test
  (testing "An unknown tag reads as a tagged literal, as on the JVM."
    (is (= (map->IncognitoTaggedLiteral {:tag 'my.app/point :value [1 2]})
           (read-string-safe {} "#my.app/point [1 2]")))))

(deftest uuid-literal-test
  (testing "#uuid reads as a UUID, not as a tagged literal (issue #11)."
    ;; the exact example from the issue
    (let [v (read-string-safe {} "#uuid \"ef99b66f-f53b-4ad3-9872-8b8f16f61188\"")]
      (is (uuid? v))
      #?(:cljs (is (instance? cljs.core/UUID v)))
      (is (= #uuid "ef99b66f-f53b-4ad3-9872-8b8f16f61188" v)))))

(deftest inst-literal-test
  (testing "#inst reads as a date, not as a tagged literal (issue #11)."
    (let [v (read-string-safe {} "#inst \"2020-01-02T03:04:05.006-00:00\"")]
      (is (inst? v))
      #?(:cljs (is (instance? js/Date v))
         :clj  (is (instance? java.util.Date v)))
      (is (= 1577934245006 (inst-ms v))))))

(deftest standard-literals-inside-records-test
  (testing "Standard tags keep working inside a record's value."
    (let [id #uuid "ef99b66f-f53b-4ad3-9872-8b8f16f61188"
          r  (map->Bar {:a id :b #inst "2020-01-02T03:04:05.006-00:00"})]
      (is (= r (read-string-safe {'incognito.edn-test.Bar map->Bar} (pr-str r))))
      (is (= {:a id :b #inst "2020-01-02T03:04:05.006-00:00"}
             (:value (read-string-safe {} (pr-str r))))))))

#?(:cljs
   (deftest queue-literal-test
     (testing "#queue reads as a PersistentQueue on ClojureScript."
       (let [v (read-string-safe {} "#queue [1 2 3]")]
         (is (instance? cljs.core/PersistentQueue v))
         (is (= [1 2 3] (vec v)))))))

(deftest read-handler-overrides-standard-tag-test
  (testing "A read handler for a standard tag takes precedence, as on the JVM."
    (is (= [:my-uuid "x"]
           (read-string-safe {'uuid (fn [s] [:my-uuid s])} "#uuid \"x\"")))))
