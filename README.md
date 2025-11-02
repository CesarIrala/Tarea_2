# Tarea 2 – Compiladores
## Analizador Sintáctico Descendente (LL(1)) – JSON simplificado

### Integrantes
- Lucas Alfonzo
- Cesar Irala

---

## Descripción
Implementación en Java de un analizador sintáctico descendente recursivo (LL(1)) para un lenguaje JSON simplificado.  
El programa:
- Lee un archivo de entrada (ruta por argumento).
- Verifica si es sintácticamente correcto según la gramática dada.
- Aplica manejo de errores en modo pánico (panic mode) con sincronización para continuar tras fallas.
- Reporta errores con línea y columna.

---
## Gramática (BNF)

json => element eof
element => object | array
array => [ element-list ] | [ ]
element-list => element-list , element | element
object => { attributes-list } | { }
attributes-list => attribute-list , attribute | attribute
attribute => attribute-name : attribute-value
attribute-name => string
attribute-value => element | string | number | true | false | null

---

## Tokens
- Delimitadores: `[ ] { } , :`
- Literales:
  - `string` → `" .*"` (sin escapes)
  - `number` → `[0-9]+(\.[0-9]+)?((e|E)(+|-)?[0-9]+)?`
  - `true|TRUE`, `false|FALSE`, `null|NULL`
- `EOF`

---

## Estructura
Tarea_2/
├─ Main.java
├─ README.md
└─ examples/
└─ fuente.json


---

## Compilación y ejecución
```bash
javac Main.java
java Main examples/fuente.json

## Salidas
Sintacticamente correcto

## Con errores
Se encontraron N error(es):
 - Error sintactico en linea X, col Y: se esperaba ...

Manejo de errores (Panic Mode)
Objetos: sincroniza en { COMA, R_LLAVE, EOF }
Arreglos: sincroniza en { COMA, R_CORCHETE, EOF }
Objetivo: no abortar en el primer error; acumular y reportar múltiples errores.

Notas de implementación
Analizador léxico embebido: reconoce los tokens definidos y lleva seguimiento de línea/columna.
Descendente recursivo: una función por no terminal.
Case-insensitive para true/false/null.
Strings tratadas como " .*" (sin escapes) de acuerdo al enunciado.

Pruebas mínimas sugeridas
Correctos: {}, [], objetos y arreglos anidados, números con fracción/exponente.
Errores: coma final, llave/corchete faltante, : faltante, tipo de valor inválido en atributo o arreglo.

Requisitos
Java 17+ (javac/java)



