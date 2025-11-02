import java.io.*;
import java.nio.file.*;
import java.util.*;

public class Main {

    // ============================ TOKENS ============================
    enum TokenType {
        L_CORCHETE,   // [
        R_CORCHETE,   // ]
        L_LLAVE,      // {
        R_LLAVE,      // }
        COMA,         // ,
        DOS_PUNTOS,   // :
        LITERAL_CADENA, // "..."
        LITERAL_NUM,    // 123, 3.14, 1e10, etc.
        PR_TRUE,      // true / TRUE
        PR_FALSE,     // false / FALSE
        PR_NULL,      // null / NULL
        EOF_TOK       // fin de archivo
    }

    static class Token {
        final TokenType type;
        final String lexeme;
        final int line, col;
        Token(TokenType t, String lx, int l, int c) { type=t; lexeme=lx; line=l; col=c; }
    }

    // ============================ LÉXICO ============================
    static class Lexer {
        private final String src;
        private int i=0; // índice en src
        private int line=1, col=1;

        Lexer(String s) { this.src = s; }

        private boolean eof() { return i >= src.length(); }
        private char peek() { return eof()? '\0' : src.charAt(i); }
        private char get() {
            if (eof()) return '\0';
            char c = src.charAt(i++);
            if (c=='\n') { line++; col=1; } else { col++; }
            return c;
        }

        private void skipWS() {
            while (!eof()) {
                char c = peek();
                if (c==' '||c=='\t'||c=='\r'||c=='\n') { get(); continue; }
                break;
            }
        }

        private Token make(TokenType t, String lx, int l, int c) {
            return new Token(t, lx, l, c);
        }

        private static boolean isDigit(char c) { return c>='0' && c<='9'; }

        private Token stringToken() {
            int l=line, c=col; // la comilla inicial ya fue consumida por caller
            StringBuilder sb = new StringBuilder();
            while (!eof()) {
                char ch = get();
                if (ch=='"') {
                    return make(TokenType.LITERAL_CADENA, sb.toString(), l, c);
                }
                // no manejamos escapes en esta versión (consistente con " .*")
                sb.append(ch);
            }
            // cadena sin cierre -> devolvemos lo que haya; el parser podrá reportar luego
            return make(TokenType.LITERAL_CADENA, sb.toString(), l, c);
        }

        private Token identOrKeyword() {
            int l=line, c=col;
            StringBuilder sb=new StringBuilder();
            while (!eof()) {
                char ch = peek();
                if (Character.isLetterOrDigit(ch) || ch=='_') sb.append(get());
                else break;
            }
            String raw = sb.toString();
            String lower = raw.toLowerCase(Locale.ROOT);
            if (lower.equals("true")) return make(TokenType.PR_TRUE, raw, l, c);
            if (lower.equals("false")) return make(TokenType.PR_FALSE, raw, l, c);
            if (lower.equals("null")) return make(TokenType.PR_NULL, raw, l, c);
            // identificadores no existen en JSON -> degradamos a cadena
            return make(TokenType.LITERAL_CADENA, raw, l, c);
        }

        private Token numberToken(char first) {
            int l=line, c=col-1; // first ya consumido
            StringBuilder sb = new StringBuilder();
            sb.append(first);
            Runnable readDigits = () -> {
                while (!eof() && isDigit(peek())) sb.append(get());
            };
            readDigits.run();
            if (!eof() && peek()=='.') { sb.append(get()); readDigits.run(); }
            if (!eof() && (peek()=='e' || peek()=='E')) {
                sb.append(get());
                if (!eof() && (peek()=='+' || peek()=='-')) sb.append(get());
                readDigits.run();
            }
            return make(TokenType.LITERAL_NUM, sb.toString(), l, c);
        }

        Token next() {
            skipWS();
            if (eof()) return make(TokenType.EOF_TOK, "", line, col);
            int l=line, c=col;
            char ch = get();
            switch (ch) {
                case '[': return make(TokenType.L_CORCHETE, "[", l, c);
                case ']': return make(TokenType.R_CORCHETE, "]", l, c);
                case '{': return make(TokenType.L_LLAVE, "{", l, c);
                case '}': return make(TokenType.R_LLAVE, "}", l, c);
                case ',': return make(TokenType.COMA, ",", l, c);
                case ':': return make(TokenType.DOS_PUNTOS, ":", l, c);
                case '"': return stringToken();
                default:
                    if (isDigit(ch)) return numberToken(ch);
                    if (Character.isLetter(ch)) { i--; col--; return identOrKeyword(); }
                    // caracter inesperado -> ignorar y continuar (recuperación léxica mínima)
                    return next();
            }
        }
    }

    // ============================ PARSER ============================
    static class Parser {
        private final Lexer lex;
        private Token lookahead;
        private final List<String> errors = new ArrayList<>();

        Parser(Lexer l) { this.lex = l; this.lookahead = lex.next(); }
        List<String> getErrors() { return errors; }

        private String tt(TokenType t) {
            switch (t) {
                case L_CORCHETE: return "'['";
                case R_CORCHETE: return "']'";
                case L_LLAVE: return "'{'";
                case R_LLAVE: return "'}'";
                case COMA: return "','";
                case DOS_PUNTOS: return "':'";
                case LITERAL_CADENA: return "string";
                case LITERAL_NUM: return "number";
                case PR_TRUE: return "true";
                case PR_FALSE: return "false";
                case PR_NULL: return "null";
                case EOF_TOK: return "EOF";
                default: return "?";
            }
        }

        private void advance() { lookahead = lex.next(); }

