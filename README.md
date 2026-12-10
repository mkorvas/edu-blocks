This project uses the Blockly library to create a block-oriented 
programming UI for use in education.

**Live app:** https://mkorvas.github.io/edu-blocks/

**Lessons:**
- [Bash 101](https://mkorvas.github.io/edu-blocks/) — default lesson (Hello world → functions)
- [Loops and shapes](https://mkorvas.github.io/edu-blocks/?levels=loops-and-shapes.json) — loops and conditionals with ASCII art
- [CSV data](https://mkorvas.github.io/edu-blocks/?levels=csv-data.json) — data analysis with cut, sort, uniq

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
