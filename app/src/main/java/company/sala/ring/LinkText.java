package company.sala.ring;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Extract one shared link without modifying arbitrary direct media URL parameters. */
final class LinkText {
    private static final Pattern URL=Pattern.compile("https?://[^\\s\\p{Z}\\p{Cntrl}<>\"]+",Pattern.CASE_INSENSITIVE);
    static String extract(String text){
        if(text==null)return "";
        Matcher matcher=URL.matcher(text);
        if(!matcher.find())return "";
        String candidate=matcher.group();
        if(candidate.length()>4096)return "";
        String canonical=YouTubeLink.canonical(candidate);
        if(canonical!=null)return canonical;
        String cleaned=candidate.replaceFirst("[)\\]}.!,;:]+$","");
        canonical=YouTubeLink.canonical(cleaned);
        return canonical==null?candidate:canonical;
    }
}
