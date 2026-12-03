(ns build
  (:refer-clojure :exclude [test])
  (:require [clojure.tools.build.api :as b]
            [borkdude.gh-release-artifact :as gh]
            [org.corfield.build :as bb]))

(def lib 'org.replikativ/incognito)
(def version (format "0.3.%s" (b/git-count-revs nil)))
(def class-dir "target/classes")
(def basis (b/create-basis {:project "deps.edn"}))
(def jar-file (format "target/%s-%s.jar" (name lib) version))

(defn clean
  [_]
  (b/delete {:path "target"}))

(defn jar
  [opts]
  (-> opts
      (assoc :class-dir class-dir
             :src-pom "./template/pom.xml"
             :lib lib
             :version version
             :basis basis
             :jar-file jar-file
             :src-dirs ["src"])
      bb/jar))

(defn test "Run the tests." [opts]
  (bb/run-tests opts))

(defn ci "Run the CI pipeline of tests (and build the JAR)." [opts]
  (-> opts
      (assoc :lib lib :version version)
      (bb/run-tests)
      (bb/clean)
      (bb/jar)))

(defn install "Install the JAR locally." [opts]
  (-> opts
      jar
      bb/install))

(defn deploy "Deploy the JAR to Clojars." [opts]
  (-> opts
      (assoc :lib lib :version version)
      (bb/deploy)))

;; GitHub answers the asset upload that follows a release's creation with a
;; transient 401 "Requires authentication" now and then; retrying succeeds, as
;; in the other replikativ libraries' build.clj. Without the retry the release
;; job failed after the release was created, leaving it without its jar.
(defn- fib [a b]
  (lazy-seq (cons a (fib b (+ a b)))))

(defn- retry-with-fib-backoff [retries exec-fn test-fn]
  (loop [idle-times (take retries (fib 1 2))]
    (let [result (exec-fn)]
      (if (test-fn result)
        (do (println "Returned: " result)
            (if-let [sleep-s (first idle-times)]
              (do (println "Retrying with remaining back-off times (in s): " idle-times)
                  (Thread/sleep (* 1000 sleep-s))
                  (recur (rest idle-times)))
              result))
        result))))

(defn- try-release []
  (try (gh/overwrite-asset {:org "replikativ"
                            :repo (name lib)
                            :tag version
                            :commit (gh/current-commit)
                            :file jar-file
                            :content-type "application/java-archive"})
       (catch clojure.lang.ExceptionInfo e
         (assoc (ex-data e) :failure? true))))

(defn release
  [_]
  (let [ret (retry-with-fib-backoff 10 try-release :failure?)]
    (if (:failure? ret)
      (do (println "GitHub release failed!")
          (System/exit 1))
      (println (:url ret)))))

