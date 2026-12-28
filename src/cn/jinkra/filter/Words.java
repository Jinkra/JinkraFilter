package cn.jinkra.filter;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 一份词表，每个表达式的第 1 组就是要打码的部分。能认出夹符号、夹空格、重复字母、全角、繁体和 sh1t 这类写法；allow 里的正常词不算。 */
final class Words {
    private static final String TRAD = "媽賤廢腦殘雞滾雜種幹嗎馬屄аеосрху", SIMP = "妈贱废脑残鸡滚杂种干吗马逼aeocpxy"; // 后半段是长得像英文的俄文字母
    private static final String STOP = "，。！？、；：,!?;:'"; // 隔着这些就是两句话了，“告诉你，妈妈来了”不算

    private final List<Pattern> bad = new ArrayList<>();
    private final Pattern allow;

    Words(Collection<String> words, Collection<String> allowed) {
        for (String w : words) {
            String n = normal(w);
            if (!n.startsWith("=")) bad.add(Pattern.compile("^[^\\p{L}\\p{N}]*(" + spread(n, "[^\\p{L}\\p{N}]*") + ")[^\\p{L}\\p{N}]*$")); // 整句就这一个词，中间夹什么符号都算
            bad.add(Pattern.compile(regex(n)));
        }
        List<String> a = allowed.stream().map(w -> Pattern.quote(normal(w))).toList();
        allow = a.isEmpty() ? null : Pattern.compile(String.join("|", a));
    }

    /** 返回句子里第一个不该说的词，没有就返回 null */
    String find(String message) {
        Text t = new Text(message);
        List<int[]> h = hits(t.norm.toString(), true);
        return h.isEmpty() ? null : t.norm.substring(h.get(0)[0], h.get(0)[1]);
    }

    /** 把不该说的词换成 star，一个字换一个，最多连着 4 个；没有这种词就返回 null */
    String mask(String message, String star) {
        Text t = new Text(message);
        BitSet bad = new BitSet();
        for (int[] h : hits(t.norm.toString(), false)) bad.set(t.from.get(h[0]), t.to.get(h[1] - 1));
        if (bad.isEmpty()) return null;
        StringBuilder r = new StringBuilder();
        for (int i = 0; i < message.length(); ) {
            int end = bad.nextSetBit(i);
            if (end < 0) end = message.length();
            r.append(message, i, end);
            if (end == message.length()) break;
            i = bad.nextClearBit(end);
            r.append(star.repeat((int) Math.max(1, Math.min(4, message.substring(end, i).codePoints().filter(Character::isLetterOrDigit).count()))));
        }
        return r.toString();
    }

    private List<int[]> hits(String s, boolean first) {
        List<int[]> ok = new ArrayList<>(), r = new ArrayList<>();
        if (allow != null) for (Matcher m = allow.matcher(s); m.find(); ) ok.add(new int[]{m.start(), m.end()});
        for (Pattern p : bad)
            for (Matcher m = p.matcher(s); m.find(); ) {
                int from = m.start(1), to = m.end(1);
                if (ok.stream().anyMatch(o -> o[0] <= from && to <= o[1])) continue;
                r.add(new int[]{from, to});
                if (first) return r;
            }
        return r;
    }

    private static final Pattern COLOR = Pattern.compile("(?i)[&§]#[0-9a-f]{6}|[&§][0-9a-fk-orx]");

    /** 统一写法之后的句子，并记住每个字在原句里的位置 */
    private static final class Text {
        final StringBuilder norm = new StringBuilder();
        final List<Integer> from = new ArrayList<>(), to = new ArrayList<>();

        Text(String s) {
            Matcher color = COLOR.matcher(s);
            for (int i = 0; i < s.length(); ) {
                if (color.region(i, s.length()).lookingAt()) { i = color.end(); continue; }
                int end = i + Character.charCount(s.codePointAt(i));
                for (char c : Normalizer.normalize(s.substring(i, end), Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).toCharArray()) {
                    int k = TRAD.indexOf(c);
                    norm.append(k < 0 ? c : SIMP.charAt(k)); from.add(i); to.add(end);
                }
                i = end;
            }
        }
    }

    private static String normal(String s) { return new Text(s).norm.toString(); }

    private static String regex(String w) {
        if (w.startsWith("=")) return "^[^\\p{L}\\p{N}]*((?:" + Pattern.quote(w.substring(1)) + ")+)[^\\p{L}\\p{N}]*$"; // 整句只有它才算
        if (w.matches("[a-z]+")) return "(?<![a-z'’])(" + spread(w, "[^\\p{L}\\p{N}]{0,8}") + ")(?![a-z])"; // 整个单词才算，usb、class、it's b 不算
        if (w.matches("[a-z0-9]+")) return "(?<![a-z0-9])(" + spread(w, "[^\\p{L}\\p{N}\\s" + STOP + "]{0,8}") + ")(?![a-z0-9])"; // 带数字的不许隔空格，坐标里常有
        return "(" + spread(w, "[^\\p{L}\\p{N}" + STOP + "]{0,8}") + ")";
    }

    /** 字与字之间允许夹 gap，字母允许重复 */
    private static String spread(String w, String gap) {
        boolean leet = w.matches("[a-z]{4,}"); // 太短的不认 sh1t 这种替换，容易误伤
        StringBuilder r = new StringBuilder();
        for (char c : w.toCharArray()) {
            if (r.length() > 0) r.append(gap);
            r.append(leet ? like(c) : Pattern.quote(String.valueOf(c)));
            if (c >= 'a' && c <= 'z') r.append('+');
        }
        return r.toString();
    }

    private static String like(char c) {
        return switch (c) {
            case 'a' -> "[a@4]"; case 'e' -> "[e3]"; case 'i' -> "[i1]"; case 'o' -> "[o0]"; case 's' -> "[s$5]"; case 'u' -> "[uv*]";
            default -> String.valueOf(c);
        };
    }
}
