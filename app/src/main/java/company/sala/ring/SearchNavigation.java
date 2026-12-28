package company.sala.ring;

import java.net.URI;
import java.util.Locale;
import java.util.List;
import java.util.Arrays;

/** Navigation policy shared by all callbacks; never loads or extracts media. */
final class SearchNavigation {
    enum Decision { BLOCK, BROWSE, SELECT }
    private static final List<String> HOSTS=Arrays.asList("youtube.com","www.youtube.com","m.youtube.com",
            "youtu.be","consent.youtube.com","consent.google.com");
    static boolean allowed(String url) {
        try {
            URI u=new URI(url);
            return "https".equalsIgnoreCase(u.getScheme())&&u.getHost()!=null&&u.getUserInfo()==null&&
                    (u.getPort()==-1||u.getPort()==443)&&HOSTS.contains(u.getHost().toLowerCase(Locale.ROOT));
        }catch(Exception e){return false;}
    }
    static String selected(String url) {return allowed(url)?YouTubeLink.canonical(url):null;}
    static Decision decide(String url,boolean gesture) {
        if(!allowed(url))return Decision.BLOCK;
        return gesture&&selected(url)!=null?Decision.SELECT:Decision.BROWSE;
    }
}
