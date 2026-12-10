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
                   :content "#!/bin/bash\necho \"Hello from Bob\"\n"}
                  {:type :file :name "books.csv"
                   :content "catalog_position,title,author,year_published,genre,total_copies,last_borrowed_date,language,page_count,copies_borrowed\nA1-B1-0009,Terre des hommes,Antoine de Saint-Exupéry,1939,Biography & Autobiography,5,2024-12-20,fr,144,5\nA4-B4-0012,Boyhood,Leo Tolstoy,1854,Historical Fiction,6,2024-07-02,en,122,5\nA5-B2-0050,A Little Princess,Frances Hodgson Burnett,1905,Drama,6,2024-11-11,en,207,3\nA5-B3-0080,The Law of Success,Napoleon Hill,1969,Self-Help,4,2024-08-30,en,142,3\nA6-B2-0029,The Hobbit,J.R.R. Tolkien,1937,Fantasy,7,2024-12-10,en,331,6\nA7-B1-0073,Titus Andronicus,William Shakespeare,1600,Drama,5,2024-12-16,en,188,3\nA7-B3-0009,The Bridge of San Luis Rey,Thornton Wilder,1927,Drama,5,2024-05-03,en,99,2\nB1-C2-0011,R.U.R.,Karel Čapek,1921,Science Fiction,8,2024-11-25,cs,112,7\nB2-C1-0034,Babička,Božena Němcová,1855,Fiction,9,2024-10-15,cs,248,8\nB2-C3-0017,Osudy dobrého vojáka Švejka za světové války,Jaroslav Hašek,1923,Humor,6,2024-09-08,cs,758,5\nB3-C1-0055,Na západ od Stínadel,Jaroslav Foglar,1969,Adventure,4,2024-06-20,cs,198,3\nB3-C2-0088,Krakatit,Karel Čapek,1924,Science Fiction,5,2024-12-01,cs,327,4\nB4-C1-0019,Pride and Prejudice,Jane Austen,1813,Romance,7,2024-10-30,en,432,6\nB4-C2-0063,Animal Farm,George Orwell,1945,Fiction,8,2024-11-18,en,112,7\nB5-C1-0027,Don Quixote,Miguel de Cervantes,1605,Fiction,4,2024-07-14,en,863,3\nB5-C3-0041,The Master and Margarita,Mikhail Bulgakov,1967,Fantasy,6,2024-12-05,en,448,5\nC1-D2-0012,Dívka s dračím tetováním,Stieg Larsson,2005,Crime,7,2024-08-22,cs,544,6\nC1-D3-0030,Slaughterhouse-Five,Kurt Vonnegut,1969,Science Fiction,5,2024-09-30,en,215,4\nC2-D1-0007,Catch-22,Joseph Heller,1961,Humor,6,2024-11-07,en,453,5\nC2-D2-0051,Válka s mloky,Karel Čapek,1936,Science Fiction,7,2024-12-18,cs,287,6\n"}]}]}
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
