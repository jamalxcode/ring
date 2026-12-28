package company.sala.ring;
import java.util.List;
public final class SearchHistoryTest {
    private static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);}
    public static void main(String[] args){
        check(SearchHistory.normalize("  a\n\t b  ").equals("a b"),"Whitespace");
        List<String> history=SearchHistory.record(List.of(),"Grand Piano");
        history=SearchHistory.record(history,"Original Jazz");
        history=SearchHistory.record(history,"grand piano");
        check(history.equals(List.of("grand piano","Original Jazz")),"Case-insensitive MRU");
        check(SearchHistory.suggest(history,"PIANO",4).equals(List.of("grand piano")),"Matching");
        check(SearchHistory.suggest(history,"",1).equals(List.of("grand piano")),"Limit");
        check(SearchHistory.decode(String.join("\n",history)).equals(history),"Storage round trip");
        check(SearchHistory.decode("x\nX\n \ny").equals(List.of("x","y")),"Duplicate storage");
        for(int i=0;i<50;i++)history=SearchHistory.record(history,"query "+i);
        check(history.size()==20&&history.get(0).equals("query 49"),"Bounded");
        String longQuery="🎵".repeat(150),normalized=SearchHistory.normalize(longQuery);
        check(normalized.codePointCount(0,normalized.length())==120,"Codepoint cap");
        check(SearchHistory.record(history,"  ").equals(history),"Blank ignored");
        check(SearchHistory.normalize("  a\u00a0\u2003b  ").equals("a b"),"Unicode whitespace");
        check(SearchHistory.normalize("a\u202eb\u2069").equals("ab"),"Bidi control cleanup");
        check(SearchHistory.normalize("a".repeat(119)+" z").length()==119,"No broken word separator at limit");
        check(SearchHistory.normalize("a\ud800b").equals("ab"),"Unpaired surrogate");
        check(SearchHistory.normalize("عربي").equals("عربي"),"Arabic preservation");
        System.out.println("Search history tests passed");
    }
}
