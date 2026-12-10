This project uses the Blockly library to create a block-oriented 
programming UI for use in education.

**Live app:** https://mkorvas.github.io/edu-blocks/

To launch the backend REPL:
```
clj -M:backend
```

To launch the Shadow watch for the frontend:
```
yarn run shadow-cljs watch app
```

To run the Clojure test suite (requires `bash` and `node` on PATH):
```
clojure -M:test
```

The suite covers Bash codegen (`bash_test`), JavaScript codegen
(`javascript_test`), level/toolbox consistency (`levels_test`),
challenge solvability (`challenges_test`), and a property-based
Bash/JS equivalence check (`equivalence_test`).
