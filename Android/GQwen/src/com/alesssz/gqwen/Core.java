package com.alesssz.gqwen;

import java.math.BigDecimal;
import java.math.MathContext;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

final class Core {
    static final String[] MODES = {"Auto", "Fast", "Medium", "Deep"};
    static final String[] THEMES = {"Sistema", "Claro", "Oscuro", "AMOLED"};
    static final long MB = 1L << 20;
    static final long MAX_MODEL = 4800 * MB;
    static final long MAX_ADAPTER = 64 * MB;
    static final String BASE_URL = "https://huggingface.co/unsloth/gemma-4-E4B-it-GGUF/blob/bfc15c382204943c3a8fff0c750b94ae2364d7a3/gemma-4-E4B-it-Q4_K_M.gguf";

    // Only the two known binaries may reach the native parser. Compare the digest
    // of the binary SHA-256 to keep raw lab file identifiers out of the source.
    static boolean trusted(byte[] sha, boolean adapter) throws Exception {
        String expected = adapter ? "6289da67ea4d007c3242b5c261622750812615df5f605a7b18ce58be71baddea"
                                  : "3a8a89fec75d7737c81fffe7358448a8870cb20ae390e7cf4611ca2b47b0fe87";
        return hex(MessageDigest.getInstance("SHA-256").digest(sha)).equals(expected);
    }

    static String hex(byte[] bytes) {
        StringBuilder b = new StringBuilder();
        for (byte x : bytes) b.append(String.format(Locale.ROOT, "%02x", x & 255));
        return b.toString();
    }

    static int budget(int mode, int chars, boolean constrained) {
        if (constrained) return 128;
        switch (mode) {
            case 1: return 128;
            case 2: return 320;
            case 3: return 640;
            default: return chars < 100 ? 192 : (chars > 800 ? 512 : 320);
        }
    }

    static String escape(String s) {
        return s.replace('<', '＜').replace('\0', ' ').trim();
    }

    static String prompt(String[][] history, String request) {
        StringBuilder context = new StringBuilder();
        for (int i = history.length - 1; i >= Math.max(0,history.length - 4); --i) {
            String t = "<|turn>user\n" + escape(history[i][0]) + "<turn|>\n<|turn>model\n"
                    + escape(history[i][1]) + "<turn|>\n";
            if (context.length() + t.length() > 3400) break;
            context.insert(0, t);
        }
        return context + "<|turn>user\n" + escape(request) + "<turn|>\n<|turn>model\n";
    }

    static String wire(String[][] history,String q){
        StringBuilder b=new StringBuilder();
        for(int i=history.length-1;i>=Math.max(0,history.length-4);--i){
            String t=escape(history[i][0])+'\0'+escape(history[i][1])+'\0';
            if(b.length()+t.length()>3400)break;
            b.insert(0,t);
        }
        return b+escape(q);
    }

    static String visible(String raw) {
        int start;
        if(raw.contains("</think>"))raw=raw.substring(raw.lastIndexOf("</think>")+8);
        if(raw.contains("<think>"))raw=raw.substring(0,raw.indexOf("<think>"));
        while ((start = raw.indexOf("<|channel>")) >= 0) {
            int end = raw.indexOf("<channel|>", start);
            if (end < 0) return raw.substring(0, start).trim();
            raw = raw.substring(0, start) + raw.substring(end + "<channel|>".length());
        }
        int stop = raw.indexOf("<turn|>");
        return (stop >= 0 ? raw.substring(0, stop) : raw).trim();
    }

    static boolean looksLikeMath(String s) {
        return s.length() <= 200 && s.matches("[\\d\\s.()+*/,%×÷−-]+") &&
                s.matches("(?s).*\\d.*") && s.matches("(?s).*[+*/%×÷−-].*");
    }

    static String calculate(String text) {
        Parser p = new Parser(text);
        BigDecimal v = p.sum(0);
        p.spaces();
        if (p.pos != p.s.length() || Math.abs(v.scale()) > 500) throw new IllegalArgumentException();
        return v.stripTrailingZeros().toPlainString().replace('.', ',');
    }

    // Decimal arithmetic only. No scripting, evaluation of code, or external calls.
    private static final class Parser {
        final String s;
        int pos;
        final MathContext mc = MathContext.DECIMAL128;
        Parser(String text) {
            if (text.length() > 200) throw new IllegalArgumentException();
            s = text.replace('×','*').replace('÷','/').replace('−','-').replace(',','.');
        }
        void spaces() { while (pos < s.length() && Character.isWhitespace(s.charAt(pos))) pos++; }
        boolean take(char c) {
            spaces();
            if (pos < s.length() && s.charAt(pos)==c) { pos++; return true; }
            return false;
        }
        BigDecimal sum(int n) {
            BigDecimal a = product(n);
            for (;;) {
                if (take('+')) a = a.add(product(n), mc);
                else if (take('-')) a = a.subtract(product(n), mc);
                else return a;
            }
        }
        BigDecimal product(int n) {
            BigDecimal a = atom(n);
            for (;;) {
                if (take('*')) a = a.multiply(atom(n), mc);
                else if (take('/')) a = a.divide(atom(n), mc);
                else return a;
            }
        }
        BigDecimal atom(int n) {
            if (n > 24) throw new IllegalArgumentException();
            if (take('-')) return atom(n+1).negate();
            if (take('+')) return atom(n+1);
            BigDecimal v;
            if (take('(')) {
                v = sum(n+1);
                if (!take(')')) throw new IllegalArgumentException();
            } else {
                int start = pos;
                while (pos < s.length() && ("0123456789.".indexOf(s.charAt(pos)) >= 0)) pos++;
                v = new BigDecimal(s.substring(start,pos));
            }
            return take('%') ? v.movePointLeft(2) : v;
        }
    }
}