        private boolean match(TokenType t) {
            if (lookahead.type == t) { advance(); return true; }
            errorExpect(t);
            return false;
        }

        private void errorExpect(TokenType expected) {
            errors.add(
                "Error sintactico en linea " + lookahead.line + ", col " + lookahead.col +
                ": se esperaba " + tt(expected) + ", se encontro " + tt(lookahead.type)
            );
        }

        private void syncTo(Set<TokenType> sync) {
            while (lookahead.type != TokenType.EOF_TOK && !sync.contains(lookahead.type)) {
                advance();
            }
        }

        private static final Set<TokenType> SYNC_VALUE = EnumSet.of(
            TokenType.COMA, TokenType.R_CORCHETE, TokenType.R_LLAVE, TokenType.EOF_TOK
        );
        private static final Set<TokenType> SYNC_AFTER_ATTRIBUTE = EnumSet.of(
            TokenType.COMA, TokenType.R_LLAVE, TokenType.EOF_TOK
        );
        private static final Set<TokenType> SYNC_AFTER_ELEMENT = EnumSet.of(
            TokenType.COMA, TokenType.R_CORCHETE, TokenType.EOF_TOK
        );

        // =================== Reglas ===================
        // json => element EOF
        void json() {
            element();
            if (!match(TokenType.EOF_TOK)) {
                syncTo(EnumSet.of(TokenType.EOF_TOK));
            }
        }

        // element => object | array
        void element() {
            if (lookahead.type == TokenType.L_LLAVE) object();
            else if (lookahead.type == TokenType.L_CORCHETE) array();
            else {
                errors.add("Error: se esperaba objeto '{' o arreglo '[' para element, encontrado " + tt(lookahead.type));
                syncTo(SYNC_VALUE);
            }
        }

        // array => [ element-list ] | [ ]
        void array() {
            if (!match(TokenType.L_CORCHETE)) { syncTo(SYNC_AFTER_ELEMENT); return; }
            if (lookahead.type == TokenType.R_CORCHETE) { match(TokenType.R_CORCHETE); return; }
            element_list();
            if (!match(TokenType.R_CORCHETE)) { syncTo(SYNC_AFTER_ELEMENT); }
        }

        // element-list => element-list , element | element
        void element_list() {
            element_or_value();
            while (lookahead.type == TokenType.COMA) {
                match(TokenType.COMA);
                element_or_value();
            }
        }

        // Permitimos valores primitivos además de object/array dentro de arreglos
        void element_or_value() {
            switch (lookahead.type) {
                case L_LLAVE: object(); break;
                case L_CORCHETE: array(); break;
                case LITERAL_CADENA:
                case LITERAL_NUM:
                case PR_TRUE:
                case PR_FALSE:
                case PR_NULL:
                    advance(); // consumir valor primitivo
                    break;
                default:
                    errors.add("Error: valor o elemento invalido en arreglo, encontrado " + tt(lookahead.type));
                    syncTo(SYNC_AFTER_ELEMENT);
            }
        }

        // object => { attributes-list } | { }
        void object() {
            if (!match(TokenType.L_LLAVE)) { syncTo(SYNC_AFTER_ATTRIBUTE); return; }
            if (lookahead.type == TokenType.R_LLAVE) { match(TokenType.R_LLAVE); return; }
            attributes_list();
            if (!match(TokenType.R_LLAVE)) { syncTo(SYNC_AFTER_ATTRIBUTE); }
        }

        // attributes-list => attribute-list , attribute | attribute
        void attributes_list() {
            attribute();
            while (lookahead.type == TokenType.COMA) {
                match(TokenType.COMA);
                attribute();
            }
        }

        // attribute => attribute-name : attribute-value
        void attribute() {
            if (lookahead.type != TokenType.LITERAL_CADENA) {
                errors.add("Error: nombre de atributo debe ser string, encontrado " + tt(lookahead.type));
                syncTo(SYNC_AFTER_ATTRIBUTE);
                return;
            }
            match(TokenType.LITERAL_CADENA);
            if (!match(TokenType.DOS_PUNTOS)) {
                syncTo(SYNC_AFTER_ATTRIBUTE);
                return;
            }
            attribute_value();
        }

        // attribute-value => element | string | number | true | false | null
        void attribute_value() {
            switch (lookahead.type) {
                case L_LLAVE: object(); break;
                case L_CORCHETE: array(); break;
                case LITERAL_CADENA:
                case LITERAL_NUM:
                case PR_TRUE:
                case PR_FALSE:
                case PR_NULL:
                    advance();
                    break;
                default:
                    errors.add("Error: valor de atributo invalido, encontrado " + tt(lookahead.type));
                    syncTo(SYNC_AFTER_ATTRIBUTE);
            }
        }
    }

    // ============================ MAIN ============================
    public static void main(String[] args) {
        if (args.length < 1) {
            System.err.println("Uso: java Main <archivo.json>");
            System.exit(1);
        }
        String path = args[0];
        String content;
        try {
            content = Files.readString(Path.of(path));
        } catch (IOException e) {
            System.err.println("No se pudo leer el archivo: " + path);
            System.exit(1);
            return;
        }
        Lexer lex = new Lexer(content);
        Parser parser = new Parser(lex);
        parser.json();
        List<String> errs = parser.getErrors();
        if (errs.isEmpty()) {
            System.out.println("Sintacticamente correcto");
            System.exit(0);
        } else {
            System.out.println("Se encontraron " + errs.size() + " error(es):");
            for (String e : errs) System.out.println(" - " + e);
            System.exit(2);
        }
    }
}
